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
