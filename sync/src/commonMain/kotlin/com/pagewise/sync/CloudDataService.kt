package com.pagewise.sync

import com.pagewise.sync.auth.SupabaseConfig
import com.pagewise.sync.storage.StorageApi
import io.ktor.client.HttpClient
import io.ktor.client.request.delete
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.isSuccess

sealed interface CloudDeleteResult {
    data class Done(val files: Int) : CloudDeleteResult
    data class Failed(val reason: String) : CloudDeleteResult
}

/**
 * Removes all of the signed-in user's synced data from the server (PW-042):
 * every table row they own (RLS restricts each request to their rows) and
 * every file in their storage folder. Local data on this device is untouched.
 * Retention is documented in docs/DATA-DELETION.md.
 */
class CloudDataService(
    private val config: SupabaseConfig,
    private val accessToken: suspend () -> String,
    private val storage: StorageApi,
    private val client: HttpClient = HttpClient(),
) {
    suspend fun deleteAll(ownerId: String): CloudDeleteResult {
        // Children first; collection_books also cascade from collections.
        val tables = listOf("annotations", "notes", "bookmarks", "reading_progress", "collections", "books")
        for (t in tables) {
            val response = try {
                client.delete("${config.url}/rest/v1/$t") {
                    header("apikey", config.publishableKey)
                    header(HttpHeaders.Authorization, "Bearer ${accessToken()}")
                    parameter("owner_id", "eq.$ownerId")
                }
            } catch (t2: Throwable) {
                return CloudDeleteResult.Failed("network: ${t2.message}")
            }
            if (!response.status.isSuccess()) {
                return CloudDeleteResult.Failed("$t: HTTP ${response.status.value} ${response.bodyAsText().take(120)}")
            }
        }
        val paths = storage.listPaths(ownerId) ?: return CloudDeleteResult.Failed("could not list files")
        var removed = 0
        for (name in paths) {
            if (storage.delete("$ownerId/$name")) removed++
            else return CloudDeleteResult.Failed("could not delete file $name")
        }
        return CloudDeleteResult.Done(removed)
    }
}
