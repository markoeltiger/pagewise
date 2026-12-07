package com.pagewise.app.idb

import com.pagewise.app.newId
import com.pagewise.core.model.Annotation
import com.pagewise.core.model.AnnotationType
import com.pagewise.core.model.Book
import com.pagewise.core.model.Bookmark
import com.pagewise.core.model.Collection
import com.pagewise.core.model.Note
import com.pagewise.core.model.PageRect
import com.pagewise.core.model.ReadingProgress
import com.pagewise.core.model.ReadingStatus
import com.pagewise.sync.CursorStore
import com.pagewise.sync.OutboxStore
import com.pagewise.sync.RemoteChange
import com.pagewise.sync.RemoteChangeApplier
import com.pagewise.sync.SyncCursor
import com.pagewise.sync.SyncOperation
import kotlin.js.JsString
import kotlin.js.toList
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.coroutines.await
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull

/**
 * Web sync persistence and mapping (PW-036/037 web part). Entities live in
 * IndexedDB as JSON strings; the outbox and cursors are two more stores.
 * Entity writes and their outbox records are two sequential puts, not one
 * atomic transaction: the JS bridge exposes single-store operations only.
 * The window between them is small, web is a secondary platform, and the
 * reconciliation pass repairs a missed upload. If atomicity becomes
 * required, extend pagewise-idb.js with a multi-store batch put.
 */

@Serializable
private data class OutboxEntry(
    val operation: SyncOperation,
    val attempts: Int = 0,
    val nextAttemptAtEpochMs: Long? = null,
    val lastError: String? = null,
)

private val entrySerializer = OutboxEntry.serializer()
private val cursorSerializer = SyncCursor.serializer()
private val linksSerializer = ListSerializer(String.serializer())

private suspend fun idbGetString(store: String, key: String): String? =
    (idbGet(store, key).await() as? JsString)?.toString()

private suspend fun idbAllStrings(store: String): List<String> {
    val raw = idbGetAllRaw(store).await() as? kotlin.js.JsArray<*> ?: return emptyList()
    return raw.toList().mapNotNull { (it as? JsString)?.toString() }
}

/** IndexedDB-backed outbox (PW-036 web part). */
class IdbOutboxStore : OutboxStore {
    private suspend fun getEntry(id: String): OutboxEntry? =
        idbGetString("outbox", id)?.let { runCatching { idbJson.decodeFromString(entrySerializer, it) }.getOrNull() }

    override suspend fun record(operation: SyncOperation) {
        if (getEntry(operation.operationId) != null) return
        idbPut("outbox", operation.operationId, idbJson.encodeToString(entrySerializer, OutboxEntry(operation))).await()
    }

    override suspend fun pending(now: kotlinx.datetime.Instant): List<SyncOperation> =
        idbAllStrings("outbox")
            .mapNotNull { runCatching { idbJson.decodeFromString(entrySerializer, it) }.getOrNull() }
            .filter { it.nextAttemptAtEpochMs == null || it.nextAttemptAtEpochMs <= now.toEpochMilliseconds() }
            .sortedBy { it.operation.createdAt }
            .map { it.operation }

    override suspend fun remove(operationIds: List<String>) {
        for (id in operationIds) idbDelete("outbox", id).await()
    }

    override suspend fun markAttempt(operationId: String, attempts: Int, nextAttemptAt: kotlinx.datetime.Instant?, lastError: String?) {
        val entry = getEntry(operationId) ?: return
        idbPut("outbox", operationId, idbJson.encodeToString(entrySerializer,
            entry.copy(attempts = attempts, nextAttemptAtEpochMs = nextAttemptAt?.toEpochMilliseconds(), lastError = lastError))).await()
    }

    override suspend fun attemptsOf(operationId: String): Pair<Int, kotlinx.datetime.Instant?> {
        val entry = getEntry(operationId) ?: return 0 to null
        return entry.attempts to entry.nextAttemptAtEpochMs?.let { Instant.fromEpochMilliseconds(it) }
    }
}

