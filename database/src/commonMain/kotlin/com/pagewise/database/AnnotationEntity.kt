package com.pagewise.database

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Highlights/underlines/bookmarks (PW-024). Bounds are stored encoded as
 * "left,top,right,bottom;..." in page space, normalized against PDF page
 * dimensions (ADR-0004).
 */
@Entity(tableName = "annotations")
data class AnnotationEntity(
    @PrimaryKey val id: String,
    val bookId: String,
    val pageIndex: Int,
    val type: String,
    val selectedText: String?,
    val color: String,
    val note: String?,
    val boundsEncoded: String,
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long,
)
