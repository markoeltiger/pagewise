package com.pagewise.app.reader

/**
 * Page rendering scale (PW-062).
 *
 * A page is drawn as a bitmap stretched into the page box, so the bitmap has to be
 * rendered at least one pixel per screen pixel at the current zoom or the text goes
 * soft when you zoom in. That scale is computed from the real display width rather
 * than assumed, and then capped by how much memory this device can spare.
 */

/** How long a zoom change must be still before pages are re-rendered at the new scale. */
internal const val ZOOM_SETTLE_MS = 180L

/** Above this scale a page bitmap is large enough that fewer pages are kept alive. */
internal const val SHARP_RENDER_THRESHOLD = 3f

/** A little oversampling so a page is still acceptable between re-renders. */
private const val RENDER_HEADROOM = 1.15f

/** Rough page area in points used to turn a memory budget into a scale. */
internal const val REFERENCE_PAGE_WIDTH_PT = 612f
internal const val REFERENCE_PAGE_HEIGHT_PT = 792f

/**
 * Scale to render a page at so that one bitmap pixel covers one screen pixel when the
 * page is drawn [displayWidthPx] wide, never below 0.5 (unreadable) and never above
 * [cap] (what this device can hold).
 */
internal fun renderScaleFor(displayWidthPx: Float, pageWidthPt: Float, cap: Float): Float {
    val safePageWidth = if (pageWidthPt > 1f) pageWidthPt else REFERENCE_PAGE_WIDTH_PT
    val safeDisplay = if (displayWidthPx > 1f) displayWidthPx else safePageWidth
    return (safeDisplay / safePageWidth * RENDER_HEADROOM).coerceIn(0.5f, cap.coerceAtLeast(0.5f))
}

/**
 * The largest scale whose bitmap still fits the per-page share of [budgetBytes].
 * RGBA is four bytes a pixel.
 */
internal fun scaleForBitmapBudget(budgetBytes: Long): Float {
    val area = REFERENCE_PAGE_WIDTH_PT * REFERENCE_PAGE_HEIGHT_PT
    val perPage = budgetBytes.toDouble() / 4.0 / area
    if (perPage <= 0.0) return 0.5f
    return kotlin.math.sqrt(perPage).toFloat().coerceIn(0.5f, 8f)
}
