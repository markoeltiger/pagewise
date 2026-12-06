package com.pagewise.app.library

import java.io.File

actual object CoverStore {
    private val dir = File(System.getProperty("user.home"), ".pagewise/covers").apply { mkdirs() }
    actual fun load(bookId: String): ByteArray? =
        File(dir, "$bookId.png").takeIf { it.isFile }?.readBytes()
    actual fun save(bookId: String, png: ByteArray) {
        File(dir, "$bookId.png").writeBytes(png)
    }
}
