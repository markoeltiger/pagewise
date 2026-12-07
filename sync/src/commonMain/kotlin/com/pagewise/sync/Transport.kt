package com.pagewise.sync

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

/** A remote change pulled from the server (PW-037). */
@Serializable
data class RemoteChange(
    val entityType: String,
    val entityId: String,
    val payload: JsonObject,
    val deleted: Boolean,
    val updatedAt: String, // server timestamp; becomes the sync cursor
)

sealed interface UploadOutcome {
    /** Server acknowledged; remove from the outbox. */
    data object Acked : UploadOutcome

    /** Permanent rejection (4xx): do not retry automatically. */
    data class Rejected(val reason: String) : UploadOutcome

    /** Transient failure (network, 5xx): retry with backoff. */
    data class Transient(val reason: String) : UploadOutcome
}

/** Server-side of the sync protocol (TDD section 10). */
interface SyncTransport {
    suspend fun upload(operation: SyncOperation): UploadOutcome
    /** All changes to [entityType] strictly after [cursor] (null = from the beginning), ascending. */
    suspend fun downloadChanges(entityType: String, cursor: String?, accessToken: String): List<RemoteChange>
}

/** Tables a client may sync, keyed by outbox entityType (TDD section 9). */
object SyncTables {
    private val tables = mapOf(
        "book" to "books",
        "collection" to "collections",
        "collection_book" to "collection_books",
        "reading_progress" to "reading_progress",
        "annotation" to "annotations",
        "note" to "notes",
        "bookmark" to "bookmarks",
    )

    fun tableFor(entityType: String): String? = tables[entityType]
    val entityTypes: Set<String> get() = tables.keys

    /**
     * Cursor column per entity: tables without updated_at (collection_books,
     * bookmarks) are append-only and cursor on created_at.
     */
    fun cursorColumnFor(entityType: String): String = when (entityType) {
        "collection_book", "bookmark" -> "created_at"
        else -> "updated_at"
    }

    /** Tables with a deleted_at tombstone column; others use real DELETEs. */
    fun hasTombstones(entityType: String): Boolean = when (entityType) {
        "collection_book", "bookmark" -> false
        else -> true
    }

    /** PostgREST on_conflict target when the natural key is not the PK. */
    fun onConflictFor(entityType: String): String? = when (entityType) {
        "reading_progress" -> "book_id,device_id"
        "collection_book" -> "collection_id,book_id"
        else -> null
    }

    /** Entities whose rows carry owner_id (collection_books inherits via its parents). */
    fun hasOwnerColumn(entityType: String): Boolean = entityType != "collection_book"
}
