package com.pagewise.sync.storage

import com.pagewise.sync.auth.SupabaseConfig
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class Sha256Test {
    @Test
    fun knownVectors() {
        assertEquals(
            "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855",
            Sha256.hex(ByteArray(0)),
        )
        assertEquals(
            "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
            Sha256.hex("abc".encodeToByteArray()),
        )
        assertEquals(
            "248d6a61d20638b8e5c026930c3e6039a33ce45964ff2167f6ecedd419db06c1",
            Sha256.hex("abcdbcdecdefdefgefghfghighijhijkijkljklmklmnlmnomnopnopq".encodeToByteArray()),
        )
    }

    @Test
    fun longInputSpansMultipleBlocks() {
        val a = "a".repeat(1_000_000).encodeToByteArray()
        assertEquals(
            "cdc76e5c9914fb9281a1c7e284d73e67f1809a48a497200e046d39ccc7112cd0",
            Sha256.hex(a),
        )
    }
}

class StorageApiTest {
    private val config = SupabaseConfig("https://test.supabase.co", "sb_publishable_test")
    private val pdf = "%PDF-1.4 fake".encodeToByteArray()
    private val hash = Sha256.hex(pdf)

    private fun api(
        status: HttpStatusCode = HttpStatusCode.OK,
        body: String = "{}",
        onRequest: (String, String?) -> Unit = { _, _ -> },
    ): StorageApi {
        val engine = MockEngine { request ->
            onRequest(request.url.encodedPath, request.headers["x-upsert"])
            respond(body, status)
        }
        return StorageApi(config, { "token-1" }, HttpClient(engine))
    }

    @Test
    fun uploadsToOwnerFolderWithUpsert() = runTest {
        var path = ""
        var upsert: String? = null
        val result = api(onRequest = { p, u -> path = p; upsert = u })
            .upload("user-1", "book-9", pdf, hash)
        val stored = assertIs<UploadResult.Stored>(result)
        assertEquals("user-1/book-9.pdf", stored.path)
        assertEquals("/storage/v1/object/books/user-1/book-9.pdf", path)
        assertEquals("true", upsert)
    }

    @Test
    fun hashMismatchBlocksUpload() = runTest {
        var called = false
        val result = api(onRequest = { _, _ -> called = true })
            .upload("user-1", "book-9", pdf, "0".repeat(64))
        assertIs<UploadResult.HashMismatch>(result)
        assertTrue(!called)
    }

    @Test
    fun serverErrorIsTransientAndRetryable() = runTest {
        val result = api(status = HttpStatusCode.InternalServerError).upload("user-1", "book-9", pdf, hash)
        assertIs<UploadResult.Transient>(result)
    }
}
