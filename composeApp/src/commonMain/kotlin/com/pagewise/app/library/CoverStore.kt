package com.pagewise.app.library

/**
 * On-disk cache for rendered cover thumbnails (PW-051). PNG bytes keyed by book id.
 * Web keeps covers in memory only until IndexedDB lands.
 */
expect object CoverStore {
    fun load(bookId: String): ByteArray?
    fun save(bookId: String, png: ByteArray)
}
