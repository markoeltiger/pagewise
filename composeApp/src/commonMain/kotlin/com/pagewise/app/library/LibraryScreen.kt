package com.pagewise.app.library

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pagewise.core.model.Book
import com.pagewise.core.usecase.GetLibrary
import com.pagewise.app.theme.*
import org.koin.compose.koinInject
import kotlin.math.abs

/**
 * PW-015 library screen on real data (Room via GetLibrary). Layout follows Mark's
 * reference: rail on the left, ivory canvas, book grid with covers and progress.
 * "Continue reading" and genre chips return once reading sessions and collections
 * exist (M3/PW-016). Sample data is gone.
 */
@Composable
fun LibraryScreen(onOpenBook: (String) -> Unit) {
    val getLibrary = koinInject<GetLibrary>()
    val books by getLibrary().collectAsState(initial = emptyList())
    var message by remember { mutableStateOf<String?>(null) }
    val launchImport = rememberPdfImport { title -> message = "Imported \"$title\"" }

    Column(Modifier.fillMaxSize().background(Ivory).padding(horizontal = 28.dp, vertical = 20.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Library", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Ink)
            Spacer(Modifier.weight(1f))
            Button(
                onClick = launchImport,
                colors = ButtonDefaults.buttonColors(containerColor = TerracottaBright),
                shape = RoundedCornerShape(10.dp),
            ) { Text("Import PDF") }
        }
        message?.let {
            Spacer(Modifier.height(8.dp))
            Text(it, fontSize = 12.sp, color = InkSecondary)
        }
        Spacer(Modifier.height(16.dp))
        if (books.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    "Your library is empty.\nImport a PDF to get started.",
                    color = InkSecondary, fontSize = 15.sp, lineHeight = 22.sp,
                )
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 150.dp),
                horizontalArrangement = Arrangement.spacedBy(20.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                items(books, key = { it.id }) { book -> BookCard(book, onOpenBook) }
            }
        }
    }
}

@Composable
private fun BookCard(book: Book, onOpenBook: (String) -> Unit) {
    Column(Modifier.clip(RoundedCornerShape(8.dp)).clickable { onOpenBook(book.id) }) {
        Cover(book)
        Spacer(Modifier.height(8.dp))
        Text(book.title, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = Ink,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(book.author ?: "", fontSize = 11.sp, color = InkSecondary, maxLines = 1)
        Spacer(Modifier.height(4.dp))
        Text(
            book.totalPages?.let { "$it pages" } ?: "",
            fontSize = 10.sp, color = InkSecondary,
        )
    }
}

/** Placeholder cover until cover extraction lands with the PDF engine (PW-018+). */
@Composable
private fun Cover(book: Book) {
    val palette = listOf(
        Color(0xFF3E5C43), Color(0xFFE8A13C), Color(0xFF8FA98F), Color(0xFF1B1B22),
        Color(0xFFB4552D), Color(0xFF9FD4D9), Color(0xFFD97B29), Color(0xFFEDE48F),
    )
    val color = palette[abs(book.title.hashCode()) % palette.size]
    Box(
        Modifier.width(110.dp).height(160.dp).clip(RoundedCornerShape(6.dp)).background(color),
        contentAlignment = Alignment.Center,
    ) {
        Text(book.title.take(1), fontSize = 20.sp, fontWeight = FontWeight.Bold,
            color = OnDark.copy(alpha = 0.85f))
    }
}
