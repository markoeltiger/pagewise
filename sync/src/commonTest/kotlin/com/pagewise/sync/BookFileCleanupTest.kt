package com.pagewise.sync

import com.pagewise.sync.auth.SupabaseConfig
import com.pagewise.sync.storage.StorageApi
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** PW-042: a deleted book must take its cloud file with it. */
class BookFileCleanupTest {
    private val config = SupabaseConfig(url = "https://example.test", publishableKey = "pk-test")

    private fun cleanup(owner: String?, calls: MutableList<String>): BookFileCleanup {
        val engine = MockEngine { request ->
            calls += "${request.method.value} ${request.url.encodedPath}"
            respond("", HttpStatusCode.OK)
        }
        val http = HttpClient(engine)
        return BookFileCleanup(
            storage = StorageApi(config, accessToken = { "token" }, client = http),
            ownerId = { owner },
        )
    }

    @Test
    fun aBookTombstoneDeletesTheStoredFile() = runTest {
        val calls = mutableListOf<String>()
        cleanup(owner = "user-1", calls = calls).afterTombstone("book", "book-9")

        assertEquals(listOf("DELETE /storage/v1/object/books/user-1/book-9.pdf"), calls)
    }

    @Test
    fun otherEntityTypesLeaveFilesAlone() = runTest {
        val calls = mutableListOf<String>()
        val cleanup = cleanup(owner = "user-1", calls = calls)
        cleanup.afterTombstone("note", "note-1")
        cleanup.afterTombstone("annotation", "hl-1")
        cleanup.afterTombstone("collection", "c-1")

        assertTrue(calls.isEmpty(), calls.toString())
    }

    @Test
    fun noSignedInOwnerMeansNoRequest() = runTest {
        val calls = mutableListOf<String>()
        cleanup(owner = null, calls = calls).afterTombstone("book", "book-9")

        assertTrue(calls.isEmpty(), calls.toString())
    }
}
