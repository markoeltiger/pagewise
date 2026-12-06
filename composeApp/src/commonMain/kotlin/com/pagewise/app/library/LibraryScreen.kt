package com.pagewise.app.library

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.List
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pagewise.app.theme.*

/** PW-015 library screen, matched to Mark's reference design. Sample data until PW-014. */
@Composable
fun LibraryScreen() {
    var selectedGenre by remember { mutableStateOf("Fiction") }
    Column(Modifier.fillMaxSize().background(Ivory).padding(horizontal = 28.dp, vertical = 20.dp)) {
        ContinueReadingCard()
        Spacer(Modifier.height(22.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Library", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Ink)
            Spacer(Modifier.weight(1f))
            Icon(Icons.Default.List, contentDescription = "Sort by", tint = InkSecondary)
            Spacer(Modifier.width(4.dp))
            Text("Sort by", fontSize = 13.sp, color = InkSecondary)
            Spacer(Modifier.width(16.dp))
            Icon(Icons.Default.KeyboardArrowDown, contentDescription = "Filter", tint = InkSecondary)
        }
        Spacer(Modifier.height(12.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(genres) { genre ->
                val selected = genre == selectedGenre
                Surface(
                    onClick = { selectedGenre = genre },
                    shape = RoundedCornerShape(16.dp),
                    color = if (selected) TerracottaBright else Color.Transparent,
                ) {
                    Text(
                        genre,
                        Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                        fontSize = 13.sp,
                        color = if (selected) OnDark else InkSecondary,
                    )
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 150.dp),
            horizontalArrangement = Arrangement.spacedBy(20.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            items(libraryBooks.filter { selectedGenre == "Fiction" || it.genre == selectedGenre }.ifEmpty { libraryBooks }) {
                BookCard(it)
            }
        }
    }
}

@Composable
private fun ContinueReadingCard() {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(CarouselDark).padding(20.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Continue reading", fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = OnDark)
            Spacer(Modifier.weight(1f))
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "More", tint = OnDarkSecondary)
        }
        Spacer(Modifier.height(14.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
            items(continueReading) { book ->
                Row(Modifier.width(190.dp)) {
                    Cover(book, width = 54.dp, height = 80.dp)
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text(book.title, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = OnDark,
                            maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(book.author, fontSize = 11.sp, color = OnDarkSecondary, maxLines = 1)
                        Spacer(Modifier.height(8.dp))
                        ProgressBar(book.progressPercent / 100f, dark = true)
                        Spacer(Modifier.height(3.dp))
                        Text("${book.progressPercent}% · ${book.pagesLeft} pages left", fontSize = 10.sp, color = OnDarkSecondary)
                    }
                }
            }
        }
    }
}

@Composable
private fun BookCard(book: SampleBook) {
    Column {
        Cover(book, width = 110.dp, height = 160.dp)
        Spacer(Modifier.height(8.dp))
        Text(book.title, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = Ink,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(book.author, fontSize = 11.sp, color = InkSecondary, maxLines = 1)
        Spacer(Modifier.height(4.dp))
        ProgressBar(book.progressPercent / 100f, dark = false)
        Spacer(Modifier.height(2.dp))
        Text("${book.progressPercent}% · ${book.pagesLeft} pages left", fontSize = 10.sp, color = InkSecondary)
    }
}

@Composable
private fun Cover(book: SampleBook, width: androidx.compose.ui.unit.Dp, height: androidx.compose.ui.unit.Dp) {
    Box(
        Modifier.width(width).height(height).clip(RoundedCornerShape(6.dp)).background(book.cover),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            book.title.take(1),
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            color = OnDark.copy(alpha = 0.85f),
        )
    }
}

@Composable
private fun ProgressBar(fraction: Float, dark: Boolean) {
    Box(Modifier.fillMaxWidth().height(3.dp).clip(RoundedCornerShape(2.dp))
        .background(if (dark) OnDark.copy(alpha = 0.15f) else Ink.copy(alpha = 0.10f))) {
        Box(Modifier.fillMaxWidth(fraction.coerceIn(0f, 1f)).fillMaxHeight()
            .clip(RoundedCornerShape(2.dp)).background(TerracottaBright))
    }
}
