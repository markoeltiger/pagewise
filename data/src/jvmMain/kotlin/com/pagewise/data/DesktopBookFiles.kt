package com.pagewise.data

import com.pagewise.database.BookEntity
import java.io.File

/** Desktop book-file library under ~/.pagewise/books. */
class DesktopBookFiles : PlatformBookFiles {
    private val libraryDir = File(System.getProperty("user.home"), ".pagewise/books").apply { mkdirs() }

    override fun localPath(book: BookEntity): String? =
        book.filePath.takeIf { it.isNotBlank() && File(it).isFile }

    override suspend fun read(path: String): ByteArray? =
        runCatching { File(path).readBytes() }.getOrNull()

    override suspend fun writeForBook(book: BookEntity, bytes: ByteArray): String? {
        val name = (book.fileHash ?: book.id) + ".pdf"
        return runCatching {
            val dest = File(libraryDir, name)
            if (!dest.isFile) dest.writeBytes(bytes)
            dest.absolutePath
        }.getOrNull()
    }
}
