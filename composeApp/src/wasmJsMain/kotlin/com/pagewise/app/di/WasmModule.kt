package com.pagewise.app.di

import com.pagewise.core.model.Book
import com.pagewise.core.model.ReadingProgress
import com.pagewise.core.model.ReadingStatus
import com.pagewise.core.repository.BookImportInput
import com.pagewise.core.repository.BookRepository
import com.pagewise.core.repository.ReadingProgressRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.datetime.Clock
import org.koin.dsl.module

/**
 * In-memory repositories so the web app runs until the IndexedDB adapter lands
 * (PW-013 web part, PW-011 gate). Data is lost on reload; that is expected for now.
 */
class InMemoryBookRepository : BookRepository {
    private val books = MutableStateFlow<List<Book>>(emptyList())
    override fun observeBooks(): Flow<List<Book>> = books
    override suspend fun getBook(id: String): Book? = books.value.firstOrNull { it.id == id }
    override suspend fun importBook(input: BookImportInput): Book {
        val now = Clock.System.now()
        val book = Book(
            id = "local-" + (books.value.size + 1), title = input.title, author = input.author,
            description = input.description, fileId = input.fileId, coverId = null,
            totalPages = input.totalPages, readingStatus = ReadingStatus.UNREAD,
            createdAt = now, updatedAt = now,
        )
        books.value = books.value + book
        return book
    }
    override suspend fun deleteBook(id: String) {
        books.value = books.value.filterNot { it.id == id }
    }
}

class InMemoryProgressRepository : ReadingProgressRepository {
    private val store = mutableMapOf<Pair<String, String>, ReadingProgress>()
    override suspend fun saveProgress(progress: ReadingProgress) {
        store[progress.bookId to progress.deviceId] = progress
    }
    override suspend fun getProgress(bookId: String, deviceId: String): ReadingProgress? =
        store[bookId to deviceId]
}

actual val platformModule = module {
    single<BookRepository> { InMemoryBookRepository() }
    single<ReadingProgressRepository> { InMemoryProgressRepository() }
}
