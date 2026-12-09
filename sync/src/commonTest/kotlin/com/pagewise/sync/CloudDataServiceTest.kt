package com.pagewise.sync

import com.pagewise.sync.auth.SupabaseConfig
import com.pagewise.sync.storage.StorageApi
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * PW-042 / PW-049: deleting the user's cloud data is a destructive action, so
 * the requests it makes are pinned down here instead of being trusted by
 * reading the code.
 */
class CloudDataServiceTest {
    private val config = SupabaseConfig(url = "https://example.test", publishableKey = "pk-test")
    private val owner = "user-1"

    private class Recorder {
        val calls = mutableListOf<String>()
    }

    private fun client(recorder: Recorder, failTable: String? = null, failList: Boolean = false): HttpClient {
        val engine = MockEngine { request ->
            val path = request.url.encodedPath
            val query = request.url.parameters.entries()
                .joinToString("&") { "${it.key}=${it.value.first()}" }
            recorder.calls += "${request.method.value} $path" + if (query.isEmpty()) "" else "?$query"
            when {
                path.endsWith("/storage/v1/object/list/books") ->
                    if (failList) respond("", HttpStatusCode.InternalServerError)
                    else respond(
                        """[{"name":"a.pdf"},{"name":"b.pdf"}]""",
                        HttpStatusCode.OK,
                        headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
                    )
                path.contains("/storage/v1/object/books/") -> respond("", HttpStatusCode.OK)
                failTable != null && path.endsWith("/rest/v1/$failTable") ->
                    respond("""{"message":"boom"}""", HttpStatusCode.InternalServerError)
                path.contains("/rest/v1/") -> respond("", HttpStatusCode.NoContent)
                else -> respond("", HttpStatusCode.OK)
            }
        }
        return HttpClient(engine) {
            install(ContentNegotiation) { json(Json { ignoreUnknownKeys = true }) }
        }
    }

    private fun service(recorder: Recorder, failTable: String? = null, failList: Boolean = false): CloudDataService {
        val http = client(recorder, failTable, failList)
        return CloudDataService(
            config = config,
            accessToken = { "token" },
            storage = StorageApi(config, accessToken = { "token" }, client = http),
            client = http,
        )
    }

    @Test
    fun deletesEveryTableThenEveryFile() = runTest {
        val recorder = Recorder()
        val result = service(recorder).deleteAll(owner)

        assertEquals(CloudDeleteResult.Done(files = 2), result)
        val tableDeletes = recorder.calls.filter { it.contains("/rest/v1/") }
        assertEquals(
            listOf("annotations", "notes", "bookmarks", "reading_progress", "collections", "books"),
            tableDeletes.map { it.substringAfter("/rest/v1/").substringBefore("?") },
        )
        // RLS does the scoping on the server, but the request must still name the
        // owner it intends to delete, so a wrong filter would be visible here.
        assertTrue(tableDeletes.all { it.endsWith("owner_id=eq.$owner") }, tableDeletes.toString())
        assertEquals(1, recorder.calls.count { it.contains("/storage/v1/object/list/books") })
        val fileDeletes = recorder.calls.filter { it.startsWith("DELETE") && it.contains("/storage/v1/object/books/") }
        assertEquals(listOf("$owner/a.pdf", "$owner/b.pdf"), fileDeletes.map { it.substringAfterLast("/books/") })
    }

    @Test
    fun aFailedTableStopsBeforeTouchingFiles() = runTest {
        val recorder = Recorder()
        val result = service(recorder, failTable = "books").deleteAll(owner)

        assertTrue(result is CloudDeleteResult.Failed, "expected a failure, got $result")
        assertTrue((result as CloudDeleteResult.Failed).reason.startsWith("books: HTTP 500"), result.reason)
        assertTrue(recorder.calls.none { it.contains("/storage/v1/object/") }, recorder.calls.toString())
    }

    @Test
    fun anUnlistableFolderIsAFailureNotASilentSuccess() = runTest {
        val recorder = Recorder()
        val result = service(recorder, failList = true).deleteAll(owner)

        assertEquals(CloudDeleteResult.Failed("could not list files"), result)
        assertTrue(recorder.calls.none { it.startsWith("DELETE") && it.contains("/storage/") })
    }
}
