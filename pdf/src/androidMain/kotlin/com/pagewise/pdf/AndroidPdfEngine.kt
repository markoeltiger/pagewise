package com.pagewise.pdf

import android.content.Context
import com.pagewise.core.model.PageRect
import com.pagewise.core.geometry.PageGeometry
import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File

/** Android PDF adapter over the built-in PdfRenderer (PW-018). */
/** Application context for PDFBox's Android port; set by the app at startup. */
object PdfBoxAndroidHolder {
    @Volatile var context: Context? = null
}

class AndroidPdfDocument private constructor(
    private val file: File,
    private val fd: ParcelFileDescriptor,
    private val renderer: PdfRenderer,
) : PdfDocument {
    private val mutex = Mutex()
    @Volatile private var closed = false

    companion object {
        /** Largest bitmap edge we will allocate; zoomed renders are capped to avoid OOM. */
        private const val MAX_EDGE_PX = 4096

        /** Opens [file]; any failure becomes a [PdfOpenException] and leaves nothing open. */
        fun open(file: File): AndroidPdfDocument {
            if (!file.exists() || !file.isFile) throw PdfOpenException("PDF file not found")
            if (file.length() == 0L) throw PdfOpenException("PDF file is empty")
            var fd: ParcelFileDescriptor? = null
            try {
                fd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
                val renderer = PdfRenderer(fd)
                if (renderer.pageCount <= 0) {
                    renderer.close()
                    throw PdfOpenException("PDF has no pages")
                }
                return AndroidPdfDocument(file, fd, renderer)
            } catch (e: PdfOpenException) {
                runCatching { fd?.close() }
                throw e
            } catch (e: SecurityException) {
                runCatching { fd?.close() }
                throw PdfOpenException("PDF is password protected or cannot be read", e)
            } catch (e: Exception) {
                runCatching { fd?.close() }
                throw PdfOpenException("Not a valid PDF file", e)
            }
        }
    }

    override val pageCount: Int get() = if (closed) 0 else renderer.pageCount

    private fun checkOpen(pageIndex: Int) {
        check(!closed) { "PDF document is closed" }
        require(pageIndex in 0 until renderer.pageCount) { "Page $pageIndex out of range" }
    }

    override suspend fun pageSize(pageIndex: Int): PdfPageSize = mutex.withLock {
        checkOpen(pageIndex)
        renderer.openPage(pageIndex).use { PdfPageSize(it.width.toFloat(), it.height.toFloat()) }
    }

    override suspend fun renderPagePng(pageIndex: Int, scale: Float): ByteArray =
        withContext(Dispatchers.IO) {
            mutex.withLock {
                checkOpen(pageIndex)
                renderer.openPage(pageIndex).use { page ->
                    // Cap the longest edge so a high zoom cannot exhaust memory.
                    val capped = minOf(scale, MAX_EDGE_PX.toFloat() / maxOf(page.width, page.height))
                    val w = (page.width * capped).toInt().coerceAtLeast(1)
                    val h = (page.height * capped).toInt().coerceAtLeast(1)
                    val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                    bitmap.eraseColor(android.graphics.Color.WHITE)
                    page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    ByteArrayOutputStream().use { out ->
                        bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                        bitmap.recycle()
                        out.toByteArray()
                    }
                }
            }
        }

    override suspend fun extractText(pageIndex: Int): String = withContext(Dispatchers.IO) {
        withPdfBox { doc ->
            val stripper = com.tom_roush.pdfbox.text.PDFTextStripper()
            stripper.startPage = pageIndex + 1
            stripper.endPage = pageIndex + 1
            stripper.getText(doc)
        }
    }

    override suspend fun textSpans(pageIndex: Int): List<PdfTextSpan> = withContext(Dispatchers.IO) {
        withPdfBox { doc ->
            val page = doc.getPage(pageIndex)
            // Text positions come back in raw page space (verified by the rotated-page
            // test), so normalize against the MediaBox and then turn the rect into the
            // displayed orientation (PW-027).
            val box = page.mediaBox
            val pageWidth = box.width
            val pageHeight = box.height
            val rotation = page.rotation
            val stripper = object : com.tom_roush.pdfbox.text.PDFTextStripper() {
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
                            PageGeometry.rotate(
                                PageGeometry.normalize(
                                    PageRect(
                                        left = minX / pageWidth, top = minY / pageHeight,
                                        right = maxX / pageWidth, bottom = maxY / pageHeight,
                                    )
                                ),
                                rotation,
                            ),
                        )
                    }
                    current = StringBuilder(); hasContent = false
                }

                override fun processTextPosition(text: com.tom_roush.pdfbox.text.TextPosition) {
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

                override fun endPage(page: com.tom_roush.pdfbox.pdmodel.PDPage?) {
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

    /** PdfRenderer exposes no outline API; chapters stay desktop-only for now. */
    override suspend fun outline(): List<PdfOutlineItem> = emptyList()

    private fun <T> withPdfBox(block: (com.tom_roush.pdfbox.pdmodel.PDDocument) -> T): T {
        val context = PdfBoxAndroidHolder.context
            ?: error("PdfBoxAndroidHolder.context not set; initialize it at app startup.")
        com.tom_roush.pdfbox.android.PDFBoxResourceLoader.init(context)
        return com.tom_roush.pdfbox.pdmodel.PDDocument.load(file).use(block)
    }

    override fun close() {
        if (closed) return
        closed = true
        runCatching { renderer.close() }
        runCatching { fd.close() }
    }
}

class AndroidPdfEngine : PdfEngine {
    override suspend fun open(source: PdfSource): PdfDocument = withContext(Dispatchers.IO) {
        when (source) {
            is PdfSource.LocalFile -> AndroidPdfDocument.open(File(source.path))
        }
    }
}

actual fun platformPdfEngine(): PdfEngine = AndroidPdfEngine()
