package com.pagewise.app.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import com.pagewise.app.ChromePrefs
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.foundation.clickable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import com.pagewise.app.theme.*
import com.pagewise.sync.SyncEngine
import com.pagewise.core.export.ExportedCollection
import com.pagewise.core.export.LibraryExport
import com.pagewise.core.export.LibraryExporter
import com.pagewise.core.repository.AnnotationRepository
import com.pagewise.core.repository.BookRepository
import com.pagewise.core.repository.BookmarkRepository
import com.pagewise.core.repository.CollectionRepository
import com.pagewise.core.repository.NoteRepository
import com.pagewise.app.notebook.exportTextFile
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.koin.compose.koinInject

/** Settings (PW-008 navigation destination). Preferences land with M3+; sync with M5. */
@Composable
fun SettingsScreen() {
    Column(
        Modifier.fillMaxSize().background(Ivory).verticalScroll(rememberScrollState())
            .padding(Spacing.lg),
    ) {
        Text("Settings", style = MaterialTheme.typography.headlineLarge, color = Ink)
        Spacer(Modifier.height(Spacing.lg))

        Section("Appearance") {
            Row2("Theme", "Follows the system; dark theme foundations are in place.")
        }
        // One flag for the whole app: hiding the sidebar also hides the reader
        // toolbar, so full-screen reading is the same switch (PW-059).
        val chromeHidden by ChromePrefs.hidden.collectAsState()
        Section("Reading") {
            Row(
                Modifier.fillMaxWidth()
                    .clickable(role = Role.Button) { ChromePrefs.toggle() }
                    .padding(vertical = Spacing.xs),
            ) {
                Text(
                    "Full-screen reading",
                    style = MaterialTheme.typography.bodyLarge,
                    color = Ink,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    if (chromeHidden) "On. Sidebar and toolbar are hidden." else "Off. Sidebar and toolbar are shown.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (chromeHidden) Terracotta else InkSecondary,
                    modifier = Modifier.weight(1.4f),
                )
            }
            Text(
                "Either way, the slim handle on the left edge brings the sidebar back, and inside a book a tap on the page brings the toolbar back.",
                style = MaterialTheme.typography.bodySmall,
                color = InkSecondary,
            )
        }
        Section("Sync") {
            val authController = koinInject<AuthController>()
            SignInCard(authController)
            Spacer(Modifier.height(Spacing.sm))
            val engine = koinInject<SyncEngine>()
            val status by engine.status.collectAsState()
            SyncStatusIndicator(status, onRetry = engine::retry)
        }
        Section("Data") {
            val scope = rememberCoroutineScope()
            val books = koinInject<BookRepository>()
            val collections = koinInject<CollectionRepository>()
            val notes = koinInject<NoteRepository>()
            val annotations = koinInject<AnnotationRepository>()
            val bookmarks = koinInject<BookmarkRepository>()
            var message by remember { mutableStateOf<String?>(null) }
            Row2("Export library", "Books, collections, notes, highlights and bookmarks as JSON. Your PDFs are not changed.")
            Spacer(Modifier.height(Spacing.sm))
            Text(
                "Export library (JSON)", color = Terracotta, style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.clickable(role = Role.Button) {
                    scope.launch(kotlinx.coroutines.Dispatchers.Default) {
                        val bookList = books.observeBooks().first()
                        val cols = collections.observeCollections().first().map {
                            ExportedCollection(it, collections.observeCollectionBookIds(it.id).first())
                        }
                        val export = LibraryExport(
                            exportedAt = kotlin.time.Clock.System.now().toString(),
                            books = bookList,
                            collections = cols,
                            notes = bookList.flatMap { notes.observeNotes(it.id).first() },
                            annotations = annotations.observeAll().first(),
                            bookmarks = bookList.flatMap { bookmarks.observeBookmarks(it.id).first() },
                        )
                        val ok = exportTextFile("pagewise-library.json", LibraryExporter.toJson(export))
                        message = if (ok) "Exported ${bookList.size} book(s)." else "Export was cancelled or is not available here."
                    }
                }.padding(vertical = Spacing.sm),
            )
            val auth = koinInject<com.pagewise.sync.auth.AuthApi>()
            val cloud = koinInject<com.pagewise.sync.CloudDataService>()
            var confirmWipe by remember { mutableStateOf(false) }
            Text(
                "Delete my cloud data", color = Terracotta, style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.clickable(role = Role.Button) { confirmWipe = true }.padding(vertical = Spacing.sm),
            )
            if (confirmWipe) {
                androidx.compose.material3.AlertDialog(
                    onDismissRequest = { confirmWipe = false },
                    title = { Text("Delete cloud data?", style = MaterialTheme.typography.titleLarge) },
                    text = { Text("This removes your synced books, files, notes, highlights and collections from the server. Data on this device stays. This cannot be undone.") },
                    confirmButton = {
                        androidx.compose.material3.TextButton(onClick = {
                            confirmWipe = false
                            scope.launch(kotlinx.coroutines.Dispatchers.Default) {
                                val owner = auth.currentSession?.user?.id
                                message = if (owner == null) "Sign in first to delete cloud data." else when (val r = cloud.deleteAll(owner)) {
                                    is com.pagewise.sync.CloudDeleteResult.Done -> "Cloud data deleted (${r.files} file(s))."
                                    is com.pagewise.sync.CloudDeleteResult.Failed -> "Could not delete: ${r.reason}"
                                }
                            }
                        }) { Text("Delete", color = Terracotta) }
                    },
                    dismissButton = {
                        androidx.compose.material3.TextButton(onClick = { confirmWipe = false }) { Text("Cancel") }
                    },
                )
            }
            message?.let { Text(it, color = InkSecondary, style = MaterialTheme.typography.bodyMedium) }
        }
        Section("About") {
            Row2("Pagewise", "v0.1.0 · AGPL-3.0 · github.com/markoeltiger/pagewise")
        }
    }
}

@Composable
private fun Section(title: String, content: @Composable ColumnScope.() -> Unit) {
    Text(title, style = MaterialTheme.typography.titleMedium, color = InkSecondary)
    Spacer(Modifier.height(Spacing.sm))
    AppCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(Spacing.md), content = content)
    }
    Spacer(Modifier.height(Spacing.md))
}

@Composable
private fun Row2(label: String, value: String) {
    Row {
        Text(label, style = MaterialTheme.typography.bodyLarge, color = Ink,
            modifier = Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.bodyMedium, color = InkSecondary,
            modifier = Modifier.weight(1.4f))
    }
}
