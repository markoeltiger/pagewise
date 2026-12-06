package com.pagewise.database

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "collections")
data class CollectionEntity(
    @PrimaryKey val id: String,
    val name: String,
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long,
)

@Entity(tableName = "collection_books", primaryKeys = ["collectionId", "bookId"])
data class CollectionBookEntity(
    val collectionId: String,
    val bookId: String,
)
