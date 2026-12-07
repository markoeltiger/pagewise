package com.pagewise.sync.auth

import kotlinx.serialization.json.Json

@JsFun("(key) => window.localStorage.getItem(key)")
private external fun lsGet(key: String): String?

@JsFun("(key, value) => window.localStorage.setItem(key, value)")
private external fun lsSet(key: String, value: String)

@JsFun("(key) => window.localStorage.removeItem(key)")
private external fun lsRemove(key: String)

/** localStorage-backed session persistence so web sign-in survives reloads (PW-033). */
class LocalStorageSessionStorage(private val key: String = "pagewise-session") : SessionStorage {
    private val json = Json { ignoreUnknownKeys = true }

    override suspend fun load(): AuthSession? =
        runCatching { lsGet(key) }.getOrNull()
            ?.let { runCatching { json.decodeFromString(AuthSession.serializer(), it) }.getOrNull() }

    override suspend fun save(session: AuthSession?) {
        if (session == null) {
            runCatching { lsRemove(key) }
        } else {
            runCatching { lsSet(key, json.encodeToString(AuthSession.serializer(), session)) }
        }
    }
}
