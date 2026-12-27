package com.pagewise.app

import android.content.ContentValues
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.SystemClock
import android.provider.MediaStore
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import com.pagewise.app.di.initPagewiseAndroid
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import java.io.ByteArrayOutputStream
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * "Open with" (PW-065): Pagewise as a handler for PDF documents.
 *
 * These check the three things a menu entry is worth nothing without: the system actually
 * offers Pagewise for a PDF and not for other files, a document handed over by another app
 * lands in the reader with the document open, and a file the reader cannot use says so
 * instead of crashing or showing an empty screen.
 */
@RunWith(AndroidJUnit4::class)
class AndroidOpenWithTest {

    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private lateinit var device: UiDevice

    @Before
    fun setUp() {
        device = UiDevice.getInstance(instrumentation)
        PDFBoxResourceLoader.init(instrumentation.targetContext)
        initPagewiseAndroid(instrumentation.targetContext)
    }

    @Test
    fun theSystemOffersPagewiseForAPdfAndNotForOtherFiles() {
        val context = instrumentation.targetContext
        val view = Intent(Intent.ACTION_VIEW)
            .setDataAndType(Uri.parse("content://example/document/1"), "application/pdf")
        val handlers = context.packageManager
            .queryIntentActivities(view, 0)
            .map { it.activityInfo.packageName }
        assertTrue(
            "the system does not offer Pagewise for a PDF, so it will not appear in Open with",
            handlers.contains(context.packageName),
        )

        val share = Intent(Intent.ACTION_SEND).setType("application/pdf")
        val shareHandlers = context.packageManager
            .queryIntentActivities(share, 0)
            .map { it.activityInfo.packageName }
        assertTrue(
            "Pagewise is not offered as a place to send a PDF from another app",
            shareHandlers.contains(context.packageName),
        )

        val text = Intent(Intent.ACTION_VIEW)
            .setDataAndType(Uri.parse("content://example/document/2"), "text/plain")
        val textHandlers = context.packageManager
            .queryIntentActivities(text, 0)
            .map { it.activityInfo.packageName }
        assertFalse(
            "Pagewise offers itself for text files it cannot read",
            textHandlers.contains(context.packageName),
        )
    }

    @Test
    fun openingAPdfFromAnotherAppLandsInTheReader() {
        val uri = publishPdfToDownloads("opened-from-another-app", pages = 3)
        val intent = Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/pdf")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)

        ActivityScenario.launch<MainActivity>(intent).use {
            assertNotNull(
                "a document opened from another app did not reach the reader",
                device.wait(Until.findObject(By.desc("Back to library")), READER_TIMEOUT_MS),
            )
            assertNotNull(
                "the reader opened but the document is not on screen",
                device.wait(Until.findObject(By.textContains("1 / 3")), READER_TIMEOUT_MS),
            )
            screenshot("open-with-from-another-app")
        }
    }

