package com.pagewise.core.model

import kotlinx.datetime.Instant
import kotlinx.serialization.Serializable

@Serializable
data class Collection(
    val id: String,
    val name: String,
    val createdAt: Instant,
    val updatedAt: Instant,
)

@Serializable
data class Tag(
    val id: String,
    val name: String,
)
