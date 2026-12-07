package com.pagewise.data

import androidx.room.withTransaction
import com.pagewise.database.AnnotationEntity
import com.pagewise.database.BookEntity
import com.pagewise.database.BookmarkEntity
import com.pagewise.database.CollectionBookEntity
import com.pagewise.database.CollectionEntity
import com.pagewise.database.NoteEntity
import com.pagewise.database.PagewiseDatabase
import com.pagewise.database.ReadingProgressEntity
import com.pagewise.sync.RemoteChange
import com.pagewise.sync.RemoteChangeApplier
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull

/**
 * Applies downloaded remote changes to Room in one transaction per batch
 * (PW-037). Writes go straight to the DAOs, bypassing the repositories, so
 * applied remote changes never re-enter the outbox (no echo loops). The
 * downloader advances its cursor only after this transaction commits, so an
 * interruption replays the same server window on the next run.
 */
class RoomChangeApplier(private val db: PagewiseDatabase) : RemoteChangeApplier {

    override suspend fun apply(changes: List<RemoteChange>) {
        db.withTransaction {
            for (change in changes) applyOne(change)
        }
    }

    private suspend fun applyOne(c: RemoteChange) {
        val p = c.payload
        when (c.entityType) {
            "book" -> if (c.deleted) db.bookDao().delete(c.entityId) else db.bookDao().upsert(bookEntity(p))
            "note" -> if (c.deleted) db.noteDao().delete(c.entityId) else db.noteDao().upsert(noteEntity(p))
            "annotation" -> if (c.deleted) db.annotationDao().delete(c.entityId) else db.annotationDao().upsert(annotationEntity(p))
            "bookmark" -> if (c.deleted) db.bookmarkDao().delete(c.entityId) else db.bookmarkDao().upsert(bookmarkEntity(p))
            "collection" -> if (c.deleted) {
                db.collectionDao().deleteLinks(c.entityId)
                db.collectionDao().delete(c.entityId)
            } else {
                db.collectionDao().upsert(collectionEntity(p))
            }
            "collection_book" -> {
                val collectionId = p.str("collection_id") ?: return
                val bookId = p.str("book_id") ?: return
                if (c.deleted) {
                    db.collectionDao().removeBook(collectionId, bookId)
                } else {
                    db.collectionDao().addBook(CollectionBookEntity(collectionId, bookId))
                }
            }
            "reading_progress" -> {
                val bookId = p.str("book_id") ?: return
                val deviceId = p.str("device_id") ?: return
                if (c.deleted) {
                    db.readingProgressDao().delete(bookId, deviceId)
                } else {
                    db.readingProgressDao().upsert(progressEntity(p, bookId, deviceId))
                }
            }
        }
    }

    private fun bookEntity(p: JsonObject) = BookEntity(
        id = p.str("id") ?: error("book payload missing id"),
        title = p.str("title") ?: "Untitled",
        author = p.str("author"),
        description = p.str("description"),
        filePath = p.str("file_path") ?: "",
        fileHash = p.str("file_hash"),
        totalPages = p.int("total_pages"),
        readingStatus = p.str("reading_status") ?: "UNREAD",
        createdAtEpochMs = p.epochMs("created_at"),
        updatedAtEpochMs = p.epochMs("updated_at"),
    )

    private fun noteEntity(p: JsonObject) = NoteEntity(
        id = p.str("id") ?: error("note payload missing id"),
        bookId = p.str("book_id") ?: error("note payload missing book_id"),
        pageIndex = p.int("page_index"),
        content = p.str("content") ?: "",
        revision = p.long("revision") ?: 0L,
        createdAtEpochMs = p.epochMs("created_at"),
        updatedAtEpochMs = p.epochMs("updated_at"),
    )

    private fun annotationEntity(p: JsonObject) = AnnotationEntity(
        id = p.str("id") ?: error("annotation payload missing id"),
        bookId = p.str("book_id") ?: error("annotation payload missing book_id"),
        pageIndex = p.int("page_index") ?: 0,
        type = p.str("type") ?: "HIGHLIGHT",
        selectedText = p.str("selected_text"),
        color = p.str("color") ?: "YELLOW",
        note = p.str("note"),
        boundsEncoded = encodeBounds(p["bounds"] as? JsonArray),
        createdAtEpochMs = p.epochMs("created_at"),
        updatedAtEpochMs = p.epochMs("updated_at"),
    )

    private fun bookmarkEntity(p: JsonObject) = BookmarkEntity(
        id = p.str("id") ?: error("bookmark payload missing id"),
        bookId = p.str("book_id") ?: error("bookmark payload missing book_id"),
        pageIndex = p.int("page_index") ?: 0,
        label = p.str("label"),
        createdAtEpochMs = p.epochMs("created_at"),
    )

    private fun collectionEntity(p: JsonObject) = CollectionEntity(
        id = p.str("id") ?: error("collection payload missing id"),
        name = p.str("name") ?: "Collection",
        createdAtEpochMs = p.epochMs("created_at"),
        updatedAtEpochMs = p.epochMs("updated_at"),
    )

    private fun progressEntity(p: JsonObject, bookId: String, deviceId: String) = ReadingProgressEntity(
        bookId = bookId,
        deviceId = deviceId,
        pageIndex = p.int("page_index") ?: 0,
        scrollOffset = (p.dbl("scroll_offset") ?: 0.0).toFloat(),
        zoomScale = (p.dbl("zoom_scale") ?: 1.0).toFloat(),
        updatedAtEpochMs = p.epochMs("updated_at"),
    )

    /** [[l,t,r,b],...] -> "left,top,right,bottom;..." (inverse of SyncRecorder). */
    private fun encodeBounds(bounds: JsonArray?): String {
        if (bounds == null) return ""
        val sb = StringBuilder()
        for (rect in bounds) {
            val parts = (rect as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.doubleOrNull } ?: continue
            if (parts.size == 4) {
                sb.append(parts.joinToString(",") { it.toString() }).append(';')
            }
        }
        return sb.toString()
    }

    private fun JsonObject.str(key: String): String? = (this[key] as? JsonPrimitive)?.contentOrNull
    private fun JsonObject.int(key: String): Int? = (this[key] as? JsonPrimitive)?.intOrNull
    private fun JsonObject.long(key: String): Long? = (this[key] as? JsonPrimitive)?.longOrNull
    private fun JsonObject.dbl(key: String): Double? = (this[key] as? JsonPrimitive)?.doubleOrNull

    /** Server ISO-8601 timestamp -> epoch ms; falls back to now when absent. */
    private fun JsonObject.epochMs(key: String): Long =
        str(key)?.let { text ->
            runCatching { kotlinx.datetime.Instant.parse(text).toEpochMilliseconds() }.getOrNull()
        } ?: kotlin.time.Clock.System.now().toEpochMilliseconds()
}
