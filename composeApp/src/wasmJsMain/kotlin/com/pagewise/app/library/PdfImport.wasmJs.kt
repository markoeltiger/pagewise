package com.pagewise.app.library

import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import com.pagewise.app.idb.idbJson
import com.pagewise.core.repository.BookImportInput
import com.pagewise.core.repository.BookRepository
import com.pagewise.sync.BookUploadService
import kotlin.js.JsAny
import kotlin.js.Promise
import kotlinx.coroutines.await
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import org.koin.compose.koinInject

@Serializable
private data class PickedFile(val hash: String, val name: String, val duplicate: Boolean)

// JS: opens the picker, SHA-256 hashes the PDF, stores bytes in IndexedDB,
// resolves with a JSON string or null on cancel (pagewise-idb.js).
private external fun pagewisePickPdf(): Promise<JsAny?>

/**
 * Browser PDF import (PW-014 web part): the file bytes live in the IndexedDB
 * "files" store keyed by SHA-256, the book row references that hash as fileId.
 * Duplicate detection: an existing book with the same fileId is reused.
 */
@Composable
actual fun rememberPdfImport(onImported: (String) -> Unit): () -> Unit {
    val books = koinInject<BookRepository>()
    val uploads = koinInject<BookUploadService>()
    val scope = rememberCoroutineScope()
    return {
        scope.launch {
            val raw = (pagewisePickPdf().await() as? kotlin.js.JsString)?.toString() ?: return@launch
            val picked = runCatching { idbJson.decodeFromString<PickedFile>(raw) }.getOrNull()
                ?: return@launch
            val existing = books.observeBooks().first().firstOrNull { it.fileId == picked.hash }
            if (existing != null) {
                onImported(existing.title)
                return@launch
            }
            val book = books.importBook(
                BookImportInput(
                    title = picked.name.ifBlank { "Imported PDF" },
                    author = null, description = null,
                    fileId = picked.hash, fileHash = picked.hash,
                )
            )
            uploads.schedule(book.id, book.fileId, picked.hash)
            onImported(book.title)
        }
    }
}
