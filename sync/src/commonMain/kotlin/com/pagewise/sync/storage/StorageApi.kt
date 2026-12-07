package com.pagewise.sync.storage

import com.pagewise.sync.auth.SupabaseConfig
import io.ktor.client.HttpClient
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.call.body
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import io.ktor.client.statement.bodyAsBytes
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.json.Json

sealed interface UploadResult {
    /** Stored at [path] in the private books bucket. */
    data class Stored(val path: String, val sha256: String) : UploadResult

    /** The bytes do not match the expected hash; nothing was uploaded. */
    data class HashMismatch(val expected: String, val actual: String) : UploadResult

    /** Transient failure; safe to retry (uploads are upserts). */
    data class Transient(val reason: String) : UploadResult

    data class Rejected(val reason: String) : UploadResult
}

/**
 * Book file storage against Supabase Storage (PW-035). Files live in the
 * private "books" bucket under <owner>/<bookId>.pdf; RLS policies in
 * migration 0002 restrict every object to its owner. Uploads are upserts,
 * so a retry after a dropped connection is safe and cannot duplicate.
 */
class StorageApi(
    private val config: SupabaseConfig,
    private val accessToken: suspend () -> String,
    client: HttpClient? = null,
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val client = client ?: HttpClient {
        install(ContentNegotiation) { json(this@StorageApi.json) }
    }
    private val ownsClient = client == null

    fun pathFor(ownerId: String, bookId: String) = "$ownerId/$bookId.pdf"

    /**
     * Upload a book file. [expectedSha256] validates the bytes before any
     * byte leaves the device (file hash validation, PW-035).
     */
    suspend fun upload(
        ownerId: String,
        bookId: String,
        bytes: ByteArray,
        expectedSha256: String,
    ): UploadResult {
        val actual = Sha256.hex(bytes)
        if (!actual.equals(expectedSha256, ignoreCase = true)) {
            return UploadResult.HashMismatch(expectedSha256, actual)
        }
        val path = pathFor(ownerId, bookId)
        val response = try {
            client.post("${config.url}/storage/v1/object/books/$path") {
                header("apikey", config.publishableKey)
                header(HttpHeaders.Authorization, "Bearer ${accessToken()}")
                header("x-upsert", "true")
                contentType(ContentType.Application.Pdf)
                setBody(bytes)
            }
        } catch (t: Throwable) {
            return UploadResult.Transient("network: ${t.message}")
        }
        return when {
            response.status.isSuccess() -> UploadResult.Stored(path, actual)
            response.status.value in 500..599 -> UploadResult.Transient("HTTP ${response.status.value}")
            else -> UploadResult.Rejected("HTTP ${response.status.value}: ${response.bodyAsText().take(200)}")
        }
    }

    /**
     * Object names under the owner's prefix, or null on a transient failure
     * (the reconciliation pass simply tries again next launch).
     */
    suspend fun listPaths(ownerId: String): List<String>? {
        val response = try {
            client.post("${config.url}/storage/v1/object/list/books") {
                header("apikey", config.publishableKey)
                header(HttpHeaders.Authorization, "Bearer ${accessToken()}")
                contentType(ContentType.Application.Json)
                setBody("""{"prefix": "$ownerId/", "limit": 1000}""")
            }
        } catch (t: Throwable) {
            return null
        }
        if (!response.status.isSuccess()) return null
        return runCatching {
            response.body<List<kotlinx.serialization.json.JsonObject>>()
                .mapNotNull { it["name"]?.jsonPrimitive?.contentOrNull }
        }.getOrNull()
    }

    /** Download a previously stored file; hash is verified by the caller's stored record. */
    suspend fun download(path: String): ByteArray {
        val response = client.get("${config.url}/storage/v1/object/books/$path") {
            header("apikey", config.publishableKey)
            header(HttpHeaders.Authorization, "Bearer ${accessToken()}")
        }
        if (!response.status.isSuccess()) {
            throw StorageException("download failed: HTTP ${response.status.value}")
        }
        return response.bodyAsBytes()
    }

    suspend fun delete(path: String): Boolean {
        val response = client.delete("${config.url}/storage/v1/object/books/$path") {
            header("apikey", config.publishableKey)
            header(HttpHeaders.Authorization, "Bearer ${accessToken()}")
        }
        return response.status.isSuccess()
    }

    fun close() {
        if (ownsClient) client.close()
    }
}

class StorageException(message: String) : Exception(message)
