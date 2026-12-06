package com.pagewise.pdf

import kotlinx.coroutines.test.runTest
import org.apache.pdfbox.pdmodel.PDDocument
import org.apache.pdfbox.pdmodel.PDPage
import org.apache.pdfbox.pdmodel.common.PDRectangle
import org.apache.pdfbox.pdmodel.font.PDType1Font
import org.apache.pdfbox.pdmodel.PDPageContentStream
import java.io.File
import kotlin.test.Test
import kotlin.test.AfterTest
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PdfBoxEngineTest {
    private val file = File.createTempFile("pagewise-test", ".pdf")

    @AfterTest
    fun cleanup() { file.delete() }

    @Test
    fun openRenderAndExtract() = runTest {
        PDDocument().use { doc ->
            doc.addPage(PDPage(PDRectangle.A4))
            doc.addPage(PDPage(PDRectangle.A4))
            doc.save(file)
        }
        val opened = PdfBoxEngine().open(PdfSource.LocalFile(file.absolutePath))
        assertEquals(2, opened.pageCount)
        val size = opened.pageSize(0)
        assertTrue(size.width > 500 && size.height > 700) // A4 in points
        val png = opened.renderPagePng(0, 1.0f)
        assertTrue(png.isNotEmpty())
        assertEquals(byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47).toList(), png.take(4)) // PNG magic
        opened.close()
    }

    @Test
    fun textSpansHaveNormalizedPageBounds() = runTest {
        PDDocument().use { doc ->
            val page = PDPage(PDRectangle.A4)
            doc.addPage(page)
            PDPageContentStream(doc, page).use { cs ->
                cs.beginText()
                cs.setFont(PDType1Font(org.apache.pdfbox.pdmodel.font.Standard14Fonts.FontName.HELVETICA), 12f)
                cs.newLineAtOffset(72f, 700f)
                cs.showText("Hello Pagewise")
                cs.endText()
            }
            doc.save(file)
        }
        val opened = PdfBoxEngine().open(PdfSource.LocalFile(file.absolutePath))
        val spans = opened.textSpans(0)
        assertTrue(spans.isNotEmpty())
        assertTrue(spans.any { it.text.contains("Hello Pagewise") })
        for (span in spans) {
            assertTrue(span.bounds.left in 0f..1f && span.bounds.right in 0f..1f)
            assertTrue(span.bounds.top in 0f..1f && span.bounds.bottom in 0f..1f)
            assertTrue(span.bounds.left < span.bounds.right)
            assertTrue(span.bounds.top < span.bounds.bottom)
        }
        assertTrue(opened.extractText(0).contains("Hello Pagewise"))
        opened.close()
    }
}
