package com.pagewise.sync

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
