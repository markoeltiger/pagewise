package com.pagewise.core.model

import kotlinx.datetime.Instant
import kotlinx.serialization.Serializable

enum class AnnotationType { HIGHLIGHT, UNDERLINE, BOOKMARK }

/**
 * Page-space rectangle, normalized against the original PDF page dimensions.
 * Never device screen coordinates (ADR-0004).
 */
@Serializable
data class PageRect(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
)

@Serializable
data class Annotation(
    val id: String,
    val bookId: String,
    val pageIndex: Int,
    val type: AnnotationType,
    val selectedText: String?,
    val color: String,
    val note: String?,
    val bounds: List<PageRect>,
    val createdAt: Instant,
    val updatedAt: Instant,
)
