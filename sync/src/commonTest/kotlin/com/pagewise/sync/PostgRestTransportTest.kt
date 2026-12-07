package com.pagewise.sync

import com.pagewise.sync.auth.SupabaseConfig
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.http.ContentType
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class PostgRestTransportTest {

    private val config = SupabaseConfig("https://test.supabase.co", "sb_publishable_test")

    private fun transport(
        status: HttpStatusCode = HttpStatusCode.Created,
        body: String = "[]",
        onRequest: (io.ktor.client.request.HttpRequestData) -> Unit = {},
    ): PostgRestTransport {
        val engine = MockEngine { request ->
            onRequest(request)
            respond(body, status, headersOf("Content-Type", ContentType.Application.Json.toString()))
        }
        val client = HttpClient(engine) {
            install(ContentNegotiation) { json(Json { ignoreUnknownKeys = true }) }
        }
        return PostgRestTransport(config, { "token-1" }, client)
    }

    private fun upsertOp() = SyncOperation(
        operationId = "op-1", entityType = "note", entityId = "n1",
        kind = SyncOperation.Kind.UPSERT,
        payloadJson = """{"id":"n1","book_id":"b1","content":"hi","revision":1}""",
        revision = 1, createdAt = kotlinx.datetime.Instant.fromEpochSeconds(1),
    )

    @Test
    fun upsertPostsToTableWithMergeDuplicates() = runTest {
        var path = ""
        var prefer = ""
        var auth = ""
        val t = transport(onRequest = { req ->
            path = req.url.encodedPath
            prefer = req.headers["Prefer"] ?: ""
            auth = req.headers["Authorization"] ?: ""
        })
        val outcome = t.upload(upsertOp())
        assertIs<UploadOutcome.Acked>(outcome)
        assertEquals("/rest/v1/notes", path)
        assertTrue(prefer.contains("merge-duplicates"))
        assertEquals("Bearer token-1", auth)
    }

    @Test
    fun tombstoneDeleteSetsDeletedAt() = runTest {
        var sentBody = ""
        var method: HttpMethod? = null
        var query = ""
        val t = transport(onRequest = { req ->
            sentBody = (req.body as io.ktor.http.content.TextContent).text
            method = req.method
            query = req.url.encodedQuery
        })
        val outcome = t.upload(upsertOp().copy(kind = SyncOperation.Kind.DELETE))
        assertIs<UploadOutcome.Acked>(outcome)
        assertEquals(HttpMethod.Patch, method)
        assertTrue(sentBody.contains("\"deleted_at\""))
        assertTrue(query.contains("id=eq.n1"))
    }

    @Test
    fun realDeleteForBookmarkIssuesHttpDelete() = runTest {
        var method: HttpMethod? = null
        var query = ""
        val t = transport(onRequest = { req ->
            method = req.method
            query = req.url.encodedQuery
        })
        val op = upsertOp().copy(
            entityType = "bookmark", kind = SyncOperation.Kind.DELETE,
            payloadJson = """{"id":"bm1"}""",
        )
        val outcome = t.upload(op)
        assertIs<UploadOutcome.Acked>(outcome)
        assertEquals(HttpMethod.Delete, method)
        assertTrue(query.contains("id=eq.bm1"))
    }

    @Test
    fun serverErrorIsTransient() = runTest {
        val outcome = transport(status = HttpStatusCode.InternalServerError).upload(upsertOp())
        assertIs<UploadOutcome.Transient>(outcome)
    }

    @Test
    fun clientErrorIsRejected() = runTest {
        val outcome = transport(status = HttpStatusCode.BadRequest, body = "{}").upload(upsertOp())
        assertIs<UploadOutcome.Rejected>(outcome)
    }

    @Test
    fun downloadAppliesCursorAndMapsRows() = runTest {
        var query = ""
        val rows = """[
          {"id":"a1","book_id":"b1","page_index":1,"type":"HIGHLIGHT","color":"y",
           "updated_at":"2026-12-07T09:00:00+00:00","deleted_at":null},
          {"id":"a2","book_id":"b1","page_index":2,"type":"HIGHLIGHT","color":"y",
           "updated_at":"2026-12-07T09:05:00+00:00","deleted_at":"2026-12-07T09:05:00+00:00"}
        ]"""
        val t = transport(body = rows, onRequest = { query = it.url.encodedQuery })
        val changes = t.downloadChanges("annotation", "2026-12-07T08:00:00+00:00", "token-1")
        assertTrue(query.contains("updated_at=gt.2026-12-07"))
        assertEquals(2, changes.size)
        assertEquals("a1", changes[0].entityId)
        assertEquals(false, changes[0].deleted)
        assertEquals(true, changes[1].deleted)
        assertEquals("2026-12-07T09:05:00+00:00", changes[1].updatedAt)
    }

    @Test
    fun collectionBookDownloadUsesCreatedAtAndCompositeId() = runTest {
        var query = ""
        val rows = """[{"collection_id":"c1","book_id":"b1","created_at":"2026-12-07T09:00:00+00:00"}]"""
        val t = transport(body = rows, onRequest = { query = it.url.encodedQuery })
        val changes = t.downloadChanges("collection_book", null, "token-1")
        assertTrue(query.contains("order=created_at.asc"))
        assertEquals("c1:b1", changes[0].entityId)
    }
}
