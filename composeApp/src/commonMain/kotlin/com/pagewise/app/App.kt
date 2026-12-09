package com.pagewise.app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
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
import com.pagewise.app.di.platformModule
import com.pagewise.app.library.LibraryScreen
import com.pagewise.app.notebook.NotebookScreen
import com.pagewise.app.reader.ReaderScreen
import com.pagewise.app.settings.SettingsScreen
import com.pagewise.app.navigation.Destination
import com.pagewise.app.theme.*
import com.pagewise.app.ui.AppIcons
import com.pagewise.sync.PostSyncTask
import com.pagewise.sync.SyncEngine
import com.pagewise.sync.auth.AuthApi
import org.koin.compose.KoinApplication
import org.koin.compose.koinInject

/**
 * App shell: dark icon rail + content, matched to Mark's reference design.
 * Destinations: Library, Reader (opened from a book), Notebook, Settings.
 */
@Composable
fun App(initialBookId: String? = null) {
    KoinApplication(application = { modules(appModule, platformModule) }) {
        PagewiseTheme {
            // Restore a persisted sync session once per launch (PW-033).
            LaunchedEffect(Unit) { StartupTiming.report("shell composed") }
            val auth = koinInject<AuthApi>()
            val syncEngine = koinInject<SyncEngine>()
            val koin = org.koin.compose.getKoin()
            LaunchedEffect(Unit) {
                auth.restoreSession()
                syncEngine.retryParked()
                syncEngine.syncNow()
                // Storage reconciliation (PW-035): Room-based on desktop/Android,
                // IndexedDB-based on web.
                runCatching { koin.get<PostSyncTask>() }.getOrNull()?.trigger()
                // Keep syncing: local writes only enqueue to the outbox, so flush and
                // pull on a short cadence while a session exists.
                while (true) {
                    kotlinx.coroutines.delay(10_000)
                    if (auth.currentSession != null) {
                        runCatching { syncEngine.syncNow() }
                        runCatching { koin.get<PostSyncTask>() }.getOrNull()?.trigger()
                    }
                }
            }
            var current by remember {
                mutableStateOf(if (initialBookId != null) Destination.Reader else Destination.Library)
            }
            var openBookId by remember { mutableStateOf(initialBookId) }
            // Android system back: reader -> library, other tabs -> library.
            PlatformBackHandler(enabled = current != Destination.Library) {
                current = Destination.Library
                openBookId = null
            }
            Row(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
                Rail(current, onNavigate = { current = it })
                Box(Modifier.fillMaxSize().background(Ivory)) {
                    when {
                        current == Destination.Reader && openBookId != null ->
                            ReaderScreen(openBookId!!, onClose = {
                                current = Destination.Library
                                openBookId = null
                            })
                        current == Destination.Library ->
                            LibraryScreen(onOpenBook = { id ->
                                openBookId = id
                                current = Destination.Reader
                            })
                        current == Destination.Notebook ->
                            NotebookScreen(onOpenBook = { id ->
                                openBookId = id
                                current = Destination.Reader
                            })
                        current == Destination.Settings -> SettingsScreen()
                        else -> Placeholder("Open a book to start reading.")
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
            Triple(Destination.Library, AppIcons.Home, "Library"),
            Triple(Destination.Reader, AppIcons.Star, "Reader"),
            Triple(Destination.Notebook, AppIcons.Edit, "Notebook"),
            Triple(Destination.Settings, AppIcons.Tune, "Settings"),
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
