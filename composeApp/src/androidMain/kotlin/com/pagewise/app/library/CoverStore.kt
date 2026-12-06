package com.pagewise.app.library

import com.pagewise.app.di.AndroidContextHolder
import java.io.File

actual object CoverStore {
    private val dir by lazy {
        File(AndroidContextHolder.context.filesDir, "covers").apply { mkdirs() }
    }
    actual fun load(bookId: String): ByteArray? =
        File(dir, "$bookId.png").takeIf { it.isFile }?.readBytes()
    actual fun save(bookId: String, png: ByteArray) {
        File(dir, "$bookId.png").writeBytes(png)
    }
}
