package com.pagewise.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface BookDao {
    @Query("SELECT * FROM books ORDER BY updatedAtEpochMs DESC")
    fun observeBooks(): Flow<List<BookEntity>>

    @Query("SELECT * FROM books WHERE id = :id")
    suspend fun getById(id: String): BookEntity?

    @Query("SELECT * FROM books WHERE fileHash = :hash LIMIT 1")
    suspend fun getByHash(hash: String): BookEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(book: BookEntity)

    @Query("DELETE FROM books WHERE id = :id")
    suspend fun delete(id: String)

    @Query("SELECT * FROM books")
    suspend fun getAll(): List<BookEntity>

    /** Device-local file path update (e.g. after a download); never outbox-recorded. */
    @Query("UPDATE books SET filePath = :path WHERE id = :id")
    suspend fun updateFilePath(id: String, path: String)
}

@Dao
interface ReadingProgressDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(progress: ReadingProgressEntity)

    @Query("SELECT * FROM reading_progress WHERE bookId = :bookId AND deviceId = :deviceId")
    suspend fun get(bookId: String, deviceId: String): ReadingProgressEntity?

    @Query("SELECT * FROM reading_progress WHERE bookId = :bookId ORDER BY updatedAtEpochMs DESC LIMIT 1")
    suspend fun getLatest(bookId: String): ReadingProgressEntity?

    @Query("SELECT * FROM reading_progress ORDER BY updatedAtEpochMs DESC")
    fun observeAll(): Flow<List<ReadingProgressEntity>>

    @Query("DELETE FROM reading_progress WHERE bookId = :bookId AND deviceId = :deviceId")
    suspend fun delete(bookId: String, deviceId: String)
}

@Dao
interface AnnotationDao {
    @Query("SELECT * FROM annotations WHERE bookId = :bookId ORDER BY pageIndex, createdAtEpochMs")
    fun observeForBook(bookId: String): Flow<List<AnnotationEntity>>

    @Query("SELECT * FROM annotations ORDER BY updatedAtEpochMs DESC")
    fun observeAll(): Flow<List<AnnotationEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(annotation: AnnotationEntity)

    @Query("DELETE FROM annotations WHERE id = :id")
    suspend fun delete(id: String)
}

@Dao
interface NoteDao {
    @Query("SELECT * FROM notes WHERE bookId = :bookId ORDER BY updatedAtEpochMs DESC")
    fun observeForBook(bookId: String): Flow<List<NoteEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(note: NoteEntity)

    @Query("DELETE FROM notes WHERE id = :id")
    suspend fun delete(id: String)
}

@Dao
interface BookmarkDao {
    @Query("SELECT * FROM bookmarks WHERE bookId = :bookId ORDER BY pageIndex")
    fun observeForBook(bookId: String): Flow<List<BookmarkEntity>>

    @Query("SELECT * FROM bookmarks WHERE bookId = :bookId AND pageIndex = :pageIndex LIMIT 1")
    suspend fun getForPage(bookId: String, pageIndex: Int): BookmarkEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(bookmark: BookmarkEntity)

    @Query("DELETE FROM bookmarks WHERE id = :id")
    suspend fun delete(id: String)
}

@Dao
interface CollectionDao {
    @Query("SELECT * FROM collections ORDER BY name")
    fun observeAll(): Flow<List<CollectionEntity>>

    @Query("SELECT bookId FROM collection_books WHERE collectionId = :collectionId")
    fun observeBookIds(collectionId: String): Flow<List<String>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(collection: CollectionEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun addBook(link: CollectionBookEntity)

    @Query("DELETE FROM collection_books WHERE collectionId = :collectionId AND bookId = :bookId")
    suspend fun removeBook(collectionId: String, bookId: String)

    @Query("DELETE FROM collections WHERE id = :id")
    suspend fun delete(id: String)

    @Query("DELETE FROM collection_books WHERE collectionId = :id")
    suspend fun deleteLinks(id: String)
}

@Dao
interface SyncOperationDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun record(op: SyncOperationEntity)

    @Query("SELECT * FROM sync_operations WHERE nextAttemptAtEpochMs IS NULL OR nextAttemptAtEpochMs <= :nowEpochMs ORDER BY createdAtEpochMs ASC")
    suspend fun pending(nowEpochMs: Long): List<SyncOperationEntity>

    @Query("DELETE FROM sync_operations WHERE operationId IN (:ids)")
    suspend fun delete(ids: List<String>)

    @Query("UPDATE sync_operations SET attempts = :attempts, nextAttemptAtEpochMs = :nextAttemptAtEpochMs, lastError = :lastError WHERE operationId = :operationId")
    suspend fun markAttempt(operationId: String, attempts: Int, nextAttemptAtEpochMs: Long?, lastError: String?)

    @Query("SELECT * FROM sync_operations WHERE operationId = :operationId")
    suspend fun get(operationId: String): SyncOperationEntity?
}
