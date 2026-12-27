package com.pagewise.app

import androidx.compose.runtime.Composable

/**
 * The web build has no document intents either: the browser hands a file over through the
 * library's file picker, which already lands in the same import path.
 */
@Composable
actual fun IncomingDocumentReceiver(
    onOpened: (bookId: String) -> Unit,
    onFailed: (message: String) -> Unit,
) = Unit
