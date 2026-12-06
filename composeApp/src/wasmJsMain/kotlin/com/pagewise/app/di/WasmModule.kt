package com.pagewise.app.di

import com.pagewise.core.model.Annotation
import com.pagewise.core.model.Book
import com.pagewise.core.model.Bookmark
import com.pagewise.core.model.Collection
import com.pagewise.core.model.Note
import com.pagewise.core.model.ReadingProgress
import com.pagewise.core.model.ReadingStatus
import com.pagewise.core.repository.AnnotationRepository
import com.pagewise.core.repository.BookImportInput
import com.pagewise.core.repository.BookmarkRepository
import com.pagewise.core.repository.CollectionRepository
import com.pagewise.core.repository.BookRepository
import com.pagewise.core.repository.NoteRepository
import com.pagewise.core.repository.ReadingProgressRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlin.time.Clock
import org.koin.dsl.module

/**
 * In-memory repositories so the web app runs until the IndexedDB adapter lands
 * (PW-013 web part, PW-011 gate). Data is lost on reload; that is expected for now.
 */
class InMemoryBookRepository : BookRepository {
    private val books = MutableStateFlow<List<Book>>(emptyList())
    override fun observeBooks(): Flow<List<Book>> = books
    override suspend fun getBook(id: String): Book? = books.value.firstOrNull { it.id == id }
    override suspend fun updateBook(book: Book) {
        books.value = books.value.map { if (it.id == book.id) book else it }
    }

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

class InMemoryAnnotationRepository : AnnotationRepository {
    private val items = MutableStateFlow<List<Annotation>>(emptyList())
    override fun observeAnnotations(bookId: String): Flow<List<Annotation>> =
        MutableStateFlow(items.value.filter { it.bookId == bookId })
    override fun observeAll(): Flow<List<Annotation>> = items
    override suspend fun create(annotation: Annotation) { items.value = items.value + annotation }
    override suspend fun update(annotation: Annotation) {
        items.value = items.value.map { if (it.id == annotation.id) annotation else it }
    }
    override suspend fun delete(id: String) { items.value = items.value.filterNot { it.id == id } }
}

class InMemoryNoteRepository : NoteRepository {
    private val items = MutableStateFlow<List<Note>>(emptyList())
    override fun observeNotes(bookId: String): Flow<List<Note>> =
        MutableStateFlow(items.value.filter { it.bookId == bookId })
    override suspend fun upsert(note: Note) {
        items.value = items.value.filterNot { it.id == note.id } + note
    }
    override suspend fun delete(id: String) { items.value = items.value.filterNot { it.id == id } }
}

class InMemoryBookmarkRepository : BookmarkRepository {
    private val items = MutableStateFlow<List<Bookmark>>(emptyList())
    override fun observeBookmarks(bookId: String): Flow<List<Bookmark>> =
        MutableStateFlow(items.value.filter { it.bookId == bookId })
    override suspend fun add(bookmark: Bookmark) {
        items.value = items.value.filterNot { it.id == bookmark.id } + bookmark
    }
    override suspend fun delete(id: String) { items.value = items.value.filterNot { it.id == id } }
    override suspend fun getForPage(bookId: String, pageIndex: Int): Bookmark? =
        items.value.firstOrNull { it.bookId == bookId && it.pageIndex == pageIndex }
}

class InMemoryCollectionRepository : CollectionRepository {
    private val collections = MutableStateFlow<List<Collection>>(emptyList())
    private val links = MutableStateFlow<Map<String, Set<String>>>(emptyMap())
    override fun observeCollections(): Flow<List<Collection>> = collections
    override fun observeCollectionBookIds(collectionId: String): Flow<List<String>> =
        MutableStateFlow(links.value[collectionId]?.toList() ?: emptyList())
    override suspend fun createCollection(name: String): Collection {
        val now = Clock.System.now()
        val c = Collection(id = "col-" + (collections.value.size + 1), name = name.trim(),
            createdAt = now, updatedAt = now)
        collections.value = collections.value + c
        return c
    }
    override suspend fun addBook(collectionId: String, bookId: String) {
        links.value = links.value + (collectionId to ((links.value[collectionId] ?: emptySet()) + bookId))
    }
    override suspend fun removeBook(collectionId: String, bookId: String) {
        links.value = links.value + (collectionId to ((links.value[collectionId] ?: emptySet()) - bookId))
    }
    override suspend fun deleteCollection(id: String) {
        collections.value = collections.value.filterNot { it.id == id }
        links.value = links.value - id
    }
}

actual val platformModule = module {
    single<BookRepository> { InMemoryBookRepository() }
    single<ReadingProgressRepository> { InMemoryProgressRepository() }
    single<AnnotationRepository> { InMemoryAnnotationRepository() }
    single<NoteRepository> { InMemoryNoteRepository() }
    single<BookmarkRepository> { InMemoryBookmarkRepository() }
    single<CollectionRepository> { InMemoryCollectionRepository() }
}
