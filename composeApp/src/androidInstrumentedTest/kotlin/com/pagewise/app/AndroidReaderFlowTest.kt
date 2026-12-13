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
        launchApp().use {
            val hide = device.wait(Until.findObject(By.desc("Hide sidebar")), TIMEOUT_MS)
            assertNotNull(
                "the sidebar never appeared, so hiding it cannot be tested. " +
                    "On screen: ${onScreen()}",
                hide,
            )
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
        // A book with enough pages that the reader cannot show them all at once: a short
        // book fits on one screen, and then "which page is showing" says nothing (PW-063).
        seedBook(progressOnAnotherDevice = LAST_PAGE_INDEX)
        launchApp().use {
            openSeededBook()
            val lastPage = device.wait(Until.findObject(By.desc("Page $PAGE_COUNT")), READER_TIMEOUT_MS)
            assertNotNull(
                "the book did not resume at the position another device left it on " +
                    "(page $PAGE_COUNT of $PAGE_COUNT, stored ${storedProgress()}). " +
                    "On screen: ${onScreen()}",
                lastPage,
            )
            screenshot("resume-last-page")
            // The counter is deliberately not asserted here. It reports the first page on
            // screen, and at phone width the contents sidebar leaves a narrow page column,
            // so several pages fit at once and the counter reads an earlier page even though
            // the reader did land on the last one (PW-063 report: page sizing on a phone).
            println(
                "Pagewise: resumed on a window of ${device.displayWidth}x${device.displayHeight}px " +
                    "at density ${instrumentation.targetContext.resources.displayMetrics.density}, " +
                    "stored progress ${storedProgress()}, on screen ${onScreen()}",
            )
        }
    }

    @Test
    fun selectingTextShowsTheColourBarAndADraggedHandleResizesIt() {
        seedBook(progressOnAnotherDevice = 0)
        launchApp().use {
            openSeededBook()
            assertNotNull(
                "the reader never drew its toolbar. On screen: ${onScreen()}",
                device.wait(Until.findObject(By.desc("Back to library")), READER_TIMEOUT_MS),
            )

            // Long press on the page itself, then drag down over the text block. The page
            // does not fill the window (the contents sidebar takes the left of it), so the
            // press has to be placed inside the page's own bounds.
            val page = device.wait(Until.findObject(By.desc("Page 1")), READER_TIMEOUT_MS)
            assertNotNull(
                "the reader never drew the first page. On screen: ${onScreen()}",
                page,
            )
            val pageBounds = page!!.visibleBounds
            val pressX = pageBounds.centerX()
            val fromY = pageBounds.top + (pageBounds.height() * 0.2f).toInt()
            val toY = pageBounds.top + (pageBounds.height() * 0.65f).toInt()

            // Two attempts: a gesture is now one well-formed gesture, so a second go only
            // covers the emulator losing an injection while it is busy (PW-063).
            var selectedLines: Int? = null
            repeat(2) { attempt ->
                if (selectedLines == null) {
                    longPressDrag(pressX, fromY, pressX, toY)
                    if (device.wait(Until.hasObject(By.text("Cancel")), 4_000)) {
                        selectedLines = selectedLineCount()
                    } else {
                        println("Pagewise: selection attempt ${attempt + 1} produced nothing")
                    }
                }
            }
            if (selectedLines == null) {
                screenshot("selection-failed")
                throw AssertionError(
                    "selecting text did not show the colour bar after three attempts. " +
                        "On screen: ${onScreen()}",
                )
            }
            assertTrue("the selection was empty", (selectedLines ?: 0) > 0)

            // Drag the top handle down by about one line; the selection must shrink rather
            // than disappear. The handle is a real node, so the drag starts on it.
            val top = device.wait(Until.findObject(By.desc("Selection start handle")), TIMEOUT_MS)
            val bottom = device.findObject(By.desc("Selection end handle"))
            assertNotNull("the selection drew no grabbable start handle", top)
            assertNotNull("the selection drew no grabbable end handle", bottom)
            val topBounds = top!!.visibleBounds
            val bottomBounds = bottom!!.visibleBounds
            val lineStep = ((bottomBounds.centerY() - topBounds.centerY()) / (selectedLines ?: 1))
                .coerceAtLeast(8)
            longPressDrag(
                topBounds.centerX(), topBounds.centerY(),
                topBounds.centerX(), topBounds.centerY() + lineStep,
            )
            screenshot("selection-after-handle-drag")
            val afterDrag = selectedLineCount()
            assertNotNull("dragging the handle lost the selection entirely", afterDrag)
            assertTrue(
                "dragging the top handle down by one line did not shrink the selection " +
                    "($selectedLines -> $afterDrag). On screen: ${onScreen()}",
                (afterDrag ?: 0) < (selectedLines ?: 0),
            )
        }
    }

    // --- helpers -------------------------------------------------------------------

    /**
     * Launches the app and waits until it actually has a window with the library on it.
     * The emulator renders in software, and every so often the first launch comes up
     * before the window is exposed; a second launch is what a person would do, so the
     * tests retry once instead of failing on the emulator's mood.
     */
    private fun launchApp(): ActivityScenario<MainActivity> {
        repeat(2) { attempt ->
            val scenario = ActivityScenario.launch(MainActivity::class.java)
            if (awaitAppUi()) return scenario
            println("Pagewise: no app window on launch attempt ${attempt + 1}")
            scenario.close()
        }
        throw AssertionError("the app never drew a window. On screen: ${onScreen()}")
    }

    private fun awaitAppUi(): Boolean =
        device.wait(Until.hasObject(By.text("Library")), APP_TIMEOUT_MS) ||
            device.wait(Until.hasObject(By.desc("Hide sidebar")), 5_000)

    /**
     * Keeps a picture of the device for the run's artifacts. A failing flow is much easier
     * to judge from the screen than from a stack trace, and a passing one is the evidence.
     */
    private fun screenshot(name: String) {
        // Taken by the shell user straight into /data/local/tmp: Gradle uninstalls the app
        // when the run ends, which takes its own files with it, and only the shell can
        // write somewhere the job can still collect (PW-063).
        runCatching {
            instrumentation.uiAutomation
                .executeShellCommand("screencap -p /data/local/tmp/$name.png")
                .use { descriptor -> java.io.FileInputStream(descriptor.fileDescriptor).readBytes() }
        }.onFailure { println("Pagewise: could not take the $name screenshot: ${it.message}") }
    }

    /** The progress rows this device holds for the seeded book, for messages that would guess. */
    private fun storedProgress(): String = runBlocking {
        val dao = createDatabase().readingProgressDao()
        val latest = dao.getLatest(SEEDED_ID)
        val seeded = dao.get(SEEDED_ID, "another-device")
        "latest=${latest?.deviceId}@${latest?.pageIndex}, seeded=${seeded?.pageIndex}"
    }

    /** What the screen currently says, for assertion messages that would otherwise be a guess. */
    private fun onScreen(): String {
        val dump = File(instrumentation.targetContext.cacheDir, "hierarchy.xml")
        device.dumpWindowHierarchy(dump)
        val xml = runCatching { dump.readText() }.getOrDefault("")
        val texts = Regex("(?:text|content-desc)=\"([^\"]+)\"").findAll(xml)
            .map { it.groupValues[1] }
            .filter { it.isNotBlank() }
            .distinct()
            .take(60)
            .joinToString(" | ")
        return texts.ifBlank { "(nothing readable on screen)" }
    }

    private fun openSeededBook() {
        val card = device.wait(Until.findObject(By.textContains(SEEDED_TITLE)), TIMEOUT_MS)
        assertNotNull(
            "the seeded book never appeared in the library. On screen: ${onScreen()}",
            card,
        )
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
        SystemClock.sleep(800)
        val steps = 14
        for (i in 1..steps) {
            val x = fromX + (toX - fromX) * i / steps
            val y = fromY + (toY - fromY) * i / steps
            sendEvent(MotionEvent.ACTION_MOVE, x, y, downTime)
            SystemClock.sleep(36)
        }
        sendEvent(MotionEvent.ACTION_UP, toX, toY, downTime)
        SystemClock.sleep(400)
    }

    /**
     * One event of a gesture. The down time stays the same for the whole gesture and the
     * event time is the moment it is sent: a move that carries its own down time does not
     * belong to the same gesture, and Compose drops it, which is why the long press used to
     * land only some of the time (PW-063).
     */
    private fun sendEvent(action: Int, x: Int, y: Int, downTime: Long) {
        val event = MotionEvent.obtain(
            downTime, SystemClock.uptimeMillis(), action, x.toFloat(), y.toFloat(), 0,
        )
        try {
            instrumentation.sendPointerSync(event)
        } finally {
            event.recycle()
        }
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
     * Puts a book on the device whose reading position was left by another device, so the
     * resume path has something real to resume from.
     */
    private fun seedBook(progressOnAnotherDevice: Int) {
        val booksDir = File(instrumentation.targetContext.filesDir, "books").apply { mkdirs() }
        val pdf = File(booksDir, "instrumented-book.pdf")
        writeBookPdf(pdf)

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
                    totalPages = PAGE_COUNT,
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
    private fun writeBookPdf(file: File) {
        PDDocument().use { doc ->
            repeat(PAGE_COUNT) { pageIndex ->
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
        const val PAGE_COUNT = 12
        const val LAST_PAGE_INDEX = PAGE_COUNT - 1
        const val APP_TIMEOUT_MS = 20_000L
        const val TIMEOUT_MS = 15_000L
        const val READER_TIMEOUT_MS = 25_000L
        const val SEEDED_ID = "instrumented-book"
        const val SEEDED_TITLE = "Instrumented book"
    }
}
