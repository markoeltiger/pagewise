package com.pagewise.core.model

import kotlinx.datetime.Instant
import kotlinx.serialization.Serializable

enum class ReadingStatus { UNREAD, READING, FINISHED, ARCHIVED }

@Serializable
data class Book(
    val id: String,
    val title: String,
    val author: String?,
    val description: String?,
    val fileId: String,
    val coverId: String?,
    val totalPages: Int?,
    val readingStatus: ReadingStatus,
    val createdAt: Instant,
    val updatedAt: Instant,
)
