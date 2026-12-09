package com.pagewise.core

import com.pagewise.core.export.buildNotesMarkdown
import com.pagewise.core.model.Annotation
import com.pagewise.core.model.AnnotationType
import com.pagewise.core.model.Note
import kotlinx.datetime.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class NotesExportTest {
    private val now = Instant.parse("2026-12-08T10:00:00Z")

    private fun note(id: String, content: String, page: Int?) = Note(
        id = id, bookId = "book-1", pageIndex = page, content = content, revision = 1,
        createdAt = now, updatedAt = now,
    )

    private fun highlight(page: Int, text: String, comment: String? = null) = Annotation(
        id = "hl-$page-$text", bookId = "book-1", pageIndex = page,
        type = AnnotationType.HIGHLIGHT, selectedText = text, color = "#F2C14E",
        note = comment, bounds = emptyList(), createdAt = now, updatedAt = now,
    )

    @Test
    fun notesAreGroupedUnderTheirBookAndSortedByPage() {
        val md = buildNotesMarkdown(
            "Dune",
            listOf(note("n1", "loose thought", null), note("n2", "on page 12", 11)),
            emptyList(),
        )
        assertTrue(md.startsWith("# Notes on Dune\n\n## Notes\n\n"))
        // A note with no page sorts last, so the page order reads top to bottom.
        assertTrue(md.indexOf("on page 12 (p. 12)") < md.indexOf("loose thought"))
        assertFalse(md.contains("## Highlights"))
    }

    @Test
    fun highlightsCarryTheirCommentAndPage() {
        val md = buildNotesMarkdown(
            "Dune",
            emptyList(),
            listOf(highlight(4, "fear is the mind-killer", "the litany"), highlight(1, "opening line")),
        )
        assertTrue(md.contains("> opening line"))
        assertTrue(md.contains("> fear is the mind-killer"))
        assertTrue(md.contains("Comment: the litany"))
        assertTrue(md.indexOf("opening line") < md.indexOf("fear is the mind-killer"))
        assertFalse(md.contains("## Notes"))
    }

    @Test
    fun emptyBookStillProducesAHeading() {
        val md = buildNotesMarkdown("Empty", emptyList(), emptyList())
        assertEquals("# Notes on Empty\n\n", md)
    }
}
