package com.pagewise.app

import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.pagewise.core.model.ReadingProgress
import com.pagewise.data.DesktopBookImport
import com.pagewise.data.RoomBookRepository
import com.pagewise.data.RoomReadingProgressRepository
import com.pagewise.database.createDatabase
import kotlin.time.Clock
import kotlinx.coroutines.runBlocking

/**
 * CI/dev hook: -Dpagewise.seedPdf=/path/to.pdf imports the PDF before launch and
 * opens the reader on it, so automated screenshots can verify the reader end to end.
 */
fun main() {
    StartupTiming.begin()
    var openBookId: String? = null
    (System.getProperty("pagewise.seedPdf") ?: System.getenv("PAGEWISE_SEED_PDF"))?.let { path ->
        runBlocking {
            val db = createDatabase()
            try {
                val importer = DesktopBookImport(RoomBookRepository(db))
                openBookId = importer.import(path).book.id
                // CI hook: PAGEWISE_SEED_PROGRESS=2 pre-saves a position so a
                // screenshot can verify progress restore after reopening.
                System.getenv("PAGEWISE_SEED_PROGRESS")?.toIntOrNull()?.let { page ->
                    RoomReadingProgressRepository(db).saveProgress(
                        ReadingProgress(
                            bookId = openBookId!!, deviceId = deviceId(),
                            pageIndex = page - 1, scrollOffset = 0f, zoomScale = 1f,
                            updatedAt = Clock.System.now(),
                        )
                    )
                }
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
