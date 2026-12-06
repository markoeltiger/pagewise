package com.pagewise.app.idb

import kotlin.js.JsAny
import kotlin.js.JsArray
import kotlin.js.JsFun
import kotlin.js.Promise
import kotlin.js.toList
import kotlinx.coroutines.await
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.flow
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json

/**
 * Kotlin/Wasm side of the IndexedDB bridge (PW-013). All IndexedDB logic lives
 * in resources/pagewise-idb.js; these externals exchange only strings (JSON)
 * and promises, which keeps the wasm interop surface small.
 */

@JsFun("(store, key) => window.pagewiseIdb.get(store, key)")
internal external fun idbGet(store: String, key: String): Promise<JsAny?>

@JsFun("(store) => window.pagewiseIdb.getAll(store)")
internal external fun idbGetAllRaw(store: String): Promise<JsAny?>

@JsFun("(store, key, value) => window.pagewiseIdb.put(store, key, value)")
internal external fun idbPut(store: String, key: String, value: String): Promise<JsAny?>

@JsFun("(store, key) => window.pagewiseIdb.del(store, key)")
internal external fun idbDelete(store: String, key: String): Promise<JsAny?>

internal val idbJson = Json { ignoreUnknownKeys = true }

/**
 * One object store holding JSON-serialized entities keyed by [keyOf].
 * [observeAll] re-reads the store after every local write; the web app is
 * single-tab for now, so there is no cross-tab invalidation yet.
 */
class IdbStore<T>(
    private val store: String,
    private val serializer: KSerializer<T>,
    private val keyOf: (T) -> String,
) {
    private val changes = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    suspend fun all(): List<T> {
        val raw = idbGetAllRaw(store).await() as? JsArray<*> ?: return emptyList()
        return raw.toList().mapNotNull { element ->
            runCatching { idbJson.decodeFromString(serializer, element.toString()) }.getOrNull()
        }
    }

    suspend fun get(key: String): T? =
        (idbGet(store, key).await() as? String)
            ?.let { runCatching { idbJson.decodeFromString(serializer, it) }.getOrNull() }

    suspend fun put(value: T) {
        idbPut(store, keyOf(value), idbJson.encodeToString(serializer, value)).await()
        changes.tryEmit(Unit)
    }

    suspend fun remove(key: String) {
        idbDelete(store, key).await()
        changes.tryEmit(Unit)
    }

    fun observeAll(): Flow<List<T>> = flow {
        emit(all())
        changes.collect { emit(all()) }
    }
}
