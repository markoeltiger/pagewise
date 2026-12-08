package com.pagewise.sync

import com.pagewise.sync.auth.SupabaseConfig
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.patch
import io.ktor.client.request.parameter
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import io.ktor.serialization.kotlinx.json.json
import kotlin.time.Clock
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive

/**
 * PostgREST transport against the Supabase project (PW-036 upload,
 * PW-037 download). Upserts are idempotent by primary key; DELETE
 * operations are written as tombstones (deleted_at) per TDD section 9.
 */
class PostgRestTransport(
    private val config: SupabaseConfig,
    private val accessToken: suspend () -> String,
    client: HttpClient? = null,
    private val now: () -> kotlinx.datetime.Instant = { Clock.System.now() },
    private val ownerId: suspend () -> String? = { null },
    /** Runs after a soft delete is acknowledged, e.g. to remove the book's cloud file (PW-042). */
    private val afterTombstone: suspend (entityType: String, id: String) -> Unit = { _, _ -> },
) : SyncTransport {
    private val json = Json { ignoreUnknownKeys = true }
    private val client = client ?: HttpClient {
        install(ContentNegotiation) { json(this@PostgRestTransport.json) }
    }
    private val ownsClient = client == null

    private fun restUrl(table: String) = "${config.url}/rest/v1/$table"

    override suspend fun upload(operation: SyncOperation): UploadOutcome {
        val table = SyncTables.tableFor(operation.entityType)
            ?: return UploadOutcome.Rejected("unknown entity type: ${operation.entityType}")
        val payload = runCatching { json.parseToJsonElement(operation.payloadJson) as JsonObject }
            .getOrElse { return UploadOutcome.Rejected("malformed payload: ${it.message}") }
        // Tables without a deleted_at column (collection_books, bookmarks) get a real DELETE.
        if (operation.kind == SyncOperation.Kind.DELETE && !SyncTables.hasTombstones(operation.entityType)) {
            return deleteRow(table, payload)
        }
        // Tombstones are PATCHes: an upsert of {id, deleted_at} is an INSERT first and
        // fails NOT NULL checks (title, book_id...), so deletes never reached the server (#54).
        if (operation.kind == SyncOperation.Kind.DELETE) return tombstone(table, operation.entityType, payload)
        val body = when (operation.kind) {
            SyncOperation.Kind.UPSERT -> buildJsonObject {
                payload.forEach { (k, v) -> put(k, v) }
                // Server derives nothing from the client except the row itself; the owner
                // comes from the active session so RLS accepts the row (ADR-0003).
                if (SyncTables.hasOwnerColumn(operation.entityType)) {
                    ownerId()?.let { put("owner_id", JsonPrimitive(it)) }
                }
                // A merge-duplicates upsert only writes the columns it sends, so without
                // this the row keeps its old updated_at and other devices' cursors never
                // see the edit (#52). A server trigger (migration 0004) overrides it.
                if (SyncTables.cursorColumnFor(operation.entityType) == "updated_at") {
                    put("updated_at", JsonPrimitive(now().toString()))
                }
            }
            SyncOperation.Kind.DELETE -> buildJsonObject {
                payload["id"]?.let { put("id", it) }
                put("deleted_at", JsonPrimitive(now().toString()))
                // Tombstones must move the cursor too, or deletions never propagate.
                if (SyncTables.cursorColumnFor(operation.entityType) == "updated_at") {
                    put("updated_at", JsonPrimitive(now().toString()))
                }
            }
        }
        val onConflict = SyncTables.onConflictFor(operation.entityType)
        if (body["id"] == null && onConflict == null) return UploadOutcome.Rejected("payload has no id")
        val response = try {
            client.post(restUrl(table)) {
                header("apikey", config.publishableKey)
                header(HttpHeaders.Authorization, "Bearer ${accessToken()}")
                header(HttpHeaders.Prefer, "resolution=merge-duplicates")
                if (onConflict != null) parameter("on_conflict", onConflict)
                contentType(ContentType.Application.Json)
                setBody(body.toString())
            }
        } catch (t: Throwable) {
            return UploadOutcome.Transient("network: ${t.message}")
        }
        return when {
            response.status.isSuccess() -> UploadOutcome.Acked
            response.status.value in 500..599 -> UploadOutcome.Transient("HTTP ${response.status.value}")
            else -> UploadOutcome.Rejected("HTTP ${response.status.value}: ${response.bodyAsText().take(200)}")
        }
    }

    private suspend fun tombstone(table: String, entityType: String, payload: JsonObject): UploadOutcome {
        val id = payload["id"]?.jsonPrimitive?.content ?: return UploadOutcome.Rejected("payload has no id")
        val stamp = now().toString()
        val body = buildJsonObject {
            put("deleted_at", JsonPrimitive(stamp))
            if (SyncTables.cursorColumnFor(entityType) == "updated_at") put("updated_at", JsonPrimitive(stamp))
        }
        val response = try {
            client.patch(restUrl(table)) {
                header("apikey", config.publishableKey)
                header(HttpHeaders.Authorization, "Bearer ${accessToken()}")
                parameter("id", "eq.$id")
                contentType(ContentType.Application.Json)
                setBody(body.toString())
            }
        } catch (t: Throwable) {
            return UploadOutcome.Transient("network: ${t.message}")
        }
        return when {
            response.status.isSuccess() -> {
                runCatching { afterTombstone(entityType, id) } // best effort; reconciliation is the backstop
                UploadOutcome.Acked
            }
            response.status.value in 500..599 -> UploadOutcome.Transient("HTTP ${response.status.value}")
            else -> UploadOutcome.Rejected("HTTP ${response.status.value}: ${response.bodyAsText().take(200)}")
        }
    }

    private suspend fun deleteRow(table: String, payload: JsonObject): UploadOutcome {
        val response = try {
            client.delete(restUrl(table)) {
                header("apikey", config.publishableKey)
                header(HttpHeaders.Authorization, "Bearer ${accessToken()}")
                payload.forEach { (k, v) -> parameter(k, "eq.${v.jsonPrimitive.content}") }
            }
        } catch (t: Throwable) {
            return UploadOutcome.Transient("network: ${t.message}")
        }
        return when {
            response.status.isSuccess() -> UploadOutcome.Acked
            response.status.value in 500..599 -> UploadOutcome.Transient("HTTP ${response.status.value}")
            else -> UploadOutcome.Rejected("HTTP ${response.status.value}: ${response.bodyAsText().take(200)}")
        }
    }

    override suspend fun downloadChanges(
        entityType: String,
        cursor: String?,
        accessToken: String,
    ): List<RemoteChange> {
        val table = SyncTables.tableFor(entityType)
            ?: throw IllegalArgumentException("unknown entity type: $entityType")
        val cursorColumn = SyncTables.cursorColumnFor(entityType)
        val response = client.get(restUrl(table)) {
            header("apikey", config.publishableKey)
            header(HttpHeaders.Authorization, "Bearer $accessToken")
            if (cursor != null) parameter(cursorColumn, "gt.$cursor")
            parameter("order", "$cursorColumn.asc")
        }
        if (!response.status.isSuccess()) {
            throw SyncDownloadException("HTTP ${response.status.value}: ${response.bodyAsText().take(200)}")
        }
        val rows = response.body<List<JsonObject>>()
        return rows.mapNotNull { row ->
            // collection_books has no id column; its identity is the composite key.
            val id = row["id"]?.jsonPrimitive?.content
                ?: row["collection_id"]?.jsonPrimitive?.content?.let { c ->
                    row["book_id"]?.jsonPrimitive?.content?.let { b -> "$c:$b" }
                }
                ?: return@mapNotNull null
            RemoteChange(
                entityType = entityType,
                entityId = id,
                payload = row,
                deleted = row["deleted_at"]?.jsonPrimitive?.contentOrNull != null,
                updatedAt = row[cursorColumn]?.jsonPrimitive?.content ?: "",
            )
        }
    }

    fun close() {
        if (ownsClient) client.close()
    }
}

class SyncDownloadException(message: String) : Exception(message)
