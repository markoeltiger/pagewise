package com.pagewise.app

import androidx.compose.runtime.Composable

/**
 * Receives a document handed over by another app: an "Open with" tap in a file manager, a
 * mail attachment, or a share from another app (PW-065).
 *
 * The platform captures the intent and offers it here; the shell decides what to do with it,
 * which is open the document in the reader or say why it cannot.
 */
@Composable
expect fun IncomingDocumentReceiver(
    onOpened: (bookId: String) -> Unit,
    onFailed: (message: String) -> Unit,
)
