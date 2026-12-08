package com.pagewise.core

import com.pagewise.core.export.ExportedCollection
import com.pagewise.core.export.LibraryExport
import com.pagewise.core.export.LibraryExporter
import com.pagewise.core.model.Book
import com.pagewise.core.model.Collection
import com.pagewise.core.model.Note
import com.pagewise.core.model.ReadingStatus
import kotlinx.datetime.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class LibraryExportTest {
    private val t = Instant.fromEpochSeconds(1_700_000_000)

    @Test
    fun roundTripsLibraryNotesAndCollections() {
        val book = Book("b1", "Title", "Author", null, "abc123", null, 10, ReadingStatus.READING, t, t)
        val export = LibraryExport(
            exportedAt = "2026-12-08T10:00:00Z",
            books = listOf(book),
            collections = listOf(ExportedCollection(Collection("c1", "Shelf", t, t), listOf("b1"))),
            notes = listOf(Note("n1", "b1", 3, "hello", 1, t, t)),
            annotations = emptyList(),
            bookmarks = emptyList(),
        )
        val text = LibraryExporter.toJson(export)
        assertTrue(text.contains("pagewise-library-export"))
        assertTrue(text.contains("abc123")) // original file reference preserved
        assertEquals(export, LibraryExporter.parse(text))
    }
}