/** IndexedDB-backed download cursors (PW-037 web part). */
class IdbCursorStore : CursorStore {
    override suspend fun load(deviceId: String): SyncCursor? =
        idbGetString("cursors", deviceId)?.let { runCatching { idbJson.decodeFromString(cursorSerializer, it) }.getOrNull() }

    override suspend fun save(cursor: SyncCursor) {
        idbPut("cursors", cursor.deviceId, idbJson.encodeToString(cursorSerializer, cursor)).await()
    }
}

/** Records outbox operations for web local writes (payloads use server column names). */
class WebSyncRecorder {
    private suspend fun record(entityType: String, entityId: String, kind: SyncOperation.Kind, payload: JsonObject) {
        val op = SyncOperation(
            operationId = newId("op"),
            entityType = entityType, entityId = entityId, kind = kind,
            payloadJson = payload.toString(), revision = 0,
            createdAt = Clock.System.now(),
        )
        idbPut("outbox", op.operationId, idbJson.encodeToString(entrySerializer, OutboxEntry(op))).await()
    }

    private fun idPayload(id: String) = buildJsonObject { put("id", JsonPrimitive(id)) }

    suspend fun upsert(b: Book) = record("book", b.id, SyncOperation.Kind.UPSERT, buildJsonObject {
        put("id", JsonPrimitive(b.id))
        put("title", JsonPrimitive(b.title))
        b.author?.let { put("author", JsonPrimitive(it)) }
        b.description?.let { put("description", JsonPrimitive(it)) }
        put("file_path", JsonPrimitive(b.fileId))
        // On web the file id IS the content hash (IndexedDB files store key).
        if (b.fileId.length == 64) put("file_hash", JsonPrimitive(b.fileId))
        b.totalPages?.let { put("total_pages", JsonPrimitive(it)) }
        put("reading_status", JsonPrimitive(b.readingStatus.name))
    })

    suspend fun deleteBook(id: String) = record("book", id, SyncOperation.Kind.DELETE, idPayload(id))

    suspend fun upsert(n: Note) = record("note", n.id, SyncOperation.Kind.UPSERT, buildJsonObject {
        put("id", JsonPrimitive(n.id))
        put("book_id", JsonPrimitive(n.bookId))
        n.pageIndex?.let { put("page_index", JsonPrimitive(it)) }
        put("content", JsonPrimitive(n.content))
        put("revision", JsonPrimitive(n.revision))
    })

    suspend fun deleteNote(id: String) = record("note", id, SyncOperation.Kind.DELETE, idPayload(id))

    suspend fun upsert(a: Annotation) = record("annotation", a.id, SyncOperation.Kind.UPSERT, buildJsonObject {
        put("id", JsonPrimitive(a.id))
        put("book_id", JsonPrimitive(a.bookId))
        put("page_index", JsonPrimitive(a.pageIndex))
        put("type", JsonPrimitive(a.type.name))
        a.selectedText?.let { put("selected_text", JsonPrimitive(it)) }
        put("color", JsonPrimitive(a.color))
        a.note?.let { put("note", JsonPrimitive(it)) }
        put("bounds", buildJsonArray {
            for (r in a.bounds) add(buildJsonArray {
                add(JsonPrimitive(r.left.toDouble())); add(JsonPrimitive(r.top.toDouble()))
                add(JsonPrimitive(r.right.toDouble())); add(JsonPrimitive(r.bottom.toDouble()))
            })
        })
        put("revision", JsonPrimitive(1))
    })

    suspend fun deleteAnnotation(id: String) = record("annotation", id, SyncOperation.Kind.DELETE, idPayload(id))

    suspend fun upsert(p: ReadingProgress) = record("reading_progress", "${p.bookId}:${p.deviceId}", SyncOperation.Kind.UPSERT, buildJsonObject {
        put("book_id", JsonPrimitive(p.bookId))
        put("device_id", JsonPrimitive(p.deviceId))
        put("page_index", JsonPrimitive(p.pageIndex))
        put("scroll_offset", JsonPrimitive(p.scrollOffset.toDouble()))
        put("zoom_scale", JsonPrimitive(p.zoomScale.toDouble()))
    })

