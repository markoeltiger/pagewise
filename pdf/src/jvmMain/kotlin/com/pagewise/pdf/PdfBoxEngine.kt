package com.pagewise.pdf

import com.pagewise.core.model.PageRect
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.apache.pdfbox.Loader
import org.apache.pdfbox.pdmodel.PDDocument
import org.apache.pdfbox.pdmodel.interactive.documentnavigation.outline.PDOutlineItem
import org.apache.pdfbox.rendering.PDFRenderer
import org.apache.pdfbox.text.PDFTextStripper
import org.apache.pdfbox.text.TextPosition
import java.io.ByteArrayOutputStream
import java.io.File
import javax.imageio.ImageIO

/** Desktop PDF adapter over Apache PDFBox (PW-018). */
class PdfBoxDocument(private val file: File) : PdfDocument {
    private val doc: PDDocument = Loader.loadPDF(file)
    private val renderer = PDFRenderer(doc)
    private val mutex = Mutex() // PDFBox documents are not thread-safe

    override val pageCount: Int get() = doc.numberOfPages

    override suspend fun pageSize(pageIndex: Int): PdfPageSize = mutex.withLock {
        val box = doc.getPage(pageIndex).mediaBox
        PdfPageSize(box.width, box.height)
    }

    override suspend fun renderPagePng(pageIndex: Int, scale: Float): ByteArray =
        withContext(Dispatchers.IO) {
            mutex.withLock {
                val image = renderer.renderImage(pageIndex, scale)
                ByteArrayOutputStream().use { out ->
                    ImageIO.write(image, "PNG", out)
                    out.toByteArray()
                }
            }
        }

    override suspend fun extractText(pageIndex: Int): String = withContext(Dispatchers.IO) {
        mutex.withLock {
            val stripper = PDFTextStripper()
            stripper.startPage = pageIndex + 1
            stripper.endPage = pageIndex + 1
            stripper.getText(doc)
        }
    }

    override suspend fun textSpans(pageIndex: Int): List<PdfTextSpan> = withContext(Dispatchers.IO) {
        mutex.withLock {
            val page = doc.getPage(pageIndex)
            val pageWidth = page.mediaBox.width
            val pageHeight = page.mediaBox.height
            val stripper = object : PDFTextStripper() {
                val lines = mutableListOf<PdfTextSpan>()
                private var current = StringBuilder()
                private var minX = 0f; private var minY = 0f; private var maxX = 0f; private var maxY = 0f
                private var hasContent = false
                private var lastY = Float.NaN

                private fun flush() {
                    if (!hasContent) return
                    val text = current.toString().trim()
                    if (text.isNotEmpty()) {
                        lines += PdfTextSpan(
                            text,
                            PageRect(
                                left = minX / pageWidth, top = minY / pageHeight,
                                right = maxX / pageWidth, bottom = maxY / pageHeight,
                            ),
                        )
                    }
                    current = StringBuilder(); hasContent = false
                }

                override fun processTextPosition(text: TextPosition) {
                    val y = text.yDirAdj
                    if (hasContent && (lastY.isNaN() || kotlin.math.abs(y - lastY) > text.heightDir * 0.5f)) {
                        flush()
                    }
                    if (!hasContent) {
                        minX = text.xDirAdj; minY = y - text.heightDir
                        maxX = text.xDirAdj + text.widthDirAdj; maxY = y
                        hasContent = true
                    } else {
                        minX = minOf(minX, text.xDirAdj); minY = minOf(minY, y - text.heightDir)
                        maxX = maxOf(maxX, text.xDirAdj + text.widthDirAdj); maxY = maxOf(maxY, y)
                    }
                    current.append(text.unicode)
                    lastY = y
                }

                override fun endPage(page: org.apache.pdfbox.pdmodel.PDPage?) {
                    flush()
                    super.endPage(page)
                }
            }
            stripper.sortByPosition = true
            stripper.startPage = pageIndex + 1
            stripper.endPage = pageIndex + 1
            stripper.getText(doc)
            stripper.lines
        }
    }

    override suspend fun outline(): List<PdfOutlineItem> = withContext(Dispatchers.IO) {
        mutex.withLock {
            val result = mutableListOf<PdfOutlineItem>()
            val root = doc.documentCatalog.documentOutline ?: return@withLock result
            fun walk(item: PDOutlineItem?, depth: Int) {
                var current = item
                while (current != null) {
                    val page = runCatching { current!!.findDestinationPage(doc) }.getOrNull()
                    val index = page?.let { target -> doc.pages.indexOfFirst { it === target } } ?: 0
                    result += PdfOutlineItem(current!!.title, index.coerceAtLeast(0), depth)
                    walk(current!!.firstChild, depth + 1)
                    current = current!!.nextSibling
                }
            }
            walk(root.firstChild, 0)
            result
        }
    }

    override fun close() = doc.close()
}

class PdfBoxEngine : PdfEngine {
    override suspend fun open(source: PdfSource): PdfDocument = withContext(Dispatchers.IO) {
        when (source) {
            is PdfSource.LocalFile -> PdfBoxDocument(File(source.path))
        }
    }
}

actual fun platformPdfEngine(): PdfEngine = PdfBoxEngine()
