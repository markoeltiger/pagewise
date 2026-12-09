package com.pagewise.core

import com.pagewise.core.geometry.PageGeometry
import com.pagewise.core.geometry.PagePoint
import com.pagewise.core.model.PageRect
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PageGeometryTest {
    private val line = PageRect(left = 0.1f, top = 0.2f, right = 0.5f, bottom = 0.24f)

    private fun assertClose(expected: Float, actual: Float, tolerance: Float = 0.0001f) =
        assertTrue(abs(expected - actual) <= tolerance, "expected $expected, got $actual")

    @Test
    fun normalizeOrdersEdgesAndClampsToPage() {
        val flipped = PageGeometry.normalize(PageRect(0.6f, 0.3f, 0.2f, 0.1f))
        assertClose(0.2f, flipped.left); assertClose(0.6f, flipped.right)
        assertClose(0.1f, flipped.top); assertClose(0.3f, flipped.bottom)

        val overshoot = PageGeometry.normalize(PageRect(-0.02f, -0.1f, 1.04f, 1.5f))
        assertEquals(PageRect(0f, 0f, 1f, 1f), overshoot)
        assertTrue(PageGeometry.isPageSpace(overshoot))
    }

    @Test
    fun screenRectScalesWithCanvasSoZoomKeepsAlignment() {
        val atOne = PageGeometry.toScreen(line, canvasWidth = 600f, canvasHeight = 800f)
        val atThree = PageGeometry.toScreen(line, canvasWidth = 1800f, canvasHeight = 2400f)
        // Same page-space rect, three times the canvas: three times the pixels, same place.
        assertClose(atOne.left * 3f, atThree.left)
        assertClose(atOne.top * 3f, atThree.top)
        assertClose(atOne.width * 3f, atThree.width)
        assertClose(atOne.height * 3f, atThree.height)
        // Fractional position is unchanged, which is what survives a zoom or a window resize.
        assertClose(line.left, atThree.left / 1800f)
        assertClose(line.bottom, atThree.bottom / 2400f)
    }

    @Test
    fun toPageInvertsToScreen() {
        val screen = PageGeometry.toScreen(line, 1024f, 768f)
        val point = PageGeometry.toPage(screen.right, screen.bottom, 1024f, 768f)
        assertClose(line.right, point.x)
        assertClose(line.bottom, point.y)
        // Out-of-canvas taps clamp instead of producing page coordinates outside 0..1.
        val clamped = PageGeometry.toPage(-40f, 900f, 1024f, 768f)
        assertClose(0f, clamped.x); assertClose(1f, clamped.y)
        assertEquals(PagePoint(0f, 0f), PageGeometry.toPage(10f, 10f, 0f, 0f))
    }

    @Test
    fun hitTestUsesToleranceAndMissesCleanly() {
        assertTrue(PageGeometry.hitTest(PagePoint(0.3f, 0.22f), listOf(line)))
        // Just above the line box: inside the tolerance.
        assertTrue(PageGeometry.hitTest(PagePoint(0.3f, 0.2f - 0.004f), listOf(line)))
        // Far above it: a miss, so tapping elsewhere on the page does not toggle this highlight.
        assertFalse(PageGeometry.hitTest(PagePoint(0.3f, 0.6f), listOf(line)))
        assertFalse(PageGeometry.hitTest(PagePoint(0.9f, 0.22f), listOf(line)))
        assertFalse(PageGeometry.hitTest(PagePoint(0.3f, 0.22f), emptyList()))
        // Several lines in one annotation: any of them counts.
        val second = PageRect(0.1f, 0.3f, 0.4f, 0.34f)
        assertTrue(PageGeometry.hitTest(PagePoint(0.2f, 0.32f), listOf(line, second)))
    }

    @Test
    fun selectBandPicksEveryLineTheDragCovered() {
        val lines = listOf(
            PageRect(0.1f, 0.10f, 0.9f, 0.13f),
            PageRect(0.1f, 0.15f, 0.9f, 0.18f),
            PageRect(0.1f, 0.20f, 0.9f, 0.23f),
        )
        // Dragged from the middle of the first line to the middle of the third.
        assertEquals(listOf(0, 1, 2), PageGeometry.selectBand(lines, PagePoint(0.5f, 0.115f), PagePoint(0.5f, 0.215f)))
        // Upwards works the same.
        assertEquals(listOf(0, 1, 2), PageGeometry.selectBand(lines, PagePoint(0.5f, 0.215f), PagePoint(0.5f, 0.115f)))
        // A short drag inside one line picks only that line.
        assertEquals(listOf(1), PageGeometry.selectBand(lines, PagePoint(0.2f, 0.16f), PagePoint(0.6f, 0.17f)))
        // A tap (no drag) picks the line under the point, and nothing when there is no line.
        assertEquals(listOf(2), PageGeometry.selectBand(lines, PagePoint(0.5f, 0.21f), PagePoint(0.5f, 0.21f)))
        assertEquals(emptyList(), PageGeometry.selectBand(lines, PagePoint(0.5f, 0.9f), PagePoint(0.5f, 0.9f)))
        assertEquals(emptyList(), PageGeometry.selectBand(emptyList(), PagePoint(0.5f, 0.5f), PagePoint(0.5f, 0.6f)))
    }

    @Test
    fun degenerateDragIsATapNotASelection() {
        assertTrue(PageGeometry.isDegenerate(PagePoint(0.5f, 0.5f), PagePoint(0.501f, 0.5f)))
        assertFalse(PageGeometry.isDegenerate(PagePoint(0.5f, 0.5f), PagePoint(0.5f, 0.56f)))
    }

    @Test
    fun quarterTurnSwapsDisplayedSize() {
        assertClose(842f, PageGeometry.displayWidth(595f, 842f, 90))
        assertClose(595f, PageGeometry.displayHeight(595f, 842f, 90))
        assertClose(842f, PageGeometry.displayWidth(595f, 842f, 270))
        assertClose(595f, PageGeometry.displayWidth(595f, 842f, 0))
        assertClose(595f, PageGeometry.displayWidth(595f, 842f, 180))
        assertClose(842f, PageGeometry.displayWidth(595f, 842f, -90)) // -90 is a quarter turn like 270
    }

    @Test
    fun rotateMovesRectsClockwiseAndRoundTrips() {
        val topLeft = PageRect(0f, 0f, 0.2f, 0.1f)
        // A page turned 90 degrees clockwise puts its top-left corner at the top-right.
        val turned = PageGeometry.rotate(topLeft, 90)
        assertClose(0.9f, turned.left); assertClose(1f, turned.right)
        assertClose(0f, turned.top); assertClose(0.2f, turned.bottom)

        val back = PageGeometry.rotate(PageGeometry.rotate(line, 90), 270)
        assertClose(line.left, back.left); assertClose(line.top, back.top)
        assertClose(line.right, back.right); assertClose(line.bottom, back.bottom)

        val full = PageGeometry.rotate(PageGeometry.rotate(line, 90), 270)
        assertTrue(PageGeometry.isPageSpace(full))
        assertTrue(PageGeometry.isPageSpace(PageGeometry.rotate(line, 180)))
    }
}
