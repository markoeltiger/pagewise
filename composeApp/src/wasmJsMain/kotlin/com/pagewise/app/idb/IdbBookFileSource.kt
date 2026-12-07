package com.pagewise.app.idb

import com.pagewise.sync.BookFileSource
import kotlin.js.JsAny
import kotlin.js.Promise
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi
import kotlinx.coroutines.await

// JS: resolves with the stored PDF bytes as a base64 string, or null (pagewise-idb.js).
private external fun pagewiseFileBase64(hash: String): Promise<JsAny?>

/** Reads web book files from the IndexedDB "files" store (keyed by SHA-256). */
@OptIn(ExperimentalEncodingApi::class)
class IdbBookFileSource : BookFileSource {
    override suspend fun bytesFor(fileId: String): ByteArray? {
        val b64 = (pagewiseFileBase64(fileId).await() as? kotlin.js.JsString)?.toString()
            ?: return null
        return runCatching { Base64.decode(b64) }.getOrNull()
    }
}
