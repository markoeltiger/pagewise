package com.pagewise.app.library

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import com.pagewise.data.DesktopBookImport
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.compose.koinInject
import java.awt.FileDialog
import java.awt.Frame
import java.io.FilenameFilter

@Composable
actual fun rememberPdfImport(onImported: (String) -> Unit): () -> Unit {
    val importer = koinInject<DesktopBookImport>()
    val scope = rememberCoroutineScope()
    return remember(importer, onImported) {
        {
            scope.launch {
                val path = withContext(Dispatchers.IO) {
                    val dialog = FileDialog(null as Frame?, "Import PDF", FileDialog.LOAD)
                    dialog.filenameFilter = FilenameFilter { _, name -> name.endsWith(".pdf", ignoreCase = true) }
                    dialog.isVisible = true
                    val file = dialog.file
                    val dir = dialog.directory
                    if (file != null && dir != null) dir + file else null
                }
                if (path != null) {
                    val result = withContext(Dispatchers.IO) { importer.import(path) }
                    onImported(result.book.title)
                }
            }
        }
    }
}
