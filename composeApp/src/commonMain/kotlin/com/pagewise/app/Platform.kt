package com.pagewise.app

import androidx.compose.ui.graphics.ImageBitmap

/** Per-install device id for per-device reading progress (ADR-0006). */
expect fun deviceId(): String

/** Decode a PNG page render (bytes from PdfDocument.renderPagePng). */
expect fun decodeImageBitmap(bytes: ByteArray): ImageBitmap

/** System-back handling: real on Android, no-op elsewhere (desktop uses the toolbar back). */
@androidx.compose.runtime.Composable
expect fun PlatformBackHandler(enabled: Boolean, onBack: () -> Unit)

/**
 * Largest page-render scale this device can hold in memory (PW-062). Android answers
 * from its heap limit; desktop and web have room for a sharp page.
 */
expect fun pageRenderScaleCap(): Float

/** Read a persisted UI flag (false when never set). */
expect fun uiFlag(key: String): Boolean

/** Persist a UI flag so the app comes back the way the reader left it. */
expect fun setUiFlag(key: String, value: Boolean)
