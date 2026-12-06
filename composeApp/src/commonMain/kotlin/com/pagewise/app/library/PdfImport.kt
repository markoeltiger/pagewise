package com.pagewise.app.library

import androidx.compose.runtime.Composable

/**
 * Platform PDF picker + import (PW-014). Returns a launch function; after a
 * successful import onImported is called so the library can refresh.
 * Desktop: AWT file dialog. Android: system document picker. Web: stub until
 * the browser picker + IndexedDB land.
 */
@Composable
expect fun rememberPdfImport(onImported: (String) -> Unit): () -> Unit
