package com.pagewise.core.repository

import com.pagewise.core.model.Annotation
import com.pagewise.core.model.Book
import com.pagewise.core.model.Collection
import com.pagewise.core.model.Bookmark
import com.pagewise.core.model.Note
import com.pagewise.core.model.ReadingProgress
import kotlinx.coroutines.flow.Flow

data class BookImportInput(
    val title: String,
    val author: String?,
    val description: String?,
    val fileId: String,
    val fileHash: String? = null,
    val totalPages: Int? = null,
)

interface BookRepository {
    fun observeBooks(): Flow<List<Book>>
    suspend fun getBook(id: String): Book?
    suspend fun importBook(input: BookImportInput): Book
    suspend fun updateBook(book: Book)
    suspend fun deleteBook(id: String)
}

interface CollectionRepository {
    fun observeCollections(): Flow<List<Collection>>
    /** Book ids currently in the given collection. */
    fun observeCollectionBookIds(collectionId: String): Flow<List<String>>
    suspend fun createCollection(name: String): Collection
    suspend fun addBook(collectionId: String, bookId: String)
    suspend fun removeBook(collectionId: String, bookId: String)
    suspend fun deleteCollection(id: String)
}

interface ReadingProgressRepository {
    suspend fun saveProgress(progress: ReadingProgress)
    suspend fun getProgress(bookId: String, deviceId: String): ReadingProgress?

    /**
     * Newest position for this book on any device (PW-061). Opening a book on the
     * phone should land where the laptop left off, so resuming reads this rather
     * than this device's own row.
     */
    suspend fun getLatestProgress(bookId: String): ReadingProgress?

    /** Newest position per book, keyed by book id, so the library can show progress. */
    fun observeLatestProgress(): Flow<Map<String, ReadingProgress>>
}

interface BookmarkRepository {
    fun observeBookmarks(bookId: String): Flow<List<Bookmark>>
    suspend fun add(bookmark: Bookmark)
    suspend fun delete(id: String)
    suspend fun getForPage(bookId: String, pageIndex: Int): Bookmark?
}

interface NoteRepository {
    fun observeNotes(bookId: String): Flow<List<Note>>
    suspend fun upsert(note: Note)
    suspend fun delete(id: String)
}

interface AnnotationRepository {
    fun observeAnnotations(bookId: String): Flow<List<Annotation>>
    fun observeAll(): Flow<List<Annotation>>
    suspend fun create(annotation: Annotation)
    suspend fun update(annotation: Annotation)
    suspend fun delete(id: String)
}

/**
 * Implementations live in the data module and are injected with Koin (ADR-0005).
 * Every mutating call must record a sync outbox operation (ADR-0002).
 */
