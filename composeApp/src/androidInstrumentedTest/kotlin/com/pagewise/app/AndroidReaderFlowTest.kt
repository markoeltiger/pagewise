package com.pagewise.app

import android.app.Instrumentation
import android.os.SystemClock
import android.view.MotionEvent
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import com.pagewise.app.di.initPagewiseAndroid
import com.pagewise.database.BookEntity
import com.pagewise.database.ReadingProgressEntity
import com.pagewise.database.createDatabase
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The Android pass that CI never had (PW-063).
 *
 * These drive the real app on an emulator with real touch events, covering the three
 * things that were built on the shared code path but only ever clicked on the web:
 * hiding the chrome and getting it back, selecting text and moving a selection handle,
 * and reopening a book where it was left.
 */
@RunWith(AndroidJUnit4::class)
class AndroidReaderFlowTest {

    private val instrumentation: Instrumentation
        get() = InstrumentationRegistry.getInstrumentation()

    private lateinit var device: UiDevice

    @Before
    fun setUp() {
        device = UiDevice.getInstance(instrumentation)
        // PDFBox on Android reads its font metrics out of the APK's assets, so it needs the
        // context before it can build a font. The app does this on its own read path; the test
        // writes its seed book before the app starts, so it has to do it too.
        PDFBoxResourceLoader.init(instrumentation.targetContext)
        initPagewiseAndroid(instrumentation.targetContext)
    }

    @Test
    fun sidebarHidesAndComesBack() {
        ActivityScenario.launch(MainActivity::class.java).use {
            val hide = device.wait(Until.findObject(By.desc("Hide sidebar")), TIMEOUT_MS)
            assertNotNull("the sidebar never appeared, so hiding it cannot be tested", hide)
            hide.click()

            val show = device.wait(Until.findObject(By.desc("Show sidebar")), TIMEOUT_MS)
            assertNotNull("hiding the sidebar left no visible way back", show)
            show.click()

            val hideAgain = device.wait(Until.findObject(By.desc("Hide sidebar")), TIMEOUT_MS)
            assertNotNull("the sidebar did not come back after tapping the handle", hideAgain)
        }
    }

    @Test
    fun reopeningABookLandsOnTheLastPageReadElsewhere() {
        seedBook(progressOnAnotherDevice = 2)
        ActivityScenario.launch(MainActivity::class.java).use {
            openSeededBook()
            val counter = device.wait(Until.findObject(By.text("3 / 3")), READER_TIMEOUT_MS)
            assertNotNull(
                "the book did not resume at the position another device left it on (page 3 of 3)",
                counter,
            )
        }
    }

    @Test
    fun selectingTextShowsTheColourBarAndADraggedHandleResizesIt() {
        seedBook(progressOnAnotherDevice = 0)
        ActivityScenario.launch(MainActivity::class.java).use {
            openSeededBook()
            assertNotNull(
                "the reader never drew its toolbar",
                device.wait(Until.findObject(By.desc("Zoom in")), READER_TIMEOUT_MS),
            )

            // Long press on the page, then drag down over the text block.
            val width = device.displayWidth
            val height = device.displayHeight
            longPressDrag(width / 2, (height * 0.32f).toInt(), width / 2, (height * 0.72f).toInt())

            assertNotNull(
                "selecting text did not show the colour bar",
                device.wait(Until.findObject(By.text("Cancel")), TIMEOUT_MS),
            )
            val selectedLines = selectedLineCount()
            assertNotNull("the selection did not report how much it covered", selectedLines)
            assertTrue("the selection was empty", (selectedLines ?: 0) > 0)

            // Drag the top handle down; the selection must shrink rather than disappear.
            longPressDrag(width / 10, (height * 0.32f).toInt(), width / 10, (height * 0.52f).toInt())
            val afterDrag = selectedLineCount()
            assertNotNull("dragging the handle lost the selection entirely", afterDrag)
            assertTrue(
                "dragging the top handle down did not shrink the selection ($selectedLines -> $afterDrag)",
                (afterDrag ?: 0) < (selectedLines ?: 0),
            )
        }
    }

