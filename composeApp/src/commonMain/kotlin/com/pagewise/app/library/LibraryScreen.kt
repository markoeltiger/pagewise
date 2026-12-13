package com.pagewise.app.library

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pagewise.app.decodeImageBitmap
import com.pagewise.app.StartupTiming
import com.pagewise.app.theme.*
import com.pagewise.app.ui.AppIcons
import com.pagewise.core.model.Book
import com.pagewise.core.model.Collection
import com.pagewise.core.repository.BookRepository
import com.pagewise.core.repository.CollectionRepository
import com.pagewise.core.repository.ReadingProgressRepository
import com.pagewise.core.model.ReadingProgress
import com.pagewise.core.usecase.GetLibrary
import com.pagewise.pdf.PdfSource
import com.pagewise.pdf.platformPdfEngine
import com.pagewise.sync.SyncEngine
import kotlin.time.Clock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.compose.koinInject
import kotlin.math.abs

/**
 * PW-015 library screen on real data (Room via GetLibrary). Layout follows Mark's
 * reference: rail on the left, ivory canvas, book grid with real covers (PW-051),
 * search, and a grid/list toggle.
 */
@Composable
fun LibraryScreen(onOpenBook: (String) -> Unit) {
    val getLibrary = koinInject<GetLibrary>()
    val bookRepo = koinInject<BookRepository>()
    val collectionRepo = koinInject<CollectionRepository>()
    val syncEngine = koinInject<SyncEngine>()
    val progressRepo = koinInject<ReadingProgressRepository>()
    // Where he stopped in each book, across devices, so the library can say it (PW-061).
    val latestProgress by progressRepo.observeLatestProgress().collectAsState(initial = emptyMap())
    val scope = rememberCoroutineScope()
    val loadedBooks by getLibrary().collectAsState(initial = null)
    LaunchedEffect(loadedBooks) {
        if (loadedBooks != null) StartupTiming.report("library loaded")
    }
    // Pull once on entering the library so a book added on another device shows up
    // now rather than at the next ten second tick (PW-058).
    LaunchedEffect(Unit) { runCatching { syncEngine.syncNow() } }
    val collections by collectionRepo.observeCollections().collectAsState(initial = emptyList())
    var activeCollection by remember { mutableStateOf<String?>(null) }
    var editingBook by remember { mutableStateOf<Book?>(null) }
    var showNewCollection by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var gridView by remember { mutableStateOf(true) }
    var message by remember { mutableStateOf<String?>(null) }
    val launchImport = rememberPdfImport { title -> message = "Imported \"$title\"" }
    val covers = remember { mutableStateMapOf<String, ImageBitmap?>() }

    val activeBookIds by remember(activeCollection) {
        if (activeCollection == null) kotlinx.coroutines.flow.flowOf<List<String>?>(null)
        else collectionRepo.observeCollectionBookIds(activeCollection!!)
            .let { f -> kotlinx.coroutines.flow.flow<List<String>?> { f.collect { emit(it) } } }
    }.collectAsState(initial = if (activeCollection == null) null else emptyList())

    val books = loadedBooks.orEmpty()
        .filter { activeBookIds == null || it.id in activeBookIds!! }
        .filter {
            query.isBlank() || it.title.contains(query, ignoreCase = true) ||
                it.author?.contains(query, ignoreCase = true) == true
        }

    Column(Modifier.fillMaxSize().background(Ivory).padding(horizontal = 28.dp, vertical = 20.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Library", style = MaterialTheme.typography.headlineMedium, color = Ink)
            Spacer(Modifier.weight(1f))
            IconButton(onClick = { gridView = !gridView }) {
                Icon(
                    if (gridView) AppIcons.BulletList else AppIcons.Grid,
                    contentDescription = if (gridView) "List view" else "Grid view",
                    tint = InkSecondary,
                )
            }
            Spacer(Modifier.width(Spacing.sm))
            AppPrimaryButton(text = "Import PDF", onClick = launchImport)
        }
        Spacer(Modifier.height(Spacing.sm))
        AppTextField(value = query, onValueChange = { query = it }, placeholder = "Search your library")
        message?.let {
            Spacer(Modifier.height(Spacing.sm))
            Text(it, style = MaterialTheme.typography.bodyMedium, color = InkSecondary)
        }
        Spacer(Modifier.height(Spacing.sm))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            item {
                FilterChip("All", activeCollection == null) { activeCollection = null }
            }
            items(collections.size) { i ->
                val c = collections[i]
                FilterChip(c.name, activeCollection == c.id) { activeCollection = c.id }
            }
            item {
                FilterChip("+ New collection", false) { showNewCollection = true }
            }
        }
        Spacer(Modifier.height(Spacing.sm))
        when {
            loadedBooks == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = TerracottaBright)
            }
            books.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    if (loadedBooks!!.isEmpty()) "Your library is empty.\nImport a PDF to get started."
                    else "No books match \"$query\".",
                    color = InkSecondary, style = MaterialTheme.typography.bodyLarge,
                )
            }
            gridView -> LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 150.dp),
                horizontalArrangement = Arrangement.spacedBy(20.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                items(books.size, key = { books[it].id }) { i ->
                    BookCard(
                        books[i], covers, onOpenBook,
                        progress = latestProgress[books[i].id],
                        onEdit = { editingBook = books[i] },
                    )
                }
            }
            else -> LazyColumn(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                items(books.size, key = { books[it].id }) { i ->
                    BookRow(
                        books[i], covers, onOpenBook,
                        progress = latestProgress[books[i].id],
                        onEdit = { editingBook = books[i] },
                    )
                }
            }
        }
    }

    editingBook?.let { book ->
        EditBookDialog(
            book = book,
            collections = collections,
            collectionRepo = collectionRepo,
            onDismiss = { editingBook = null },
            onSave = { updated, membership ->
                scope.launch {
                    bookRepo.updateBook(updated)
                    for (c in collections) {
                        val shouldHave = c.id in membership
                        if (shouldHave) collectionRepo.addBook(c.id, book.id)
                        else collectionRepo.removeBook(c.id, book.id)
                    }
                    editingBook = null
                }
            },
            onDelete = {
                scope.launch {
                    bookRepo.deleteBook(book.id)
                    editingBook = null
                }
            },
        )
    }

    if (showNewCollection) {
        NewCollectionDialog(
            onDismiss = { showNewCollection = false },
            onCreate = { name ->
                scope.launch { collectionRepo.createCollection(name) }
                showNewCollection = false
            },
        )
    }
}

