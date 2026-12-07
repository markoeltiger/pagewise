package com.pagewise.app.idb

import kotlin.js.JsAny
import kotlin.js.JsArray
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

internal external fun idbGet(store: String, key: String): Promise<JsAny?>

internal external fun idbGetAllRaw(store: String): Promise<JsAny?>

internal external fun idbPut(store: String, key: String, value: String): Promise<JsAny?>

internal external fun idbDelete(store: String, key: String): Promise<JsAny?>

internal val idbJson = Json { ignoreUnknownKeys = true }

/**
 * Change signals shared by every IdbStore instance over the same object
 * store, so a write from one component (e.g. the sync change applier)
 * re-emits observers created elsewhere (e.g. repositories).
 */
private val storeFlows = mutableMapOf<String, MutableSharedFlow<Unit>>()

fun idbChanges(store: String): MutableSharedFlow<Unit> =
    storeFlows.getOrPut(store) { MutableSharedFlow(extraBufferCapacity = 64) }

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
    private val changes = idbChanges(store)

    suspend fun all(): List<T> {
        val raw = idbGetAllRaw(store).await() as? JsArray<*> ?: return emptyList()
        return raw.toList().mapNotNull { element ->
            runCatching { idbJson.decodeFromString(serializer, element.toString()) }.getOrNull()
        }
    }

    suspend fun get(key: String): T? =
        (idbGet(store, key).await() as? kotlin.js.JsString)
            ?.toString()?.let { runCatching { idbJson.decodeFromString(serializer, it) }.getOrNull() }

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
