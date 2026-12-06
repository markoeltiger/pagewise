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
import com.pagewise.core.model.Note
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
    val scope = rememberCoroutineScope()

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
        Spacer(Modifier.height(Spacing.md))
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
        }
        Spacer(Modifier.height(Spacing.md))
        if (bookNotes.isEmpty()) {
            Text("No notes yet.", color = InkSecondary)
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            items(bookNotes.size) { i ->
                NoteCard(
                    note = bookNotes[i],
                    onSave = { updated -> scope.launch { notes.upsert(updated) } },
                    onDelete = { id -> scope.launch { notes.delete(id) } },
                    onOpenPage = { onOpenBook(bookNotes[i].bookId) },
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