@Composable
private fun FilterChip(label: String, active: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.clip(RoundedCornerShape(Corners.pill))
            .background(if (active) Terracotta else Ink.copy(alpha = 0.08f))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = Spacing.md, vertical = Spacing.sm),
    ) {
        Text(label, color = if (active) OnDark else Ink,
            style = MaterialTheme.typography.labelLarge, maxLines = 1)
    }
}

@Composable
private fun EditBookDialog(
    book: Book,
    collections: List<Collection>,
    collectionRepo: CollectionRepository,
    onDismiss: () -> Unit,
    onSave: (Book, Set<String>) -> Unit,
    onDelete: () -> Unit,
) {
    var title by remember { mutableStateOf(book.title) }
    var author by remember { mutableStateOf(book.author ?: "") }
    var description by remember { mutableStateOf(book.description ?: "") }
    var confirmingDelete by remember { mutableStateOf(false) }
    val membership = remember { mutableStateMapOf<String, Boolean>() }
    for (c in collections) {
        val ids by collectionRepo.observeCollectionBookIds(c.id).collectAsState(initial = null)
        LaunchedEffect(c.id, ids) {
            if (ids != null && c.id !in membership) membership[c.id] = book.id in ids!!
        }
    }

    if (confirmingDelete) {
        AlertDialog(
            onDismissRequest = { confirmingDelete = false },
            title = { Text("Delete this book?", style = MaterialTheme.typography.titleLarge) },
            text = { Text("\"${book.title}\" and its highlights and notes will be removed from all your synced devices.") },
            confirmButton = {
                TextButton(onClick = { confirmingDelete = false; onDelete() }) {
                    Text("Delete", color = Terracotta)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmingDelete = false }) { Text("Cancel") }
            },
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit book", style = MaterialTheme.typography.titleLarge) },
        text = {
            Column {
                AppTextField(value = title, onValueChange = { title = it }, placeholder = "Title")
                Spacer(Modifier.height(Spacing.sm))
                AppTextField(value = author, onValueChange = { author = it }, placeholder = "Author")
                Spacer(Modifier.height(Spacing.sm))
                AppTextField(
                    value = description, onValueChange = { description = it },
                    placeholder = "Description", singleLine = false,
                )
                if (collections.isNotEmpty()) {
                    Spacer(Modifier.height(Spacing.md))
                    Text("Collections", style = MaterialTheme.typography.labelLarge, color = Ink)
                    for (c in collections) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                                .clickable(role = Role.Button) { membership[c.id] = membership[c.id] != true },
                        ) {
                            Checkbox(
                                checked = membership[c.id] == true,
                                onCheckedChange = { membership[c.id] = it == true },
                            )
                            Text(c.name, color = Ink, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
                Spacer(Modifier.height(Spacing.sm))
                Text(
                    "Delete book", color = Terracotta,
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.clip(RoundedCornerShape(6.dp))
                        .clickable(role = Role.Button) { confirmingDelete = true }.padding(vertical = Spacing.sm),
                )
            }
        },
        confirmButton = {
            AppPrimaryButton(text = "Save", onClick = {
                if (title.isNotBlank()) {
                    onSave(
                        book.copy(
                            title = title.trim(),
                            author = author.trim().ifBlank { null },
                            description = description.trim().ifBlank { null },
                            updatedAt = Clock.System.now(),
                        ),
                        membership.filterValues { it }.keys,
                    )
                }
            })
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel", color = InkSecondary) }
        },
    )
}

@Composable
private fun NewCollectionDialog(onDismiss: () -> Unit, onCreate: (String) -> Unit) {
    var name by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New collection", style = MaterialTheme.typography.titleLarge) },
        text = {
            AppTextField(value = name, onValueChange = { name = it }, placeholder = "Name")
        },
        confirmButton = {
            AppPrimaryButton(text = "Create", onClick = { if (name.isNotBlank()) onCreate(name) })
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel", color = InkSecondary) }
        },
    )
}

/** Load (or render and cache) the cover thumbnail for a book (PW-051). */
@Composable
private fun rememberCover(book: Book, covers: MutableMap<String, ImageBitmap?>): ImageBitmap? {
    LaunchedEffect(book.id) {
        if (covers.containsKey(book.id)) return@LaunchedEffect
        covers[book.id] = runCatching {
            withContext(Dispatchers.Default) {
                val cached = CoverStore.load(book.id)
                val png = cached ?: run {
                    val doc = platformPdfEngine().open(PdfSource.LocalFile(book.fileId))
                    try {
                        doc.renderPagePng(0, 0.35f)
                    } finally {
                        doc.close()
                    }
                }
                if (cached == null) runCatching { CoverStore.save(book.id, png) }
                decodeImageBitmap(png)
            }
        }.getOrNull()
    }
    return covers[book.id]
}

@Composable
private fun BookCard(
    book: Book,
    covers: MutableMap<String, ImageBitmap?>,
    onOpenBook: (String) -> Unit,
    progress: ReadingProgress? = null,
    onEdit: () -> Unit,
) {
    val cover = rememberCover(book, covers)
    Column(Modifier.clip(RoundedCornerShape(8.dp)).clickable(role = Role.Button) { onOpenBook(book.id) }) {
        Box {
            CoverImage(book, cover, Modifier.width(110.dp).height(160.dp))
            IconButton(
                onClick = onEdit,
                modifier = Modifier.align(Alignment.TopEnd).size(28.dp)
                    .background(Ivory.copy(alpha = 0.85f), RoundedCornerShape(14.dp)),
            ) {
                Icon(AppIcons.MoreVert, contentDescription = "Edit", tint = Ink, modifier = Modifier.size(16.dp))
            }
        }
        Spacer(Modifier.height(Spacing.sm))
        Text(book.title, style = MaterialTheme.typography.labelLarge, color = Ink,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(book.author ?: "", style = MaterialTheme.typography.labelMedium, color = InkSecondary,
            maxLines = 1)
        ReadingProgressLine(book, progress)
    }
}

/** "Page 12 of 240", or just the page when the page count is unknown. */
@Composable
private fun ReadingProgressLine(book: Book, progress: ReadingProgress?) {
    if (progress != null) {
        val total = book.totalPages?.takeIf { it > 0 }
        val page = if (total != null) (progress.pageIndex + 1).coerceIn(1, total) else progress.pageIndex + 1
        val label = if (total != null) {
            "Page " + page + " of " + total + ", " + ((page.toFloat() / total) * 100).toInt() + "%"
        } else {
            "Reading, page " + page
        }
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            color = Terracotta,
            maxLines = 1,
        )
    } else {
        Text(
            book.totalPages?.let { "$it pages" } ?: "",
            style = MaterialTheme.typography.labelMedium, color = InkSecondary,
        )
    }
}

@Composable
private fun BookRow(
    book: Book,
    covers: MutableMap<String, ImageBitmap?>,
    onOpenBook: (String) -> Unit,
    progress: ReadingProgress? = null,
    onEdit: () -> Unit,
) {
    val cover = rememberCover(book, covers)
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(Corners.card))
            .clickable(role = Role.Button) { onOpenBook(book.id) }.padding(Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CoverImage(book, cover, Modifier.width(44.dp).height(64.dp))
        Spacer(Modifier.width(Spacing.md))
        Column(Modifier.weight(1f)) {
            Text(book.title, style = MaterialTheme.typography.titleMedium, color = Ink, maxLines = 1)
            Text(book.author ?: "", style = MaterialTheme.typography.bodyMedium, color = InkSecondary,
                maxLines = 1)
            ReadingProgressLine(book, progress)
        }
        IconButton(onClick = onEdit) {
            Icon(AppIcons.MoreVert, contentDescription = "Edit", tint = InkSecondary)
        }
        Icon(AppIcons.ChevronRight, contentDescription = null, tint = InkSecondary)
    }
}

@Composable
private fun CoverImage(book: Book, cover: ImageBitmap?, modifier: Modifier) {
    if (cover != null) {
        Image(
            bitmap = cover, contentDescription = "Cover of ${book.title}",
            modifier = modifier.clip(RoundedCornerShape(6.dp)),
            contentScale = ContentScale.Crop,
        )
    } else {
        PlaceholderCover(book, modifier)
    }
}

/** Fallback cover when the PDF has no renderable first page (PW-051 fallback). */
@Composable
private fun PlaceholderCover(book: Book, modifier: Modifier) {
    val palette = listOf(
        Color(0xFF3E5C43), Color(0xFFE8A13C), Color(0xFF8FA98F), Color(0xFF1B1B22),
        Color(0xFFB4552D), Color(0xFF9FD4D9), Color(0xFFD97B29), Color(0xFFEDE48F),
    )
    val color = palette[abs(book.title.hashCode()) % palette.size]
    Box(modifier.clip(RoundedCornerShape(6.dp)).background(color), contentAlignment = Alignment.Center) {
        Text(book.title.take(1), style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold, color = OnDark.copy(alpha = 0.85f))
    }
}
