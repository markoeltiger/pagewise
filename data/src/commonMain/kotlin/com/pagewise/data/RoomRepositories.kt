package com.pagewise.data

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
import com.pagewise.database.BookEntity
import com.pagewise.database.CollectionBookEntity
import com.pagewise.database.CollectionEntity
import com.pagewise.database.PagewiseDatabase
import androidx.room.withTransaction
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlin.time.Clock
import java.util.UUID

class RoomBookRepository(private val db: PagewiseDatabase) : BookRepository {
    private val outbox = SyncRecorder(db)
    override fun observeBooks(): Flow<List<Book>> =
        db.bookDao().observeBooks().map { list -> list.map { it.toDomain() } }

    override suspend fun getBook(id: String): Book? = db.bookDao().getById(id)?.toDomain()

    override suspend fun importBook(input: BookImportInput): Book {
        input.fileHash?.let { hash -> db.bookDao().getByHash(hash)?.let { return it.toDomain() } }
        val now = Clock.System.now().toEpochMilliseconds()
        val entity = BookEntity(
            id = UUID.randomUUID().toString(),
            title = input.title, author = input.author, description = input.description,
            filePath = input.fileId, fileHash = input.fileHash, totalPages = input.totalPages,
            readingStatus = ReadingStatus.UNREAD.name,
            createdAtEpochMs = now, updatedAtEpochMs = now,
        )
        db.withTransaction {
            db.bookDao().upsert(entity)
            outbox.upsert(entity)
        }
        return entity.toDomain()
    }

    override suspend fun updateBook(book: Book) {
        val existing = db.bookDao().getById(book.id) ?: return
        val updated = existing.copy(
            title = book.title, author = book.author, description = book.description,
            readingStatus = book.readingStatus.name,
            updatedAtEpochMs = Clock.System.now().toEpochMilliseconds(),
        )
        db.withTransaction {
            db.bookDao().upsert(updated)
            outbox.upsert(updated)
        }
    }

    override suspend fun deleteBook(id: String) = db.withTransaction {
        db.bookDao().delete(id)
        outbox.deleteBook(id)
    }
}

class RoomCollectionRepository(private val db: PagewiseDatabase) : CollectionRepository {
    private val outbox = SyncRecorder(db)
    override fun observeCollections(): Flow<List<Collection>> =
        db.collectionDao().observeAll().map { list -> list.map { it.toDomain() } }

    override fun observeCollectionBookIds(collectionId: String): Flow<List<String>> =
        db.collectionDao().observeBookIds(collectionId)

    override suspend fun createCollection(name: String): Collection {
        val now = Clock.System.now().toEpochMilliseconds()
        val entity = CollectionEntity(
            id = UUID.randomUUID().toString(), name = name.trim(),
            createdAtEpochMs = now, updatedAtEpochMs = now,
        )
        db.withTransaction {
            db.collectionDao().upsert(entity)
            outbox.upsert(entity)
        }
        return entity.toDomain()
    }

    override suspend fun addBook(collectionId: String, bookId: String) = db.withTransaction {
        val link = CollectionBookEntity(collectionId, bookId)
        db.collectionDao().addBook(link)
        outbox.addBook(link)
    }

    override suspend fun removeBook(collectionId: String, bookId: String) = db.withTransaction {
        db.collectionDao().removeBook(collectionId, bookId)
        outbox.removeBook(CollectionBookEntity(collectionId, bookId))
    }

    override suspend fun deleteCollection(id: String) = db.withTransaction {
        db.collectionDao().deleteLinks(id)
        db.collectionDao().delete(id)
        outbox.deleteCollection(id)
    }
}

class RoomReadingProgressRepository(private val db: PagewiseDatabase) : ReadingProgressRepository {
    private val outbox = SyncRecorder(db)
    override suspend fun saveProgress(progress: ReadingProgress) = db.withTransaction {
        val entity = progress.toEntity()
        db.readingProgressDao().upsert(entity)
        outbox.upsert(entity)
    }

    override suspend fun getProgress(bookId: String, deviceId: String): ReadingProgress? =
        db.readingProgressDao().get(bookId, deviceId)?.toDomain()
}

class RoomAnnotationRepository(private val db: PagewiseDatabase) : AnnotationRepository {
    private val outbox = SyncRecorder(db)
    override fun observeAnnotations(bookId: String): Flow<List<Annotation>> =
        db.annotationDao().observeForBook(bookId).map { list -> list.map { it.toDomain() } }

    override fun observeAll(): Flow<List<Annotation>> =
        db.annotationDao().observeAll().map { list -> list.map { it.toDomain() } }

    override suspend fun create(annotation: Annotation) = db.withTransaction {
        val entity = annotation.toEntity()
        db.annotationDao().upsert(entity)
        outbox.upsert(entity)
    }

    override suspend fun update(annotation: Annotation) = db.withTransaction {
        val entity = annotation.toEntity()
        db.annotationDao().upsert(entity)
        outbox.upsert(entity)
    }

    override suspend fun delete(id: String) = db.withTransaction {
        db.annotationDao().delete(id)
        outbox.deleteAnnotation(id)
    }
}

class RoomNoteRepository(private val db: PagewiseDatabase) : NoteRepository {
    private val outbox = SyncRecorder(db)
    override fun observeNotes(bookId: String): Flow<List<Note>> =
        db.noteDao().observeForBook(bookId).map { list -> list.map { it.toDomain() } }

    override suspend fun upsert(note: Note) = db.withTransaction {
        val entity = note.toEntity()
        db.noteDao().upsert(entity)
        outbox.upsert(entity)
    }

    override suspend fun delete(id: String) = db.withTransaction {
        db.noteDao().delete(id)
        outbox.deleteNote(id)
    }
}

class RoomBookmarkRepository(private val db: PagewiseDatabase) : BookmarkRepository {
    private val outbox = SyncRecorder(db)
    override fun observeBookmarks(bookId: String): Flow<List<Bookmark>> =
        db.bookmarkDao().observeForBook(bookId).map { list -> list.map { it.toDomain() } }

    override suspend fun add(bookmark: Bookmark) = db.withTransaction {
        val entity = bookmark.toEntity()
        db.bookmarkDao().upsert(entity)
        outbox.upsert(entity)
    }

    override suspend fun delete(id: String) = db.withTransaction {
        db.bookmarkDao().delete(id)
        outbox.deleteBookmark(id)
    }

    override suspend fun getForPage(bookId: String, pageIndex: Int): Bookmark? =
        db.bookmarkDao().getForPage(bookId, pageIndex)?.toDomain()
}
