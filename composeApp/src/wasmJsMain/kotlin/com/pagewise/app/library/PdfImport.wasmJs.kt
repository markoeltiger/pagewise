package com.pagewise.app.library

import androidx.compose.runtime.Composable

/** Web import arrives with the browser picker + IndexedDB adapter (PW-014 web part). */
@Composable
actual fun rememberPdfImport(onImported: (String) -> Unit): () -> Unit = {}
