package com.pagewise.app.notebook

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.pagewise.app.newId
import com.pagewise.app.theme.*
import com.pagewise.core.model.Annotation
import com.pagewise.core.model.Note
import com.pagewise.core.repository.AnnotationRepository
import com.pagewise.core.repository.BookRepository
import com.pagewise.core.repository.NoteRepository
import kotlin.time.Clock
import kotlinx.coroutines.launch
import org.koin.compose.koinInject

/**
 * Book notebook (PW-029): create, edit, delete and page-associate notes per book.
 * Persisted offline through NoteRepository (Room on desktop/Android).
 */
@Composable
fun NotebookScreen(onOpenBook: (String) -> Unit) {
    val books = koinInject<BookRepository>()
    val notes = koinInject<NoteRepository>()
    val annotations = koinInject<AnnotationRepository>()
    val scope = rememberCoroutineScope()
    val allHighlights by annotations.observeAll().collectAsState(initial = emptyList())
    var showHighlights by remember { mutableStateOf(false) }
    var notebookQuery by remember { mutableStateOf("") }

    val bookList by books.observeBooks().collectAsState(initial = emptyList())
    var selectedBookId by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(bookList) {
        if (selectedBookId == null || bookList.none { it.id == selectedBookId }) {
            selectedBookId = bookList.firstOrNull()?.id
        }
    }
    val bookId = selectedBookId
    val bookNotes by remember(bookId) {
        if (bookId == null) kotlinx.coroutines.flow.flowOf(emptyList())
        else notes.observeNotes(bookId)
    }.collectAsState(initial = emptyList())

    Column(Modifier.fillMaxSize().background(Ivory).padding(Spacing.lg)) {
        Text("Notebook", style = MaterialTheme.typography.headlineLarge, color = Ink)
        Spacer(Modifier.height(Spacing.md))
        if (bookList.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("Import a PDF first, then take notes on it.", color = InkSecondary)
            }
            return@Column
        }
        LazyRow(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            items(bookList.size) { i ->
                val b = bookList[i]
                val active = b.id == selectedBookId
                Box(
                    Modifier.clip(RoundedCornerShape(Corners.pill))
                        .background(if (active) Terracotta else Ink.copy(alpha = 0.08f))
                        .clickable { selectedBookId = b.id }
                        .padding(horizontal = Spacing.md, vertical = Spacing.sm),
                ) {
                    Text(b.title, color = if (active) OnDark else Ink,
                        style = MaterialTheme.typography.labelLarge, maxLines = 1)
                }
            }
        }
        Spacer(Modifier.height(Spacing.sm))
        AppTextField(
            value = notebookQuery, onValueChange = { notebookQuery = it },
            placeholder = "Search notes and highlights",
        )
        Spacer(Modifier.height(Spacing.md))
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            listOf("Notes", "Highlights").forEachIndexed { i, label ->
                val active = showHighlights == (i == 1)
                Box(
                    Modifier.clip(RoundedCornerShape(Corners.pill))
                        .background(if (active) Ink.copy(alpha = 0.85f) else Ink.copy(alpha = 0.08f))
                        .clickable { showHighlights = i == 1 }
                        .padding(horizontal = Spacing.md, vertical = Spacing.sm),
                ) {
                    Text(label, color = if (active) Ivory else Ink,
                        style = MaterialTheme.typography.labelLarge)
                }
            }
        }
        Spacer(Modifier.height(Spacing.md))
        if (showHighlights) {
            HighlightsList(
                allHighlights.filter {
                    notebookQuery.isBlank() ||
                        it.selectedText?.contains(notebookQuery, ignoreCase = true) == true ||
                        it.note?.contains(notebookQuery, ignoreCase = true) == true
                },
                bookList, onOpenBook,
            )
            return@Column
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            AppPrimaryButton(text = "New note", onClick = {
                val id = bookId ?: return@AppPrimaryButton
                scope.launch {
                    val now = Clock.System.now()
                    notes.upsert(
                        Note(
                            id = newId("note"), bookId = id, pageIndex = null,
                            content = "", revision = 1, createdAt = now, updatedAt = now,
                        )
                    )
                }
            })
            Spacer(Modifier.width(Spacing.sm))
            bookList.firstOrNull { it.id == bookId }?.let { b ->
                Text(
                    "Notes on ${b.title}",
                    color = InkSecondary, style = MaterialTheme.typography.bodyMedium,
                )
            }
            Spacer(Modifier.weight(1f))
            Text(
                "Export", color = Terracotta, style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.clip(RoundedCornerShape(6.dp))
                    .clickable {
                        val b = bookList.firstOrNull { it.id == bookId } ?: return@clickable
                        val md = buildNotesMarkdown(b.title, bookNotes, allHighlights.filter { it.bookId == b.id })
                        scope.launch(kotlinx.coroutines.Dispatchers.Default) {
                            exportTextFile("${b.title.replace(Regex("[^A-Za-z0-9]+"), "-")}-notes.md", md)
                        }
                    }
                    .padding(6.dp),
            )
        }
        Spacer(Modifier.height(Spacing.md))
        val visibleNotes = bookNotes.filter {
            notebookQuery.isBlank() || it.content.contains(notebookQuery, ignoreCase = true)
        }
        if (visibleNotes.isEmpty()) {
            Text(if (bookNotes.isEmpty()) "No notes yet." else "No notes match the search.",
                color = InkSecondary)
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            items(visibleNotes.size) { i ->
                NoteCard(
                    note = visibleNotes[i],
                    onSave = { updated -> scope.launch { notes.upsert(updated) } },
                    onDelete = { id -> scope.launch { notes.delete(id) } },
                    onOpenPage = { onOpenBook(visibleNotes[i].bookId) },
                )
            }
        }
    }
}

