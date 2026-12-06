package com.pagewise.core.model

import kotlinx.datetime.Instant
import kotlinx.serialization.Serializable

/**
 * Per-device progress record. The "latest reading position" shown to the user is
 * computed across devices, never blindly overwritten by a stale session (ADR-0006).
 */
@Serializable
data class ReadingProgress(
    val bookId: String,
    val deviceId: String,
    val pageIndex: Int,
    val scrollOffset: Float,
    val zoomScale: Float,
    val updatedAt: Instant,
)
