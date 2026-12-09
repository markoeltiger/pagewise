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
    fun textSpansOnARotatedPageStayInsideTheDisplayedPage() = runTest {
        PDDocument().use { doc ->
            val page = PDPage(PDRectangle.A4) // 595 x 842 points
            page.rotation = 90 // displayed landscape, turned clockwise
            doc.addPage(page)
            PDPageContentStream(doc, page).use { cs ->
                cs.beginText()
                cs.setFont(PDType1Font(org.apache.pdfbox.pdmodel.font.Standard14Fonts.FontName.HELVETICA), 12f)
                cs.newLineAtOffset(72f, 770f) // raw page space: near the top-left corner
                cs.showText("Rotated Pagewise")
                cs.endText()
            }
            doc.save(file)
        }
        val opened = PdfBoxEngine().open(PdfSource.LocalFile(file.absolutePath))
        val size = opened.pageSize(0)
        assertTrue(size.width > size.height, "displayed page should be landscape, was ${size.width}x${size.height}")
        val spans = opened.textSpans(0)
        val span = spans.firstOrNull { it.text.contains("Rotated") }
            ?: error("no rotated span; pageSize=$size spans=" + spans.joinToString { "${it.text}${it.bounds}" })
        val b = span.bounds
        // Whatever the rotation, a stored rect must land inside the page it is drawn on.
        assertTrue(b.left in 0f..1f && b.right in 0f..1f, "x outside the page: $b")
        assertTrue(b.top in 0f..1f && b.bottom in 0f..1f, "y outside the page: $b")
        assertTrue(b.left < b.right && b.top < b.bottom, "degenerate rect: $b")
        // Turned 90 degrees clockwise the raw top-left corner shows at the top-right.
        assertTrue(b.left > 0.8f, "expected the line near the right edge, got $b (pageSize=$size, all spans=" + spans.joinToString { "${it.text}${it.bounds}" } + ")")
        assertTrue(b.top < 0.2f, "expected the line near the top, got $b")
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
