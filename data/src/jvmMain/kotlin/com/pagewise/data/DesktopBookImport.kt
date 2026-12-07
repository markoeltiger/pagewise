package com.pagewise.data

import com.pagewise.core.model.Book
import com.pagewise.core.repository.BookImportInput
import com.pagewise.core.repository.BookRepository
import com.pagewise.sync.BookUploadService
import java.io.File
import java.security.MessageDigest

/**
 * Desktop PDF import (PW-014): hash for duplicate detection, copy into the app
 * library directory, then persist metadata. Covers and page counts arrive with
 * the PDF engine (PW-018+).
 */
class DesktopBookImport(
    private val books: BookRepository,
    private val uploads: BookUploadService? = null,
) {

    private val libraryDir = File(System.getProperty("user.home"), ".pagewise/books").apply { mkdirs() }

    data class Result(val book: Book, val duplicate: Boolean)

    suspend fun import(sourcePath: String, title: String? = null, author: String? = null): Result {
        val source = File(sourcePath)
        require(source.isFile) { "Not a file: $sourcePath" }
        require(source.extension.equals("pdf", ignoreCase = true)) { "Only PDF files are supported" }
        val hash = sha256(source)
        val destName = "$hash.pdf"
        val dest = File(libraryDir, destName)
        val duplicate = dest.isFile
        if (!duplicate) source.copyTo(dest, overwrite = false)
        val book = books.importBook(
            BookImportInput(
                title = title ?: source.nameWithoutExtension,
                author = author, description = null,
                fileId = dest.absolutePath, fileHash = hash,
            )
        )
        uploads?.schedule(book.id, book.fileId, hash)
        return Result(book, duplicate)
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().buffered().use { input ->
            val buf = ByteArray(1 shl 20)
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                digest.update(buf, 0, n)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }
}