@Composable
private fun NoteCard(
    note: Note,
    onSave: (Note) -> Unit,
    onDelete: (String) -> Unit,
    onOpenPage: () -> Unit,
) {
    var editing by remember(note.id) { mutableStateOf(note.content.isEmpty()) }
    var draft by remember(note.id) { mutableStateOf(note.content) }
    var pageDraft by remember(note.id) { mutableStateOf(note.pageIndex?.plus(1)?.toString() ?: "") }

    AppCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(Spacing.md)) {
            if (editing) {
                AppTextField(
                    value = draft, onValueChange = { draft = it },
                    placeholder = "Write your note...", singleLine = false,
                )
                Spacer(Modifier.height(Spacing.sm))
                AppTextField(
                    value = pageDraft,
                    onValueChange = { pageDraft = it.filter(Char::isDigit) },
                    placeholder = "Page (optional)",
                )
                Spacer(Modifier.height(Spacing.sm))
                Row {
                    AppPrimaryButton(text = "Save", onClick = {
                        val now = Clock.System.now()
                        onSave(
                            note.copy(
                                content = draft.trim(),
                                pageIndex = pageDraft.toIntOrNull()?.let { (it - 1).coerceAtLeast(0) },
                                revision = note.revision + 1,
                                updatedAt = now,
                            )
                        )
                        editing = false
                    })
                    Spacer(Modifier.width(Spacing.sm))
                    Text(
                        "Cancel", color = InkSecondary,
                        modifier = Modifier.clip(RoundedCornerShape(8.dp))
                            .clickable { editing = false }.padding(Spacing.sm),
                    )
                }
            } else {
                Text(note.content, color = Ink, style = MaterialTheme.typography.bodyLarge)
                Spacer(Modifier.height(Spacing.xs))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    note.pageIndex?.let {
                        Text(
                            "Page ${it + 1}",
                            color = MutedGold, style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.clip(RoundedCornerShape(6.dp))
                                .clickable { onOpenPage() }.padding(vertical = 2.dp, horizontal = 4.dp),
                        )
                        Spacer(Modifier.width(Spacing.sm))
                    }
                    Text("rev ${note.revision}", color = InkSecondary,
                        style = MaterialTheme.typography.labelMedium)
                    Spacer(Modifier.weight(1f))
                    Text(
                        "Edit", color = Terracotta, style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.clip(RoundedCornerShape(6.dp))
                            .clickable { editing = true }.padding(6.dp),
                    )
                    Spacer(Modifier.width(Spacing.sm))
                    Text(
                        "Delete", color = InkSecondary, style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.clip(RoundedCornerShape(6.dp))
                            .clickable { onDelete(note.id) }.padding(6.dp),
                    )
                }
            }
        }
    }
}

/** Unified highlights across every book (PW-030): text, source book, page, jump-in. */
@Composable
private fun HighlightsList(
    highlights: List<Annotation>,
    books: List<com.pagewise.core.model.Book>,
    onOpenBook: (String) -> Unit,
) {
    if (highlights.isEmpty()) {
        Text("No highlights yet. Tap a line while reading to highlight it.", color = InkSecondary)
        return
    }
    LazyColumn(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        items(highlights.size) { i ->
            val h = highlights[i]
            val book = books.firstOrNull { it.id == h.bookId }
            AppCard(Modifier.fillMaxWidth()) {
                Column(
                    Modifier.padding(Spacing.md)
                        .clickable { onOpenBook(h.bookId) },
                ) {
                    Text(
                        h.selectedText ?: "(${h.type.name.lowercase()})",
                        color = Ink, style = MaterialTheme.typography.bodyLarge,
                    )
                    Spacer(Modifier.height(Spacing.xs))
                    Text(
                        "${book?.title ?: "Unknown book"} · page ${h.pageIndex + 1}",
                        color = MutedGold, style = MaterialTheme.typography.labelMedium,
                    )
                }
            }
        }
    }
}


/** Markdown export of a book's notes and highlights (PW-031). */
internal fun buildNotesMarkdown(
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