    suspend fun upsert(b: Bookmark) = record("bookmark", b.id, SyncOperation.Kind.UPSERT, buildJsonObject {
        put("id", JsonPrimitive(b.id))
        put("book_id", JsonPrimitive(b.bookId))
        put("page_index", JsonPrimitive(b.pageIndex))
        b.label?.let { put("label", JsonPrimitive(it)) }
    })

    suspend fun deleteBookmark(id: String) = record("bookmark", id, SyncOperation.Kind.DELETE, idPayload(id))

    suspend fun upsert(c: Collection) = record("collection", c.id, SyncOperation.Kind.UPSERT, buildJsonObject {
        put("id", JsonPrimitive(c.id))
        put("name", JsonPrimitive(c.name))
    })

    suspend fun deleteCollection(id: String) = record("collection", id, SyncOperation.Kind.DELETE, idPayload(id))

    suspend fun addBook(collectionId: String, bookId: String) =
        record("collection_book", "$collectionId:$bookId", SyncOperation.Kind.UPSERT, buildJsonObject {
            put("collection_id", JsonPrimitive(collectionId))
            put("book_id", JsonPrimitive(bookId))
        })

    suspend fun removeBook(collectionId: String, bookId: String) =
        record("collection_book", "$collectionId:$bookId", SyncOperation.Kind.DELETE, buildJsonObject {
            put("collection_id", JsonPrimitive(collectionId))
            put("book_id", JsonPrimitive(bookId))
        })
}

/** Applies downloaded remote changes into the IndexedDB stores (PW-037 web part). */
class IdbChangeApplier : RemoteChangeApplier {

    private val books = IdbStore("books", Book.serializer()) { it.id }
    private val notes = IdbStore("notes", Note.serializer()) { it.id }
    private val annotations = IdbStore("annotations", Annotation.serializer()) { it.id }
    private val bookmarks = IdbStore("bookmarks", Bookmark.serializer()) { it.id }
    private val collections = IdbStore("collections", Collection.serializer()) { it.id }
    private val progress = IdbStore("progress", ReadingProgress.serializer()) { "${it.bookId}:${it.deviceId}" }

    override suspend fun apply(changes: List<RemoteChange>) {
        for (c in changes) runCatching { applyOne(c) }
    }

    private suspend fun applyOne(c: RemoteChange) {
        val p = c.payload
        when (c.entityType) {
            "book" -> if (c.deleted) books.remove(c.entityId) else books.put(bookDomain(p))
            "note" -> if (c.deleted) notes.remove(c.entityId) else notes.put(noteDomain(p))
            "annotation" -> if (c.deleted) annotations.remove(c.entityId) else annotations.put(annotationDomain(p))
            "bookmark" -> if (c.deleted) bookmarks.remove(c.entityId) else bookmarks.put(bookmarkDomain(p))
            "collection" -> if (c.deleted) {
                collections.remove(c.entityId)
                saveLinks(c.entityId, emptyList())
            } else {
                collections.put(collectionDomain(p))
            }
            "collection_book" -> {
                val collectionId = p.str("collection_id") ?: return
                val bookId = p.str("book_id") ?: return
                val current = loadLinks(collectionId)
                if (c.deleted) {
                    saveLinks(collectionId, current - bookId)
                } else if (bookId !in current) {
                    saveLinks(collectionId, current + bookId)
                }
            }
            "reading_progress" -> {
                val bookId = p.str("book_id") ?: return
                val deviceId = p.str("device_id") ?: return
                if (c.deleted) {
                    progress.remove("$bookId:$deviceId")
                } else {
                    progress.put(ReadingProgress(
                        bookId = bookId, deviceId = deviceId,
                        pageIndex = p.int("page_index") ?: 0,
                        scrollOffset = (p.dbl("scroll_offset") ?: 0.0).toFloat(),
                        zoomScale = (p.dbl("zoom_scale") ?: 1.0).toFloat(),
                        updatedAt = p.instant("updated_at"),
                    ))
                }
            }
        }
    }

