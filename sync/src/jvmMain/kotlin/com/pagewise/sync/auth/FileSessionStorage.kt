package com.pagewise.sync.auth

import kotlinx.serialization.json.Json
import java.io.File

/** File-backed session persistence so sign-in survives app restarts (PW-033). */
class FileSessionStorage(private val file: File) : SessionStorage {
    private val json = Json { ignoreUnknownKeys = true }

    override suspend fun load(): AuthSession? = synchronized(this) {
        runCatching { json.decodeFromString(AuthSession.serializer(), file.readText()) }.getOrNull()
    }

    override suspend fun save(session: AuthSession?) {
        synchronized(this) {
            if (session == null) {
                file.delete()
            } else {
                file.parentFile?.mkdirs()
                file.writeText(json.encodeToString(AuthSession.serializer(), session))
            }
        }
    }
}
