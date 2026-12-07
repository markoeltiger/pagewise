package com.pagewise.data

import android.content.Context
import com.pagewise.database.BookEntity
import java.io.File

/** Android book-file library under the app-private books directory. */
class AndroidBookFiles(context: Context) : PlatformBookFiles {
    private val libraryDir = File(context.filesDir, "books").apply { mkdirs() }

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
