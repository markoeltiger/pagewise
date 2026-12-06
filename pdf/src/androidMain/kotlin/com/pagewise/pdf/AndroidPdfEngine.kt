package com.pagewise.pdf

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
class AndroidPdfDocument(file: File) : PdfDocument {
    private val fd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
    private val renderer = PdfRenderer(fd)
    private val mutex = Mutex()

    override val pageCount: Int get() = renderer.pageCount

    override suspend fun pageSize(pageIndex: Int): PdfPageSize = mutex.withLock {
        renderer.openPage(pageIndex).use { PdfPageSize(it.width.toFloat(), it.height.toFloat()) }
    }

    override suspend fun renderPagePng(pageIndex: Int, scale: Float): ByteArray =
        withContext(Dispatchers.IO) {
            mutex.withLock {
                renderer.openPage(pageIndex).use { page ->
                    val bitmap = Bitmap.createBitmap(
                        (page.width * scale).toInt(), (page.height * scale).toInt(),
                        Bitmap.Config.ARGB_8888,
                    )
                    page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    ByteArrayOutputStream().use { out ->
                        bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                        bitmap.recycle()
                        out.toByteArray()
                    }
                }
            }
        }

    /** Text extraction is not supported by PdfRenderer; PDFBox-based text arrives later. */
    override suspend fun extractText(pageIndex: Int): String = ""

    /** PdfRenderer exposes no outline API; chapters stay desktop-only for now. */
    override suspend fun outline(): List<PdfOutlineItem> = emptyList()

    override fun close() {
        renderer.close()
        fd.close()
    }
}

class AndroidPdfEngine : PdfEngine {
    override suspend fun open(source: PdfSource): PdfDocument = withContext(Dispatchers.IO) {
        when (source) {
            is PdfSource.LocalFile -> AndroidPdfDocument(File(source.path))
        }
    }
}

actual fun platformPdfEngine(): PdfEngine = AndroidPdfEngine()
