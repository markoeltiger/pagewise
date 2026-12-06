package com.pagewise.pdf

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.apache.pdfbox.Loader
import org.apache.pdfbox.pdmodel.PDDocument
import org.apache.pdfbox.pdmodel.interactive.documentnavigation.outline.PDOutlineItem
import org.apache.pdfbox.rendering.PDFRenderer
import org.apache.pdfbox.text.PDFTextStripper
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
