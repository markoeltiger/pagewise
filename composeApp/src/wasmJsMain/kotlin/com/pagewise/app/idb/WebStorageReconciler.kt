package com.pagewise.app.idb

import com.pagewise.core.model.Book
import com.pagewise.sync.PostSyncTask
import com.pagewise.sync.auth.AuthApi
import com.pagewise.sync.storage.Sha256
import com.pagewise.sync.storage.StorageApi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Web storage reconciliation (PW-035 web part), run after the launch sync.
 * The desktop/Android reconciler is Room-based; this one mirrors it over
 * IndexedDB: uploads local files the server is missing and downloads server
 * files this browser is missing. On web the files store key is the book's
 * fileId, which is the content hash for books imported here and for books
 * synced from other devices (IdbChangeApplier prefers file_hash). A hash-
 * looking key is verified against the downloaded bytes before storing.
 */
class WebStorageReconciler(
    private val storage: StorageApi,
    private val auth: AuthApi,
    private val scope: CoroutineScope,
) : PostSyncTask {

    private val books = IdbStore("books", Book.serializer()) { it.id }
    private val files = IdbBookFileSource()

    override fun trigger() {
        scope.launch { runCatching { reconcile() } }
    }

    suspend fun reconcile() {
        val owner = auth.currentSession?.user?.id ?: return
        val remote = storage.listPaths(owner)?.toSet() ?: return
        for (book in books.all()) {
            val objectName = "${book.id}.pdf"
            val local = files.bytesFor(book.fileId)
            if (local != null && objectName !in remote) {
                runCatching { storage.upload(owner, book.id, local, Sha256.hex(local)) }
            } else if (local == null && objectName in remote) {
                val bytes = runCatching { storage.download("$owner/$objectName") }.getOrNull() ?: continue
                if (book.fileId.length == 64 &&
                    !Sha256.hex(bytes).equals(book.fileId, ignoreCase = true)
                ) continue
                runCatching { idbStoreFile(book.fileId, bytes) }
            }
        }
    }
}
