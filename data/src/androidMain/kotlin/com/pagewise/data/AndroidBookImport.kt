package com.pagewise.data

import android.content.Context
import android.net.Uri
import com.pagewise.core.model.Book
import com.pagewise.core.repository.BookImportInput
import com.pagewise.core.repository.BookRepository
import java.io.File
import java.security.MessageDigest

/** Android PDF import (PW-014): copies the picked document into app storage. */
class AndroidBookImport(private val context: Context, private val books: BookRepository) {

    data class Result(val book: Book, val duplicate: Boolean)

    suspend fun import(uriString: String, title: String? = null, author: String? = null): Result {
        val uri = Uri.parse(uriString)
        val dir = File(context.filesDir, "books").apply { mkdirs() }
        val digest = MessageDigest.getInstance("SHA-256")
        val tmp = File(dir, "import.tmp")
        context.contentResolver.openInputStream(uri)?.use { input ->
            tmp.outputStream().buffered().use { out ->
                val buf = ByteArray(1 shl 20)
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    digest.update(buf, 0, n)
                    out.write(buf, 0, n)
                }
            }
        } ?: error("Cannot open $uriString")
        val hash = digest.digest().joinToString("") { "%02x".format(it) }
        val dest = File(dir, "$hash.pdf")
        val duplicate = dest.isFile
        if (duplicate) tmp.delete() else tmp.renameTo(dest)
        val displayName = title ?: uri.lastPathSegment?.substringAfterLast('/') ?: "Imported PDF"
        val book = books.importBook(
            BookImportInput(title = displayName, author = author, description = null,
                fileId = dest.absolutePath, fileHash = hash)
        )
        return Result(book, duplicate)
    }
}
