package com.pagewise.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.pagewise.core.model.Book
import com.pagewise.core.repository.BookImportInput
import com.pagewise.core.repository.BookRepository
import com.pagewise.sync.BookUploadService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest

/** Android PDF import (PW-014): copies the picked document into app storage. */
class AndroidBookImport(
    private val context: Context,
    private val books: BookRepository,
    private val uploads: BookUploadService? = null,
) {

    data class Result(val book: Book, val duplicate: Boolean)

    suspend fun import(uriString: String, title: String? = null, author: String? = null): Result =
        withContext(Dispatchers.IO) {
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
        val displayName = title ?: queryDisplayName(uri)
            ?: uri.lastPathSegment?.substringAfterLast('/') ?: "Imported PDF"
        val book = books.importBook(
            BookImportInput(title = displayName, author = author, description = null,
                fileId = dest.absolutePath, fileHash = hash)
        )
        uploads?.schedule(book.id, book.fileId, hash)
        Result(book, duplicate)
    }

    /** The document provider's display name (usually the original filename) for a content:// URI. */
    private fun queryDisplayName(uri: Uri): String? = runCatching {
        context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (index >= 0 && cursor.moveToFirst()) cursor.getString(index) else null
        }
    }.getOrNull()?.removeSuffix(".pdf")
}
