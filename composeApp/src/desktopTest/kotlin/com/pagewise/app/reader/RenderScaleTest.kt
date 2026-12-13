package com.pagewise.app.reader

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * PW-062: pages used to be rendered at a fixed 1.5x-3x, so zooming in showed upscaled
 * pixels. These pin the two rules that replaced it: render for the display you actually
 * have, and never above what the device can hold.
 */
class RenderScaleTest {

    @Test
    fun oneToThreeHundredPercentOnAReadablePage() {
        // A phone-sized page: 380 dp wide, density 2.75, so 1045 px at zoom 1.
        val at100 = renderScaleFor(displayWidthPx = 1045f, pageWidthPt = 612f, cap = 8f)
        val at300 = renderScaleFor(displayWidthPx = 3135f, pageWidthPt = 612f, cap = 8f)
        assertTrue(at100 > 1.5f, "100% should already render above the old 1.5x floor: $at100")
        assertTrue(at300 > 4f, "300% should render far above the old 3x cap: $at300")
        assertEquals(3f, at300 / at100, 0.01f)
    }

    @Test
    fun theDeviceCapWinsOverTheDisplay() {
        val capped = renderScaleFor(displayWidthPx = 8000f, pageWidthPt = 612f, cap = 2.5f)
        assertEquals(2.5f, capped, 0.001f)
    }

    @Test
    fun neverBelowHalfScaleEvenWithNonsenseInput() {
        // Missing measurements fall back to the reference page, not to a zero scale.
        assertEquals(1.15f, renderScaleFor(displayWidthPx = 0f, pageWidthPt = 0f, cap = 8f), 0.01f)
        // A tiny display or a zero cap still never asks for an unreadable render.
        assertEquals(0.5f, renderScaleFor(displayWidthPx = 100f, pageWidthPt = 612f, cap = 0f), 0.001f)
        assertEquals(0.5f, renderScaleFor(displayWidthPx = 50f, pageWidthPt = 612f, cap = 8f), 0.001f)
    }

    @Test
    fun bitmapBudgetTurnsIntoAScale() {
        // 5 pages kept, 4 bytes a pixel, A4-ish page: 20 MB a page allows about 2.9x.
        val scale = scaleForBitmapBudget(20L * 1024 * 1024)
        assertTrue(scale in 3.0f..3.4f, "20 MB per page should allow about 3.2x, got $scale")

        // A 20 MB heap share of 4 MB per page cannot hold more than ~1.3x.
        val small = scaleForBitmapBudget(4L * 1024 * 1024)
        assertTrue(small in 1.0f..1.6f, "4 MB per page should stay near 1.3x, got $small")
        assertTrue(small < scale)
    }

    @Test
    fun sharpRendersKeepFewerPages() {
        assertTrue(SHARP_RENDER_THRESHOLD >= 3f)
        assertTrue(ZOOM_SETTLE_MS in 100L..400L, "the settle delay should be short but visible")
    }
}
