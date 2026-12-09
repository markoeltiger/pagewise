package com.pagewise.core.geometry

import com.pagewise.core.model.PageRect
import kotlin.math.abs

/** A rectangle in canvas (screen) pixels. Only ever exists inside a composable. */
data class ScreenRect(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
) {
    val width: Float get() = right - left
    val height: Float get() = bottom - top
}

/** A point in normalized page space: (0,0) is the top-left of the page as displayed. */
data class PagePoint(val x: Float, val y: Float)

/**
 * Page-space geometry (PW-027, ADR-0004).
 *
 * Annotations are stored and synced as [PageRect]s normalized against the page
 * size the reader shows, never as device pixels, so a highlight keeps its place
 * across zoom, window resizes, DPI and platforms. Everything here is pure, so
 * the same rules run on desktop, Android and web and are tested on the JVM.
 */
object PageGeometry {
    /** Slack, in page units, for a tap that lands just outside a line box. */
    const val HIT_TOLERANCE = 0.005f

    /**
     * Orders the edges and clamps them into 0..1. PDF text extraction can
     * overshoot the page edge by a hair; a stored rect is always inside the page.
     */
    fun normalize(rect: PageRect): PageRect {
        val left = minOf(rect.left, rect.right).coerceIn(0f, 1f)
        val right = maxOf(rect.left, rect.right).coerceIn(0f, 1f)
        val top = minOf(rect.top, rect.bottom).coerceIn(0f, 1f)
        val bottom = maxOf(rect.top, rect.bottom).coerceIn(0f, 1f)
        return PageRect(left = left, top = top, right = right, bottom = bottom)
    }

    /** True when the rect is already page space and inside the page. */
    fun isPageSpace(rect: PageRect): Boolean =
        rect.left >= 0f && rect.top >= 0f && rect.right <= 1f && rect.bottom <= 1f &&
            rect.left < rect.right && rect.top < rect.bottom

    /** Page space to canvas pixels. Scales with the canvas, so zoom needs no extra maths. */
    fun toScreen(rect: PageRect, canvasWidth: Float, canvasHeight: Float): ScreenRect {
        val r = normalize(rect)
        return ScreenRect(
            left = r.left * canvasWidth,
            top = r.top * canvasHeight,
            right = r.right * canvasWidth,
            bottom = r.bottom * canvasHeight,
        )
    }

    /** Canvas pixels to page space, the inverse of [toScreen]. */
    fun toPage(x: Float, y: Float, canvasWidth: Float, canvasHeight: Float): PagePoint = PagePoint(
        x = if (canvasWidth <= 0f) 0f else (x / canvasWidth).coerceIn(0f, 1f),
        y = if (canvasHeight <= 0f) 0f else (y / canvasHeight).coerceIn(0f, 1f),
    )

    /** True when the point lands on any of the rects, with [tolerance] page units of slack. */
    fun hitTest(point: PagePoint, rects: List<PageRect>, tolerance: Float = HIT_TOLERANCE): Boolean =
        rects.any { raw ->
            val r = normalize(raw)
            point.x >= r.left - tolerance && point.x <= r.right + tolerance &&
                point.y >= r.top - tolerance && point.y <= r.bottom + tolerance
        }

    /** True when a drag covered less than a line, so it is a tap and not a selection. */
    fun isDegenerate(start: PagePoint, end: PagePoint, tolerance: Float = HIT_TOLERANCE): Boolean =
        abs(end.y - start.y) < tolerance && abs(end.x - start.x) < tolerance

    /**
     * Indices of the rects a selection drag covered: every line whose vertical
     * middle sits between the drag's start and end. Line-level, because the text
     * layer gives one rect per line, not one per glyph.
     */
    fun selectBand(
        rects: List<PageRect>,
        start: PagePoint,
        end: PagePoint,
        tolerance: Float = HIT_TOLERANCE,
    ): List<Int> {
        if (rects.isEmpty()) return emptyList()
        if (isDegenerate(start, end, tolerance)) {
            return rects.indices.filter { hitTest(start, listOf(rects[it]), tolerance) }
        }
        // A drag that starts on the very edge of a line should still take that
        // line, so the band gets the same slack as a tap.
        val low = minOf(start.y, end.y) - tolerance
        val high = maxOf(start.y, end.y) + tolerance
        return rects.indices.filter { i ->
            val r = normalize(rects[i])
            val middle = (r.top + r.bottom) / 2f
            middle in low..high
        }
    }

    /** Quarter turns: the page is displayed rotated, so width and height swap. */
    fun isQuarterTurn(rotationDegrees: Int): Boolean {
        val d = ((rotationDegrees % 360) + 360) % 360
        return d == 90 || d == 270
    }

    /**
     * Page width as displayed: the renderers turn the page, so a /Rotate 90 or
     * 270 page is shown landscape and its text layer has to be turned too.
     */
    fun displayWidth(width: Float, height: Float, rotationDegrees: Int): Float =
        if (isQuarterTurn(rotationDegrees)) height else width

    fun displayHeight(width: Float, height: Float, rotationDegrees: Int): Float =
        if (isQuarterTurn(rotationDegrees)) width else height

    /**
     * Turns a rect from raw page space into displayed space for a PDF /Rotate
     * value, clockwise, the direction the renderers apply.
     */
    fun rotate(rect: PageRect, rotationDegrees: Int): PageRect {
        val r = normalize(rect)
        return when (((rotationDegrees % 360) + 360) % 360) {
            90 -> PageRect(left = 1f - r.bottom, top = r.left, right = 1f - r.top, bottom = r.right)
            180 -> PageRect(left = 1f - r.right, top = 1f - r.bottom, right = 1f - r.left, bottom = 1f - r.top)
            270 -> PageRect(left = r.top, top = 1f - r.right, right = r.bottom, bottom = 1f - r.left)
            else -> r
        }
    }
}
