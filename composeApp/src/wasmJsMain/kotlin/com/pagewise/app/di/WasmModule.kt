package com.pagewise.app.di

import com.pagewise.app.idb.IdbBookFileSource
import com.pagewise.app.idb.idbStoreFile
import com.pagewise.sync.BookFileFetcher
import com.pagewise.app.idb.IdbChangeApplier
import com.pagewise.app.idb.IdbCursorStore
import com.pagewise.app.idb.IdbOutboxStore
import com.pagewise.app.idb.WebSyncRecorder
import com.pagewise.app.idb.IdbStore
import com.pagewise.app.idb.idbChanges
import com.pagewise.app.idb.idbGet
import com.pagewise.app.idb.idbJson
import com.pagewise.app.idb.idbPut
import com.pagewise.app.idb.WebStorageReconciler
import com.pagewise.app.newId
import com.pagewise.core.model.Annotation
import com.pagewise.core.model.Book
import com.pagewise.core.model.Bookmark
import com.pagewise.core.model.Collection
import com.pagewise.core.model.Note
import com.pagewise.core.model.ReadingProgress
import com.pagewise.core.model.ReadingStatus
import com.pagewise.core.model.latestPerBook
import com.pagewise.core.repository.AnnotationRepository
import com.pagewise.core.repository.BookImportInput
import com.pagewise.core.repository.BookmarkRepository
import com.pagewise.core.repository.CollectionRepository
import com.pagewise.core.repository.BookRepository
import com.pagewise.core.repository.NoteRepository
import com.pagewise.core.repository.ReadingProgressRepository
import com.pagewise.sync.BookFileSource
import com.pagewise.sync.CursorStore
import com.pagewise.sync.DeviceIdProvider
import com.pagewise.sync.LocalStorageDeviceIdProvider
import com.pagewise.sync.OutboxStore
import com.pagewise.sync.PostSyncTask
import com.pagewise.sync.RemoteChangeApplier
import com.pagewise.sync.auth.LocalStorageSessionStorage
import com.pagewise.sync.auth.SessionStorage
import com.pagewise.sync.auth.AuthApi
import com.pagewise.sync.storage.StorageApi
import kotlin.js.JsAny
import kotlin.js.Promise
import kotlinx.coroutines.await
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlin.time.Clock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.koin.dsl.module

/**
 * IndexedDB-backed repositories (PW-013 web part). Entities are stored as JSON
 * strings per object store through the pagewise-idb.js bridge; PDF bytes live
 * in the "files" store keyed by SHA-256, written by the browser import picker.
 */

class IdbBookRepository(private val recorder: WebSyncRecorder = WebSyncRecorder()) : BookRepository {
    private val store = IdbStore("books", Book.serializer()) { it.id }
    override fun observeBooks(): Flow<List<Book>> =
        store.observeAll().map { list -> list.sortedByDescending { it.updatedAt } }
    override suspend fun getBook(id: String): Book? = store.get(id)
    override suspend fun importBook(input: BookImportInput): Book {
        val now = Clock.System.now()
        val book = Book(
            id = newId("book"), title = input.title, author = input.author,
            description = input.description, fileId = input.fileId, coverId = null,
            totalPages = input.totalPages, readingStatus = ReadingStatus.UNREAD,
            createdAt = now, updatedAt = now,
        )
        store.put(book)
        recorder.upsert(book)
        return book
    }
    override suspend fun updateBook(book: Book) {
        val updated = book.copy(updatedAt = Clock.System.now())
        store.put(updated)
        recorder.upsert(updated)
    }
    override suspend fun deleteBook(id: String) {
        store.remove(id)
        recorder.deleteBook(id)
    }
}

class IdbProgressRepository(private val recorder: WebSyncRecorder = WebSyncRecorder()) : ReadingProgressRepository {
    private val store = IdbStore("progress", ReadingProgress.serializer()) {
        "${it.bookId}:${it.deviceId}"
    }
    override suspend fun saveProgress(progress: ReadingProgress) {
        store.put(progress)
        recorder.upsert(progress)
    }
    override suspend fun getProgress(bookId: String, deviceId: String): ReadingProgress? =
        store.get("$bookId:$deviceId")

    override suspend fun getLatestProgress(bookId: String): ReadingProgress? =
        store.all().filter { it.bookId == bookId }.maxByOrNull { it.updatedAt }

    override fun observeLatestProgress(): Flow<Map<String, ReadingProgress>> =
        store.observeAll().map { list -> latestPerBook(list) }
}

class IdbAnnotationRepository(private val recorder: WebSyncRecorder = WebSyncRecorder()) : AnnotationRepository {
    private val store = IdbStore("annotations", Annotation.serializer()) { it.id }
    override fun observeAnnotations(bookId: String): Flow<List<Annotation>> =
        store.observeAll().map { list -> list.filter { it.bookId == bookId } }
    override fun observeAll(): Flow<List<Annotation>> = store.observeAll()
    override suspend fun create(annotation: Annotation) {
        store.put(annotation)
        recorder.upsert(annotation)
    }
    override suspend fun update(annotation: Annotation) {
        val updated = annotation.copy(updatedAt = Clock.System.now())
        store.put(updated)
        recorder.upsert(updated)
    }
    override suspend fun delete(id: String) {
        store.remove(id)
        recorder.deleteAnnotation(id)
    }
}

