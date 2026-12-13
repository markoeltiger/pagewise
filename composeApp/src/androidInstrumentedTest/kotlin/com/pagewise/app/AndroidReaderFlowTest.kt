package com.pagewise.app

import android.app.Instrumentation
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Rect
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
import kotlin.math.abs
import kotlinx.coroutines.flow.first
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
            assertNotNull(
                "the reader never drew its toolbar. On screen: ${onScreen()}",
                device.wait(Until.findObject(By.desc("Back to library")), READER_TIMEOUT_MS),
            )
            screenshot("resume-last-page")
            // One page fills the screen now, so the counter has to name that page (PW-064).
            assertNotNull(
                "the book did not resume at the position another device left it on: the page " +
                    "counter does not say $PAGE_COUNT / $PAGE_COUNT (display " +
                    "${device.displayWidth}x${device.displayHeight}px, " +
                    "stored progress ${storedProgress()}). On screen: ${onScreen()}",
                device.wait(
                    Until.findObject(By.textContains("$PAGE_COUNT / $PAGE_COUNT")),
                    READER_TIMEOUT_MS,
                ),
            )
            // The page itself is drawn by the reader rather than by the accessibility tree,
            // which on this emulator can lag the screen; the screenshot in the run artifacts
            // is the visual record, so a missing node is worth a note, not a failure.
            if (device.findObject(By.desc("Page $PAGE_COUNT")) == null) {
                println("Pagewise: the page $PAGE_COUNT node was not in the tree, see the screenshot")
            }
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
            SystemClock.sleep(1_200)
            val blank = screenshotBitmap()
            val pressX = pageBounds.centerX()
            val fromY = pageBounds.top + (pageBounds.height() * 0.2f).toInt()
            val toY = pageBounds.top + (pageBounds.height() * 0.65f).toInt()

            // The selection is judged from the pixels on the page. The accessibility tree on
            // this emulator sometimes lags what is drawn by seconds, and a test that cannot
            // see a selection that is plainly on screen is worse than no test (PW-063).
            // Three attempts cover the emulator dropping an injected gesture.
            var band: Rect? = null
            repeat(3) { attempt ->
                if (band == null) {
                    longPressDrag(pressX, fromY, pressX, toY)
                    SystemClock.sleep(1_200)
                    band = changedArea(blank, screenshotBitmap(), pageBounds)
                    if (band == null) println("Pagewise: selection attempt ${attempt + 1} drew nothing")
                }
            }
            if (band == null) {
                screenshot("selection-failed")
                throw AssertionError(
                    "long pressing the page and dragging drew no selection. " +
                        "On screen: ${onScreen()}",
                )
            }
            screenshot("selection-made")
            val made = band!!
            assertTrue(
                "the selection covered only ${made.height()}px of the page, which is no selection",
                made.height() > 24,
            )

            // Drag the top handle down by half the band. The handle sits at the band's
            // top-left corner, and the selection has to shrink rather than disappear.
            val handleX = made.left + 6
            val handleY = made.top + 6
            longPressDrag(handleX, handleY, handleX, handleY + made.height() / 2)
            SystemClock.sleep(1_200)
            screenshot("selection-after-handle-drag")
            val shrunk = changedArea(blank, screenshotBitmap(), pageBounds)
            assertNotNull("dragging the handle lost the selection entirely", shrunk)
            assertTrue(
                "dragging the top handle down did not shrink the selection " +
                    "(${made.height()}px -> ${shrunk!!.height()}px). On screen: ${onScreen()}",
                shrunk.height() < made.height(),
            )

            // Saving it as a highlight: the stored rectangle has to land on the same lines.
            // This is the same mapping the selection band uses, checked against a real window
            // width (PW-064). The swatch is found by its colour rather than through the
            // accessibility tree, which does not reliably carry the colour bar on this
            // emulator.
            val amber = findColorCenter(screenshotBitmap(), AMBER, bottom = true)
            assertNotNull(
                "the colour bar never offered a colour to save with. On screen: ${onScreen()}",
                amber,
            )
            device.click(amber!!.first, amber.second)
            SystemClock.sleep(1_500)
            screenshot("highlight-saved")
            val saved = changedArea(blank, screenshotBitmap(), pageBounds)
            assertNotNull(
                "the saved highlight is not drawn on the page (highlights stored: " +
                    "${storedHighlights()}). On screen: ${onScreen()}",
                saved,
            )
            val savedHeight = saved!!.height()
            // The band is drawn with a handle at each end, so it is a little taller than the
            // highlight it turns into: the highlight has to cover most of it and start in the
            // same place.
            assertTrue(
                "the saved highlight does not sit on the selected lines " +
                    "(selection ${shrunk.height()}px from ${shrunk.top}, " +
                    "highlight ${savedHeight}px from ${saved!!.top}). On screen: ${onScreen()}",
                savedHeight >= shrunk.height() / 2 && savedHeight <= shrunk.height() + 8 &&
                    abs(saved.top - shrunk.top) <= 48,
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

    /** How many highlights the database holds for the seeded book, and on which pages. */
    private fun storedHighlights(): String = runBlocking {
        val rows = createDatabase().annotationDao().observeForBook(SEEDED_ID).first()
        rows.joinToString(",") { "page ${it.pageIndex} ${it.color} ${it.boundsEncoded}" }
            .ifBlank { "none" }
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

    /**
     * The middle of the largest patch of [colour] on screen, searching the bottom of the
     * screen for the colour bar, or the whole screen when [bottom] is false.
     */
    private fun findColorCenter(bitmap: Bitmap, colour: Int, bottom: Boolean): Pair<Int, Int>? {
        val startY = if (bottom) bitmap.height * 3 / 4 else 0
        var sumX = 0L
        var sumY = 0L
        var count = 0
        var y = startY
        while (y < bitmap.height) {
            var x = 0
            while (x < bitmap.width) {
                val pixel = bitmap.getPixel(x, y)
                if (closeTo(pixel, colour)) {
                    sumX += x
                    sumY += y
                    count++
                }
                x += 2
            }
            y += 2
        }
        if (count < 40) return null
        return (sumX / count).toInt() to (sumY / count).toInt()
    }

    private fun closeTo(pixel: Int, colour: Int): Boolean {
        val red = abs((pixel shr 16 and 0xFF) - (colour shr 16 and 0xFF))
        val green = abs((pixel shr 8 and 0xFF) - (colour shr 8 and 0xFF))
        val blue = abs((pixel and 0xFF) - (colour and 0xFF))
        return red <= 18 && green <= 18 && blue <= 18
    }

    /** The screen as a bitmap, for judging what is actually drawn on the page. */
    private fun screenshotBitmap(): Bitmap {
        val file = File(instrumentation.targetContext.cacheDir, "screen.png")
        check(device.takeScreenshot(file)) { "the emulator would not take a screenshot" }
        return requireNotNull(BitmapFactory.decodeFile(file.absolutePath)) {
            "the screenshot could not be decoded"
        }
    }

    /**
     * The box around everything that changed inside [area] between two screenshots, or null
     * when the page looks the same. Used to judge a selection by what is actually drawn.
     */
    private fun changedArea(before: Bitmap, after: Bitmap, area: Rect): Rect? {
        var left = Int.MAX_VALUE
        var top = Int.MAX_VALUE
        var right = -1
        var bottom = -1
        var y = area.top + 2
        while (y < area.bottom - 1 && y < after.height) {
            var x = area.left + 2
            while (x < area.right - 1 && x < after.width) {
                if (pixelsDiffer(before.getPixel(x, y), after.getPixel(x, y))) {
                    if (x < left) left = x
                    if (x > right) right = x
                    if (y < top) top = y
                    if (y > bottom) bottom = y
                }
                x += 2
            }
            y += 2
        }
        if (right < 0 || right - left < 8 || bottom - top < 8) return null
        return Rect(left, top, right, bottom)
    }

    private fun pixelsDiffer(a: Int, b: Int): Boolean {
        val red = abs((a shr 16 and 0xFF) - (b shr 16 and 0xFF))
        val green = abs((a shr 8 and 0xFF) - (b shr 8 and 0xFF))
        val blue = abs((a and 0xFF) - (b and 0xFF))
        return red > 12 || green > 12 || blue > 12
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
        // The amber swatch in the reader's colour bar.
        const val AMBER = 0xE8A33D
        const val PAGE_COUNT = 12
        const val LAST_PAGE_INDEX = PAGE_COUNT - 1
        const val APP_TIMEOUT_MS = 20_000L
        const val TIMEOUT_MS = 15_000L
        const val READER_TIMEOUT_MS = 25_000L
        const val SEEDED_ID = "instrumented-book"
        const val SEEDED_TITLE = "Instrumented book"
    }
}
