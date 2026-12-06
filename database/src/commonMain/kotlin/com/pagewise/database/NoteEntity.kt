package com.pagewise.database

import androidx.room.Entity
import androidx.room.PrimaryKey

/** Free-form notes attached to a book, optionally pinned to a page (PW-024). */
@Entity(tableName = "notes")
data class NoteEntity(
    @PrimaryKey val id: String,
    val bookId: String,
    val pageIndex: Int?,
    val content: String,
    val revision: Long,
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long,
)
