package com.pagewise.app.idb

import com.pagewise.sync.BookFileSource
import kotlin.js.JsAny
import kotlin.js.Promise
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi
import kotlinx.coroutines.await

// JS: resolves with the stored PDF bytes as a base64 string, or null (pagewise-idb.js).
private external fun pagewiseFileBase64(hash: String): Promise<JsAny?>

// JS: stores base64 PDF bytes under the key (pagewise-idb.js).
private external fun pagewiseFilePutBase64(key: String, b64: String): Promise<JsAny?>

/** Reads web book files from the IndexedDB "files" store (keyed by SHA-256). */
@OptIn(ExperimentalEncodingApi::class)
class IdbBookFileSource : BookFileSource {
    override suspend fun bytesFor(fileId: String): ByteArray? {
        val b64 = (pagewiseFileBase64(fileId).await() as? kotlin.js.JsString)?.toString()
            ?: return null
        return runCatching { Base64.decode(b64) }.getOrNull()
    }
}

/** Writes book file bytes into the IndexedDB "files" store. */
@OptIn(ExperimentalEncodingApi::class)
suspend fun idbStoreFile(key: String, bytes: ByteArray) {
    pagewiseFilePutBase64(key, Base64.encode(bytes)).await()
}