class IdbNoteRepository(private val recorder: WebSyncRecorder = WebSyncRecorder()) : NoteRepository {
    private val store = IdbStore("notes", Note.serializer()) { it.id }
    override fun observeNotes(bookId: String): Flow<List<Note>> =
        store.observeAll().map { list -> list.filter { it.bookId == bookId } }
    override suspend fun upsert(note: Note) {
        store.put(note)
        recorder.upsert(note)
    }
    override suspend fun delete(id: String) {
        store.remove(id)
        recorder.deleteNote(id)
    }
}

class IdbBookmarkRepository(private val recorder: WebSyncRecorder = WebSyncRecorder()) : BookmarkRepository {
    private val store = IdbStore("bookmarks", Bookmark.serializer()) { it.id }
    override fun observeBookmarks(bookId: String): Flow<List<Bookmark>> =
        store.observeAll().map { list -> list.filter { it.bookId == bookId } }
    override suspend fun add(bookmark: Bookmark) {
        store.put(bookmark)
        recorder.upsert(bookmark)
    }
    override suspend fun delete(id: String) {
        store.remove(id)
        recorder.deleteBookmark(id)
    }
    override suspend fun getForPage(bookId: String, pageIndex: Int): Bookmark? =
        store.all().firstOrNull { it.bookId == bookId && it.pageIndex == pageIndex }
}

class IdbCollectionRepository(private val recorder: WebSyncRecorder = WebSyncRecorder()) : CollectionRepository {
    private val cols = IdbStore("collections", Collection.serializer()) { it.id }
    private val linkChanges = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    private val linksSerializer = ListSerializer(String.serializer())

    override fun observeCollections(): Flow<List<Collection>> = cols.observeAll()

    override fun observeCollectionBookIds(collectionId: String): Flow<List<String>> = flow {
        emit(loadLinks(collectionId))
        // Local writes signal via linkChanges; sync-applied writes via the shared store flow.
        kotlinx.coroutines.flow.merge(linkChanges, idbChanges("links")).collect { emit(loadLinks(collectionId)) }
    }

    private suspend fun loadLinks(collectionId: String): List<String> =
        (idbGet("links", collectionId).await() as? kotlin.js.JsString)
            ?.toString()?.let { runCatching { idbJson.decodeFromString(linksSerializer, it) }.getOrNull() }
            ?: emptyList()

    private suspend fun saveLinks(collectionId: String, bookIds: List<String>) {
        idbPut("links", collectionId, idbJson.encodeToString(linksSerializer, bookIds)).await()
        linkChanges.tryEmit(Unit)
    }

    override suspend fun createCollection(name: String): Collection {
        val now = Clock.System.now()
        val c = Collection(id = newId("col"), name = name.trim(), createdAt = now, updatedAt = now)
        cols.put(c)
        recorder.upsert(c)
        return c
    }

    override suspend fun addBook(collectionId: String, bookId: String) {
        val current = loadLinks(collectionId)
        if (bookId !in current) {
            saveLinks(collectionId, current + bookId)
            recorder.addBook(collectionId, bookId)
        }
    }

    override suspend fun removeBook(collectionId: String, bookId: String) {
        saveLinks(collectionId, loadLinks(collectionId) - bookId)
        recorder.removeBook(collectionId, bookId)
    }

    override suspend fun deleteCollection(id: String) {
        cols.remove(id)
        saveLinks(id, emptyList())
        recorder.deleteCollection(id)
    }
}

actual val platformModule = module {
    single<BookRepository> { IdbBookRepository() }
    single<ReadingProgressRepository> { IdbProgressRepository() }
    single<AnnotationRepository> { IdbAnnotationRepository() }
    single<NoteRepository> { IdbNoteRepository() }
    single<BookmarkRepository> { IdbBookmarkRepository() }
    single<CollectionRepository> { IdbCollectionRepository() }
    single<OutboxStore> { IdbOutboxStore() }
    single<RemoteChangeApplier> { IdbChangeApplier() }
    single<CursorStore> { IdbCursorStore() }
    single<SessionStorage> { LocalStorageSessionStorage() }
    single<BookFileFetcher> {
        val storage = get<StorageApi>()
        val auth = get<AuthApi>()
        val books = IdbStore("books", Book.serializer()) { it.id }
        val files = IdbBookFileSource()
        BookFileFetcher(
            localPath = { bookId ->
                books.get(bookId)?.let { book -> book.fileId.takeIf { files.bytesFor(it) != null } }
            },
            fetchBytes = { bookId ->
                auth.currentSession?.user?.id?.let { owner ->
                    runCatching { storage.download(storage.pathFor(owner, bookId)) }.getOrNull()
                }
            },
            save = { bookId, bytes ->
                books.get(bookId)?.let { book ->
                    runCatching { idbStoreFile(book.fileId, bytes) }.getOrNull()?.let { book.fileId }
                }
            },
        )
    }
    single<DeviceIdProvider> { LocalStorageDeviceIdProvider() }
    single<BookFileSource> { IdbBookFileSource() }
    single<PostSyncTask> {
        WebStorageReconciler(get(), get(), CoroutineScope(SupervisorJob() + Dispatchers.Default))
    }
}
