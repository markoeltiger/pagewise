package com.pagewise.database

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "books")
data class BookEntity(
    @PrimaryKey val id: String,
    val title: String,
    val author: String?,
    val description: String?,
    val filePath: String,
    val fileHash: String?,
    val totalPages: Int?,
    val readingStatus: String,
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long,
)
