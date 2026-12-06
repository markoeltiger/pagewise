package com.pagewise.core.model

import kotlinx.datetime.Instant
import kotlinx.serialization.Serializable

@Serializable
data class Note(
    val id: String,
    val bookId: String,
    val pageIndex: Int?,
    val content: String,
    val revision: Long,
    val createdAt: Instant,
    val updatedAt: Instant,
)

@Serializable
data class Bookmark(
    val id: String,
    val bookId: String,
    val pageIndex: Int,
    val label: String?,
    val createdAt: Instant,
)
