package com.pagewise.database

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "bookmarks")
data class BookmarkEntity(
    @PrimaryKey val id: String,
    val bookId: String,
    val pageIndex: Int,
    val label: String?,
    val createdAtEpochMs: Long,
)
