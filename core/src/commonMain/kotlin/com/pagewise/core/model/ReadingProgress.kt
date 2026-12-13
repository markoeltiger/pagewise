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

/**
 * The newest position per book, across every device that has read it (PW-061).
 * The library shows this so a part-read book is never presented as unread, and a
 * book opened on another device resumes where it was left rather than at page one.
 */
fun latestPerBook(rows: List<ReadingProgress>): Map<String, ReadingProgress> =
    rows.groupBy { it.bookId }.mapValues { (_, perBook) -> perBook.maxBy { it.updatedAt } }

