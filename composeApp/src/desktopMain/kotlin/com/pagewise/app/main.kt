package com.pagewise.app

import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.pagewise.data.DesktopBookImport
import com.pagewise.data.RoomBookRepository
import com.pagewise.database.createDatabase
import kotlinx.coroutines.runBlocking

/**
 * CI/dev hook: -Dpagewise.seedPdf=/path/to.pdf imports the PDF before launch and
 * opens the reader on it, so automated screenshots can verify the reader end to end.
 */
fun main() {
    var openBookId: String? = null
    (System.getProperty("pagewise.seedPdf") ?: System.getenv("PAGEWISE_SEED_PDF"))?.let { path ->
        runBlocking {
            val db = createDatabase()
            try {
                val importer = DesktopBookImport(RoomBookRepository(db))
                openBookId = importer.import(path).book.id
            } finally {
                db.close()
            }
        }
    }
    application {
        Window(
            onCloseRequest = ::exitApplication,
            title = "Pagewise",
            state = rememberWindowState(size = DpSize(1280.dp, 800.dp)),
        ) {
            App(initialBookId = openBookId)
        }
    }
}
