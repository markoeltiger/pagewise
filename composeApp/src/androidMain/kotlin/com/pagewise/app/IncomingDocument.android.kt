package com.pagewise.app

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import com.pagewise.data.AndroidBookImport
import kotlinx.coroutines.flow.MutableStateFlow
import org.koin.compose.koinInject

/**
 * A document another app asked Pagewise to open (PW-065).
 *
 * The intent is captured by the activity, which owns the permission side of it, and handed
 * to the composition through this one slot. It carries a sequence number so that opening the
 * same file twice is two requests, not one conflated state.
 */
object IncomingDocument {
    data class Request(val uri: String, val mimeType: String?, val sequence: Long)

    private val nextSequence = java.util.concurrent.atomic.AtomicLong(0)

    val pending = MutableStateFlow<Request?>(null)

    fun offer(uri: String, mimeType: String?) {
        pending.value = Request(uri, mimeType, nextSequence.incrementAndGet())
    }
}

private const val PDF_MIME = "application/pdf"

/**
 * Reads the intent this activity was started with, or the one it was resumed with, and keeps
 * the URI reachable: a document handed over by another app is only readable while its grant
 * lasts, and the copy into the library happens a moment later (PW-065).
 */
fun ComponentActivity.captureIncomingDocument(intent: Intent?) {
    val action = intent?.action ?: return
    val uri: Uri? = when (action) {
        Intent.ACTION_VIEW -> intent.data
        Intent.ACTION_SEND -> intent.stream()
        else -> null
    } ?: return
    if (uri.scheme == "content") {
        // Not every provider offers a persistable grant; the copy happens immediately, so a
        // refusal here is not fatal.
        runCatching {
            contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }
    IncomingDocument.offer(uri.toString(), intent.type)
}

@Suppress("DEPRECATION")
private fun Intent.stream(): Uri? =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
    } else {
        getParcelableExtra(Intent.EXTRA_STREAM)
    }

@Composable
actual fun IncomingDocumentReceiver(
    onOpened: (bookId: String) -> Unit,
    onFailed: (message: String) -> Unit,
) {
    val context = LocalContext.current
    val importer = koinInject<AndroidBookImport>()
    LaunchedEffect(importer) {
        IncomingDocument.pending.collect { request ->
            if (request == null) return@collect
            IncomingDocument.pending.value = null
            val uri = Uri.parse(request.uri)
            val type = request.mimeType ?: runCatching { context.contentResolver.getType(uri) }.getOrNull()
            if (type != null && type != PDF_MIME) {
                onFailed("Pagewise opens PDF documents. That file is $type.")
                return@collect
            }
            if (!startsWithPdfSignature(context, uri)) {
                onFailed("That file is not a PDF Pagewise can read, so nothing was opened.")
                return@collect
            }
            try {
                onOpened(importer.import(request.uri).book.id)
            } catch (failed: Throwable) {
                onFailed(
                    "Pagewise could not read that document: " +
                        (failed.message ?: "the file could not be opened"),
                )
            }
        }
    }
}

/** A PDF starts with "%PDF-". Reading five bytes is cheaper than importing a file we cannot open. */
private fun startsWithPdfSignature(context: Context, uri: Uri): Boolean = runCatching {
    context.contentResolver.openInputStream(uri)?.use { input ->
        val head = ByteArray(5)
        input.read(head) == 5 && String(head, Charsets.US_ASCII) == "%PDF-"
    } ?: false
}.getOrDefault(false)
