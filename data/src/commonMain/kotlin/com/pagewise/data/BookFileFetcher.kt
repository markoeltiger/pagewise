package com.pagewise.data

import com.pagewise.database.PagewiseDatabase
import com.pagewise.sync.auth.AuthApi
import com.pagewise.sync.storage.StorageApi

/**
 * Gets a book's bytes onto this device (PW-058).
 *
 * A book's record syncs within seconds of another device adding it, but the PDF
 * itself is a separate storage download that lands a moment later. Without this,
 * the reader opened the file during that gap and reported the book as missing,
 * which is both wrong and alarming. The reader asks here first and shows a
 * downloading state instead.
 *
 * Built from lambdas so the same logic serves the Room platforms (local file
 * path on the book row) and web (IndexedDB keyed by content hash), and so it can
 * be tested without a database or a network.
 */
class BookFileFetcher(
    private val localPath: suspend (bookId: String) -> String?,
    private val fetchBytes: suspend (bookId: String) -> ByteArray?,
    private val save: suspend (bookId: String, bytes: ByteArray) -> String?,
) {
    /** True when this device already holds the book's file. */
    suspend fun isLocal(bookId: String): Boolean =
        runCatching { localPath(bookId) != null }.getOrDefault(false)

    /**
     * Downloads the file when it is not here yet. Returns true when the file is
     * on this device afterwards. Never throws: the caller shows a retryable
     * failure rather than an exception.
     */
    suspend fun ensureLocal(bookId: String): Boolean {
        if (isLocal(bookId)) return true
        val bytes = runCatching { fetchBytes(bookId) }.getOrNull() ?: return false
        if (bytes.isEmpty()) return false
        val path = runCatching { save(bookId, bytes) }.getOrNull() ?: return false
        return path.isNotBlank()
    }
}

/**
 * Room-backed fetcher for Android and desktop: the local path lives on the book
 * row, and a download writes the file then records its path (device-local state,
 * never through the outbox).
 */
fun roomBookFileFetcher(
    db: PagewiseDatabase,
    storage: StorageApi,
    auth: AuthApi,
    files: PlatformBookFiles,
): BookFileFetcher = BookFileFetcher(
    localPath = { bookId -> db.bookDao().getById(bookId)?.let { files.localPath(it) } },
    fetchBytes = { bookId ->
        auth.currentSession?.user?.id?.let { owner ->
            runCatching { storage.download(storage.pathFor(owner, bookId)) }.getOrNull()
        }
    },
    save = { bookId, bytes ->
        db.bookDao().getById(bookId)?.let { book ->
            files.writeForBook(book, bytes)?.also { path -> db.bookDao().updateFilePath(bookId, path) }
        }
    },
)
