package com.pagewise.app

import androidx.compose.ui.graphics.ImageBitmap

/** Per-install device id for per-device reading progress (ADR-0006). */
expect fun deviceId(): String

/** Decode a PNG page render (bytes from PdfDocument.renderPagePng). */
expect fun decodeImageBitmap(bytes: ByteArray): ImageBitmap