    @Test
    fun aSecondDocumentOpensInTheAppThatIsAlreadyRunning() {
        // Start on the library, then hand over a document the way another app would.
        // Deliberately not closed: once singleTop has delivered the second document the
        // scenario's last lifecycle transition is PAUSED and close() waits 45 seconds for a
        // DESTROYED state that has already happened. The assertions below are the test; the
        // suite ends the process.
        val scenario = ActivityScenario.launch(MainActivity::class.java)
        run {
            assertNotNull(
                "the app did not come up",
                device.wait(Until.findObject(By.text("Library")), APP_TIMEOUT_MS),
            )
            val uri = publishPdfToDownloads("second-document", pages = 5)
            // Started from the activity itself so singleTop hands the intent to the instance
            // that is already running, which is the warm case. The cross-app cold case is
            // covered by the test above.
            scenario.onActivity { activity ->
                activity.startActivity(
                    Intent(activity, MainActivity::class.java)
                        .setAction(Intent.ACTION_VIEW)
                        .setDataAndType(uri, "application/pdf")
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),
                )
            }
            assertNotNull(
                "a document handed to the running app did not reach the reader",
                device.wait(Until.findObject(By.desc("Back to library")), READER_TIMEOUT_MS),
            )
            assertNotNull(
                "the second document did not open at its own first page",
                device.wait(Until.findObject(By.textContains("1 / 5")), READER_TIMEOUT_MS),
            )
            screenshot("open-with-second-document")
            // Leave the app where the next test expects to find it.
            runCatching { device.pressBack() }
            runCatching { scenario.onActivity { it.finishAndRemoveTask() } }
        }
    }

    @Test
    fun aFileThatIsNotAPdfSaysSo() {
        val uri = publishToDownloads(
            name = "not-a-book",
            mimeType = "text/plain",
            bytes = "This is not a PDF, it is a note.".toByteArray(),
        )
        val intent = Intent(instrumentation.targetContext, MainActivity::class.java)
            .setAction(Intent.ACTION_VIEW)
            .setDataAndType(uri, "text/plain")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)

        ActivityScenario.launch<MainActivity>(intent).use {
            assertNotNull(
                "opening a file the reader cannot use showed nothing at all",
                device.wait(Until.findObject(By.text("Could not open that document")), APP_TIMEOUT_MS),
            )
            assertNotNull(
                "the message does not say what Pagewise can open",
                device.findObject(By.textContains("PDF")),
            )
            screenshot("open-with-not-a-pdf")
        }
    }

    /** A picture of the screen in the run artifacts, taken by the shell user. */
    private fun screenshot(name: String) {
        runCatching {
            instrumentation.uiAutomation
                .executeShellCommand("screencap -p /data/local/tmp/$name.png")
                .use { descriptor -> java.io.FileInputStream(descriptor.fileDescriptor).readBytes() }
        }.onFailure { println("Pagewise: could not take the $name screenshot: ${it.message}") }
    }

    // --- fixtures ------------------------------------------------------------------

    /**
     * Puts a PDF in the system Downloads collection and returns its content:// URI, which is
     * the shape a file manager or a mail attachment hands over: a URI served by another
     * process, not a path this app owns.
     */
    private fun publishPdfToDownloads(name: String, pages: Int): Uri {
        val bytes = pdfBytes(name, pages)
        return publishToDownloads(name, "application/pdf", bytes)
    }

    private fun publishToDownloads(name: String, mimeType: String, bytes: ByteArray): Uri {
        val context = instrumentation.targetContext
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, "$name.pdf")
                put(MediaStore.Downloads.MIME_TYPE, mimeType)
                put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
            }
            val uri = requireNotNull(
                context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values),
            ) { "the downloads collection refused a document" }
            context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
            return uri
        }
        // Older platforms: a plain file URI. The reader still gets a path it can open.
        val file = java.io.File(context.cacheDir, "$name.pdf")
        file.writeBytes(bytes)
        return Uri.fromFile(file)
    }

    /** A small real PDF, so the reader has something it can actually open. */
    private fun pdfBytes(title: String, pages: Int): ByteArray {
        val out = ByteArrayOutputStream()
        PDDocument().use { doc ->
            repeat(pages) { pageIndex ->
                val page = PDPage(PDRectangle(PDRectangle.A4.height, PDRectangle.A4.width))
                doc.addPage(page)
                PDPageContentStream(doc, page).use { stream ->
                    stream.beginText()
                    stream.setFont(PDType1Font.HELVETICA, 18f)
                    stream.newLineAtOffset(72f, 420f)
                    for (line in 1..4) {
                        stream.showText("$title page ${pageIndex + 1} line $line")
                        stream.newLineAtOffset(0f, -26f)
                    }
                    stream.endText()
                }
            }
            doc.save(out)
        }
        return out.toByteArray()
    }

    private companion object {
        const val APP_TIMEOUT_MS = 20_000L
        const val READER_TIMEOUT_MS = 25_000L
    }
}
