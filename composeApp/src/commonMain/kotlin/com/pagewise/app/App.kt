package com.pagewise.app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.pagewise.app.di.appModule
import com.pagewise.app.library.LibraryScreen
import com.pagewise.app.navigation.Destination
import com.pagewise.app.theme.*
import org.koin.compose.KoinApplication

/**
 * App shell: dark icon rail + content, matched to Mark's reference design.
 * Library is the only fleshed-out destination so far (PW-015 with sample data);
 * Reader/Notebook/Settings are placeholders until M3/M4.
 */
@Composable
fun App() {
    KoinApplication(application = { modules(appModule) }) {
        PagewiseTheme {
            var current by remember { mutableStateOf(Destination.Library) }
            Row(Modifier.fillMaxSize()) {
                Rail(current, onNavigate = { current = it })
                Box(Modifier.fillMaxSize().background(Ivory)) {
                    when (current) {
                        Destination.Library -> LibraryScreen()
                        Destination.Reader -> Placeholder("Open a book to start reading.")
                        Destination.Notebook -> Placeholder("Your highlights and notes will live here.")
                        Destination.Settings -> Placeholder("Settings")
                    }
                }
            }
        }
    }
}

@Composable
private fun Placeholder(text: String) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(text, color = InkSecondary)
    }
}

@Composable
private fun Rail(current: Destination, onNavigate: (Destination) -> Unit) {
    Column(
        Modifier.fillMaxHeight().width(64.dp).background(RailDark).padding(vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.size(34.dp).clip(RoundedCornerShape(10.dp)).background(Terracotta),
            contentAlignment = Alignment.Center,
        ) { Text("P", color = OnDark, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold) }
        Spacer(Modifier.height(26.dp))
        val items: List<Triple<Destination, ImageVector, String>> = listOf(
            Triple(Destination.Library, Icons.Default.Home, "Library"),
            Triple(Destination.Reader, Icons.Default.Star, "Reader"),
            Triple(Destination.Notebook, Icons.Default.Edit, "Notebook"),
            Triple(Destination.Settings, Icons.Default.Settings, "Settings"),
        )
        items.forEach { (dest, icon, label) ->
            IconButton(onClick = { onNavigate(dest) }) {
                Icon(icon, contentDescription = label,
                    tint = if (dest == current) TerracottaBright else OnDarkSecondary)
            }
            Spacer(Modifier.height(10.dp))
        }
    }
}
