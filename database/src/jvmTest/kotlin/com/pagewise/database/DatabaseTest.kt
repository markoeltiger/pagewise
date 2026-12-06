package com.pagewise.database

import androidx.room.Room
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import java.io.File
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

class DatabaseTest {
    private val file = File.createTempFile("pagewise-db-test", ".db")
    private val db = buildDatabase(
        Room.databaseBuilder<PagewiseDatabase>(file.absolutePath)
    )

    @AfterTest
    fun cleanup() {
        db.close()
        file.delete()
    }

    @Test
    fun insertAndReadBookWithProgress() = runTest {
        val book = BookEntity(
            id = "b1", title = "Test", author = "A", description = null,
            filePath = "/tmp/x.pdf", fileHash = "h1", totalPages = 10,
            readingStatus = "UNREAD", createdAtEpochMs = 1, updatedAtEpochMs = 2,
        )
        db.bookDao().upsert(book)
        assertEquals("Test", db.bookDao().getById("b1")?.title)
        assertNotNull(db.bookDao().getByHash("h1"))
        assertEquals(1, db.bookDao().observeBooks().first().size)

        db.readingProgressDao().upsert(
            ReadingProgressEntity("b1", "dev1", pageIndex = 4, scrollOffset = 0f, zoomScale = 1f, updatedAtEpochMs = 3)
        )
        assertEquals(4, db.readingProgressDao().get("b1", "dev1")?.pageIndex)
        assertEquals(4, db.readingProgressDao().getLatest("b1")?.pageIndex)
    }

    @Test
    fun annotationsAndNotesRoundTrip() = runTest {
        db.annotationDao().upsert(
            AnnotationEntity(
                id = "a1", bookId = "b1", pageIndex = 3, type = "HIGHLIGHT",
                selectedText = "hello", color = "#E8A33D", note = null,
                boundsEncoded = "10,20,100,40;10,44,80,64",
                createdAtEpochMs = 1, updatedAtEpochMs = 1,
            )
        )
        val list = db.annotationDao().observeForBook("b1").first()
        assertEquals(1, list.size)
        assertEquals("10,20,100,40;10,44,80,64", list[0].boundsEncoded)
        db.annotationDao().delete("a1")
        assertEquals(0, db.annotationDao().observeForBook("b1").first().size)

        db.noteDao().upsert(
            NoteEntity("n1", "b1", pageIndex = 3, content = "first note", revision = 1,
                createdAtEpochMs = 1, updatedAtEpochMs = 1)
        )
        db.noteDao().upsert(
            NoteEntity("n1", "b1", pageIndex = 3, content = "edited", revision = 2,
                createdAtEpochMs = 1, updatedAtEpochMs = 2)
        )
        val notes = db.noteDao().observeForBook("b1").first()
        assertEquals(1, notes.size)
        assertEquals("edited", notes[0].content)
        assertEquals(2, notes[0].revision)
    }

    @Test
    fun bookmarksRoundTrip() = runTest {
        db.bookmarkDao().upsert(BookmarkEntity("bm1", "b1", pageIndex = 2, label = null, createdAtEpochMs = 1))
        assertEquals(2, db.bookmarkDao().getForPage("b1", 2)?.pageIndex)
        assertEquals(1, db.bookmarkDao().observeForBook("b1").first().size)
        db.bookmarkDao().delete("bm1")
        assertEquals(0, db.bookmarkDao().observeForBook("b1").first().size)
    }

    @Test
    fun collectionsRoundTrip() = runTest {
        db.collectionDao().upsert(CollectionEntity("c1", "Sci-fi", 1, 1))
        db.collectionDao().addBook(CollectionBookEntity("c1", "b1"))
        assertEquals(listOf("Sci-fi"), db.collectionDao().observeAll().first().map { it.name })
        assertEquals(listOf("b1"), db.collectionDao().observeBookIds("c1").first())
        db.collectionDao().removeBook("c1", "b1")
        assertEquals(0, db.collectionDao().observeBookIds("c1").first().size)
        db.collectionDao().deleteLinks("c1")
        db.collectionDao().delete("c1")
        assertEquals(0, db.collectionDao().observeAll().first().size)
    }

    @Test
    fun duplicateHashIsDetectable() = runTest {
        val book = BookEntity(
            id = "b2", title = "Dup", author = null, description = null,
            filePath = "/tmp/y.pdf", fileHash = "same", totalPages = null,
            readingStatus = "UNREAD", createdAtEpochMs = 1, updatedAtEpochMs = 1,
        )
        db.bookDao().upsert(book)
        assertEquals("b2", db.bookDao().getByHash("same")?.id)
    }
}
