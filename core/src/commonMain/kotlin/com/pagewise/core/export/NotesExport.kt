package com.pagewise.core.export

import com.pagewise.core.model.Annotation
import com.pagewise.core.model.Note

/**
 * Markdown export of one book's notes and highlights (PW-029, PW-031).
 *
 * Pure and platform-free so the notebook on desktop, Android and web produces
 * the same text, and so the format can be tested without a UI.
 */
fun buildNotesMarkdown(
    bookTitle: String,
    notes: List<Note>,
    highlights: List<Annotation>,
): String {
    val sb = StringBuilder("# Notes on ").append(bookTitle).append("\n\n")
    if (notes.isNotEmpty()) {
        sb.append("## Notes\n\n")
        for (n in notes.sortedBy { it.pageIndex ?: Int.MAX_VALUE }) {
            val page = n.pageIndex?.let { " (p. ${it + 1})" } ?: ""
            sb.append("- ").append(n.content).append(page).append("\n")
        }
        sb.append("\n")
    }
    if (highlights.isNotEmpty()) {
        sb.append("## Highlights\n\n")
        for (h in highlights.sortedBy { it.pageIndex }) {
            sb.append("> ").append(h.selectedText ?: "").append("\n\n")
            h.note?.takeIf { it.isNotBlank() }?.let { sb.append("Comment: ").append(it).append("\n") }
            sb.append("— page ").append(h.pageIndex + 1).append("\n\n")
        }
    }
    return sb.toString()
}
