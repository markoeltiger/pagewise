package com.pagewise.app.library

actual object CoverStore {
    actual fun load(bookId: String): ByteArray? = null
    actual fun save(bookId: String, png: ByteArray) {}
}