    private suspend fun loadLinks(collectionId: String): List<String> =
        idbGetString("links", collectionId)
            ?.let { runCatching { idbJson.decodeFromString(linksSerializer, it) }.getOrNull() }
            ?: emptyList()

    private suspend fun saveLinks(collectionId: String, bookIds: List<String>) {
        idbPut("links", collectionId, idbJson.encodeToString(linksSerializer, bookIds)).await()
        idbChanges("links").tryEmit(Unit)
    }

    private fun bookDomain(p: JsonObject) = Book(
        id = p.str("id") ?: error("book payload missing id"),
        title = p.str("title") ?: "Untitled",
        author = p.str("author"),
        description = p.str("description"),
        // The web files store is keyed by content hash; a synced file_path is
        // a device-local path that means nothing here.
        fileId = p.str("file_hash") ?: p.str("file_path") ?: "",
        coverId = null,
        totalPages = p.int("total_pages"),
        readingStatus = runCatching { ReadingStatus.valueOf(p.str("reading_status") ?: "UNREAD") }.getOrDefault(ReadingStatus.UNREAD),
        createdAt = p.instant("created_at"),
        updatedAt = p.instant("updated_at"),
    )

    private fun noteDomain(p: JsonObject) = Note(
        id = p.str("id") ?: error("note payload missing id"),
        bookId = p.str("book_id") ?: error("note payload missing book_id"),
        pageIndex = p.int("page_index"),
        content = p.str("content") ?: "",
        revision = p.long("revision") ?: 0L,
        createdAt = p.instant("created_at"),
        updatedAt = p.instant("updated_at"),
    )

    private fun annotationDomain(p: JsonObject) = Annotation(
        id = p.str("id") ?: error("annotation payload missing id"),
        bookId = p.str("book_id") ?: error("annotation payload missing book_id"),
        pageIndex = p.int("page_index") ?: 0,
        type = runCatching { AnnotationType.valueOf(p.str("type") ?: "HIGHLIGHT") }.getOrDefault(AnnotationType.HIGHLIGHT),
        selectedText = p.str("selected_text"),
        color = p.str("color") ?: "YELLOW",
        note = p.str("note"),
        bounds = (p["bounds"] as? JsonArray)?.mapNotNull { rect ->
            val parts = (rect as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.doubleOrNull } ?: return@mapNotNull null
            if (parts.size == 4) PageRect(parts[0].toFloat(), parts[1].toFloat(), parts[2].toFloat(), parts[3].toFloat()) else null
        } ?: emptyList(),
        createdAt = p.instant("created_at"),
        updatedAt = p.instant("updated_at"),
    )

    private fun bookmarkDomain(p: JsonObject) = Bookmark(
        id = p.str("id") ?: error("bookmark payload missing id"),
        bookId = p.str("book_id") ?: error("bookmark payload missing book_id"),
        pageIndex = p.int("page_index") ?: 0,
        label = p.str("label"),
        createdAt = p.instant("created_at"),
    )

    private fun collectionDomain(p: JsonObject) = Collection(
        id = p.str("id") ?: error("collection payload missing id"),
        name = p.str("name") ?: "Collection",
        createdAt = p.instant("created_at"),
        updatedAt = p.instant("updated_at"),
    )

    private fun JsonObject.str(key: String): String? = (this[key] as? JsonPrimitive)?.contentOrNull
    private fun JsonObject.int(key: String): Int? = (this[key] as? JsonPrimitive)?.intOrNull
    private fun JsonObject.long(key: String): Long? = (this[key] as? JsonPrimitive)?.longOrNull
    private fun JsonObject.dbl(key: String): Double? = (this[key] as? JsonPrimitive)?.doubleOrNull

    private fun JsonObject.instant(key: String): Instant =
        str(key)?.let { runCatching { Instant.parse(it) }.getOrNull() } ?: Clock.System.now()
}
