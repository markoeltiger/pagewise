package com.pagewise.app

import androidx.compose.runtime.Composable

/** Desktop has no document intents; a file is opened from the library or the command line. */
@Composable
actual fun IncomingDocumentReceiver(
    onOpened: (bookId: String) -> Unit,
    onFailed: (message: String) -> Unit,
) = Unit
