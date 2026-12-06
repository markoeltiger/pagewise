package com.pagewise.app.library

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pagewise.app.decodeImageBitmap
import com.pagewise.app.theme.*
import com.pagewise.app.ui.AppIcons
import com.pagewise.core.model.Book
import com.pagewise.core.usecase.GetLibrary
import com.pagewise.pdf.PdfSource
import com.pagewise.pdf.platformPdfEngine
import kotlinx.coroutines.Dispatchers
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
    val loadedBooks by getLibrary().collectAsState(initial = null)
    var query by remember { mutableStateOf("") }
    var gridView by remember { mutableStateOf(true) }
    var message by remember { mutableStateOf<String?>(null) }
    val launchImport = rememberPdfImport { title -> message = "Imported \"$title\"" }
    val covers = remember { mutableStateMapOf<String, ImageBitmap?>() }

    val books = loadedBooks.orEmpty().filter {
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
        Spacer(Modifier.height(Spacing.md))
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
                    BookCard(books[i], covers, onOpenBook)
                }
            }
            else -> LazyColumn(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                items(books.size, key = { books[it].id }) { i ->
                    BookRow(books[i], covers, onOpenBook)
                }
            }
        }
    }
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
private fun BookCard(book: Book, covers: MutableMap<String, ImageBitmap?>, onOpenBook: (String) -> Unit) {
    val cover = rememberCover(book, covers)
    Column(Modifier.clip(RoundedCornerShape(8.dp)).clickable { onOpenBook(book.id) }) {
        CoverImage(book, cover, Modifier.width(110.dp).height(160.dp))
        Spacer(Modifier.height(Spacing.sm))
        Text(book.title, style = MaterialTheme.typography.labelLarge, color = Ink,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(book.author ?: "", style = MaterialTheme.typography.labelMedium, color = InkSecondary,
            maxLines = 1)
        Text(book.totalPages?.let { "$it pages" } ?: "",
            style = MaterialTheme.typography.labelMedium, color = InkSecondary)
    }
}

@Composable
private fun BookRow(book: Book, covers: MutableMap<String, ImageBitmap?>, onOpenBook: (String) -> Unit) {
    val cover = rememberCover(book, covers)
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(Corners.card))
            .clickable { onOpenBook(book.id) }.padding(Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CoverImage(book, cover, Modifier.width(44.dp).height(64.dp))
        Spacer(Modifier.width(Spacing.md))
        Column(Modifier.weight(1f)) {
            Text(book.title, style = MaterialTheme.typography.titleMedium, color = Ink, maxLines = 1)
            Text(book.author ?: "", style = MaterialTheme.typography.bodyMedium, color = InkSecondary,
                maxLines = 1)
        }
        Text(book.totalPages?.let { "$it pages" } ?: "",
            style = MaterialTheme.typography.labelMedium, color = InkSecondary)
        Spacer(Modifier.width(Spacing.sm))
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
