package com.pagewise.data

import com.pagewise.database.AnnotationEntity
import com.pagewise.database.BookEntity
import com.pagewise.database.BookmarkEntity
import com.pagewise.database.CollectionEntity
import com.pagewise.database.CollectionBookEntity
import com.pagewise.database.NoteEntity
import com.pagewise.database.PagewiseDatabase
import com.pagewise.database.ReadingProgressEntity
import com.pagewise.database.SyncOperationEntity
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import java.util.UUID

/**
 * Records sync outbox operations inside the same Room transaction as the
 * local write that produced them (TDD section 10 "Local write", PW-036).
 * Payloads use server column names (TDD section 9); owner_id is injected
 * by the transport at upload time from the active session.
 */
class SyncRecorder(private val db: PagewiseDatabase) {

    suspend fun record(entityType: String, entityId: String, kind: Kind, payload: JsonObject) {
        db.syncOperationDao().record(
            SyncOperationEntity(
                operationId = UUID.randomUUID().toString(),
                entityType = entityType, entityId = entityId, kind = kind.name,
                payloadJson = payload.toString(), revision = 0,
                createdAtEpochMs = kotlin.time.Clock.System.now().toEpochMilliseconds(),
            )
        )
    }

    enum class Kind { UPSERT, DELETE }

    suspend fun upsert(e: BookEntity) = record("book", e.id, Kind.UPSERT, buildJsonObject {
        put("id", JsonPrimitive(e.id))
        put("title", JsonPrimitive(e.title))
        e.author?.let { put("author", JsonPrimitive(it)) }
        e.description?.let { put("description", JsonPrimitive(it)) }
        put("file_path", JsonPrimitive(e.filePath))
        e.fileHash?.let { put("file_hash", JsonPrimitive(it)) }
        e.totalPages?.let { put("total_pages", JsonPrimitive(it)) }
        put("reading_status", JsonPrimitive(e.readingStatus))
    })

    suspend fun deleteBook(id: String) = record("book", id, Kind.DELETE, idPayload(id))

    suspend fun upsert(e: NoteEntity) = record("note", e.id, Kind.UPSERT, buildJsonObject {
        put("id", JsonPrimitive(e.id))
        put("book_id", JsonPrimitive(e.bookId))
        e.pageIndex?.let { put("page_index", JsonPrimitive(it)) }
        put("content", JsonPrimitive(e.content))
        put("revision", JsonPrimitive(e.revision))
    })

    suspend fun deleteNote(id: String) = record("note", id, Kind.DELETE, idPayload(id))

    suspend fun upsert(e: AnnotationEntity) = record("annotation", e.id, Kind.UPSERT, buildJsonObject {
        put("id", JsonPrimitive(e.id))
        put("book_id", JsonPrimitive(e.bookId))
        put("page_index", JsonPrimitive(e.pageIndex))
        put("type", JsonPrimitive(e.type))
        e.selectedText?.let { put("selected_text", JsonPrimitive(it)) }
        put("color", JsonPrimitive(e.color))
        e.note?.let { put("note", JsonPrimitive(it)) }
        put("bounds", decodeBounds(e.boundsEncoded))
        put("revision", JsonPrimitive(1))
    })

    suspend fun deleteAnnotation(id: String) = record("annotation", id, Kind.DELETE, idPayload(id))

    suspend fun upsert(e: ReadingProgressEntity) = record("reading_progress", "${e.bookId}:${e.deviceId}", Kind.UPSERT, buildJsonObject {
        put("book_id", JsonPrimitive(e.bookId))
        put("device_id", JsonPrimitive(e.deviceId))
        put("page_index", JsonPrimitive(e.pageIndex))
        put("scroll_offset", JsonPrimitive(e.scrollOffset.toDouble()))
        put("zoom_scale", JsonPrimitive(e.zoomScale.toDouble()))
    })

    suspend fun upsert(e: BookmarkEntity) = record("bookmark", e.id, Kind.UPSERT, buildJsonObject {
        put("id", JsonPrimitive(e.id))
        put("book_id", JsonPrimitive(e.bookId))
        put("page_index", JsonPrimitive(e.pageIndex))
        e.label?.let { put("label", JsonPrimitive(it)) }
    })

    suspend fun deleteBookmark(id: String) = record("bookmark", id, Kind.DELETE, idPayload(id))

    suspend fun upsert(e: CollectionEntity) = record("collection", e.id, Kind.UPSERT, buildJsonObject {
        put("id", JsonPrimitive(e.id))
        put("name", JsonPrimitive(e.name))
    })

    suspend fun deleteCollection(id: String) = record("collection", id, Kind.DELETE, idPayload(id))

    suspend fun addBook(e: CollectionBookEntity) = record("collection_book", "${e.collectionId}:${e.bookId}", Kind.UPSERT, buildJsonObject {
        put("collection_id", JsonPrimitive(e.collectionId))
        put("book_id", JsonPrimitive(e.bookId))
    })

    suspend fun removeBook(e: CollectionBookEntity) = record("collection_book", "${e.collectionId}:${e.bookId}", Kind.DELETE, buildJsonObject {
        put("collection_id", JsonPrimitive(e.collectionId))
        put("book_id", JsonPrimitive(e.bookId))
    })

    private fun idPayload(id: String) = buildJsonObject { put("id", JsonPrimitive(id)) }

    /** "left,top,right,bottom;..." -> [[l,t,r,b],...] for the jsonb bounds column. */
    private fun decodeBounds(encoded: String): JsonArray = buildJsonArray {
        if (encoded.isBlank()) return@buildJsonArray
        for (rect in encoded.trimEnd(';').split(';')) {
            val parts = rect.split(',').mapNotNull { it.toFloatOrNull() }
            if (parts.size == 4) {
                add(buildJsonArray { parts.forEach { add(JsonPrimitive(it.toDouble())) } })
            }
        }
    }
}
