package com.pagewise.database

import androidx.room.Entity

/** Per-device progress (ADR-0006): latest position is computed, never blindly overwritten. */
@Entity(tableName = "reading_progress", primaryKeys = ["bookId", "deviceId"])
data class ReadingProgressEntity(
    val bookId: String,
    val deviceId: String,
    val pageIndex: Int,
    val scrollOffset: Float,
    val zoomScale: Float,
    val updatedAtEpochMs: Long,
)
