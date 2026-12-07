package com.pagewise.data

import com.pagewise.database.BookEntity
import com.pagewise.database.PagewiseDatabase
import com.pagewise.sync.PostSyncTask
import com.pagewise.sync.auth.AuthApi
import com.pagewise.sync.storage.Sha256
import com.pagewise.sync.storage.StorageApi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** Platform access to the on-device book file library. */
interface PlatformBookFiles {
    /** Absolute path of the book's local file, or null when it is not on this device. */
    fun localPath(book: BookEntity): String?
    suspend fun read(path: String): ByteArray?
    /** Persists bytes for a book missing locally; returns the new local path. */
    suspend fun writeForBook(book: BookEntity, bytes: ByteArray): String?
}

/**
 * Storage reconciliation (PW-035 cross-device part), run after the launch
 * sync on desktop/Android. Uploads local files the server is missing and
 * downloads server files this device is missing. Uploads and downloads are
 * upserts/reads keyed by book id, so an interrupted pass safely resumes on
 * the next launch. Local file-path updates go straight to the DAO: they are
 * device-local state and must never enter the outbox.
 */
class StorageReconciler(
    private val db: PagewiseDatabase,
    private val storage: StorageApi,
    private val auth: AuthApi,
    private val files: PlatformBookFiles,
    private val scope: CoroutineScope,
) : PostSyncTask {

    override fun trigger() {
        scope.launch { runCatching { reconcile() } }
    }

    suspend fun reconcile() {
        val owner = auth.currentSession?.user?.id ?: return
        val remote = storage.listPaths(owner)?.toSet() ?: return
        for (book in db.bookDao().getAll()) {
            val objectName = "${book.id}.pdf"
            val local = files.localPath(book)
            if (local != null && objectName !in remote) {
                val bytes = files.read(local) ?: continue
                runCatching { storage.upload(owner, book.id, bytes, book.fileHash ?: Sha256.hex(bytes)) }
            } else if (local == null && objectName in remote) {
                val bytes = runCatching { storage.download("$owner/$objectName") }.getOrNull() ?: continue
                val expected = book.fileHash
                if (expected != null && !Sha256.hex(bytes).equals(expected, ignoreCase = true)) continue
                files.writeForBook(book, bytes)?.let { path -> db.bookDao().updateFilePath(book.id, path) }
            }
        }
    }
}