    // --- helpers -------------------------------------------------------------------

    private fun openSeededBook() {
        val card = device.wait(Until.findObject(By.text(SEEDED_TITLE)), TIMEOUT_MS)
        assertNotNull("the seeded book never appeared in the library", card)
        card.click()
    }

    private fun selectedLineCount(): Int? {
        val node = device.wait(Until.findObject(By.descStartsWith("Selected ")), TIMEOUT_MS) ?: return null
        return Regex("Selected (\\d+) line").find(node.contentDescription ?: "")?.groupValues?.get(1)?.toIntOrNull()
    }

    /**
     * A press, a hold long enough to pass Compose's long-press threshold, then a slow drag.
     * A plain swipe is too fast: Compose reads it as a fling, not a selection.
     */
    private fun longPressDrag(fromX: Int, fromY: Int, toX: Int, toY: Int) {
        val downTime = SystemClock.uptimeMillis()
        sendEvent(MotionEvent.ACTION_DOWN, fromX, fromY, downTime)
        SystemClock.sleep(700)
        val steps = 14
        var time = downTime + 700
        for (i in 1..steps) {
            time += 24
            val x = fromX + (toX - fromX) * i / steps
            val y = fromY + (toY - fromY) * i / steps
            sendEvent(MotionEvent.ACTION_MOVE, x, y, time)
            SystemClock.sleep(24)
        }
        sendEvent(MotionEvent.ACTION_UP, toX, toY, time + 24)
        SystemClock.sleep(400)
    }

    private fun sendEvent(action: Int, x: Int, y: Int, time: Long) {
        val event = MotionEvent.obtain(time, time, action, x.toFloat(), y.toFloat(), 0)
        try {
            instrumentation.sendPointerSync(event)
        } finally {
            event.recycle()
        }
    }

    /**
     * Puts a three page book on the device whose reading position was left on page 3 by
     * another device, so the resume path has something real to resume from.
     */
    private fun seedBook(progressOnAnotherDevice: Int) {
        val booksDir = File(instrumentation.targetContext.filesDir, "books").apply { mkdirs() }
        val pdf = File(booksDir, "instrumented-book.pdf")
        writeThreePagePdf(pdf)

        val db = createDatabase()
        val now = System.currentTimeMillis()
        runBlocking {
            db.bookDao().upsert(
                BookEntity(
                    id = SEEDED_ID,
                    title = SEEDED_TITLE,
                    author = "Instrumented",
                    description = null,
                    filePath = pdf.absolutePath,
                    fileHash = "instrumented",
                    totalPages = 3,
                    readingStatus = "READING",
                    createdAtEpochMs = now,
                    updatedAtEpochMs = now,
                ),
            )
            db.readingProgressDao().upsert(
                ReadingProgressEntity(
                    bookId = SEEDED_ID,
                    deviceId = "another-device",
                    pageIndex = progressOnAnotherDevice,
                    scrollOffset = 0f,
                    zoomScale = 1f,
                    updatedAtEpochMs = now,
                ),
            )
        }
    }

    /** Six lines of text on a landscape page, so a selection has something to cover. */
    private fun writeThreePagePdf(file: File) {
        PDDocument().use { doc ->
            repeat(3) { pageIndex ->
                val page = PDPage(PDRectangle(PDRectangle.A4.height, PDRectangle.A4.width))
                doc.addPage(page)
                PDPageContentStream(doc, page).use { stream ->
                    stream.beginText()
                    stream.setFont(PDType1Font.HELVETICA, 18f)
                    stream.newLineAtOffset(72f, 420f)
                    for (line in 1..6) {
                        stream.showText("Instrumented page ${pageIndex + 1} line $line")
                        stream.newLineAtOffset(0f, -26f)
                    }
                    stream.endText()
                }
            }
            doc.save(file)
        }
    }

    private companion object {
        const val TIMEOUT_MS = 15_000L
        const val READER_TIMEOUT_MS = 25_000L
        const val SEEDED_ID = "instrumented-book"
        const val SEEDED_TITLE = "Instrumented book"
    }
}
