package com.pagewise.app

import androidx.compose.ui.graphics.ImageBitmap

// Persisted in localStorage so per-device reading progress survives reloads.
private external fun pagewiseDeviceId(): String

actual fun deviceId(): String = pagewiseDeviceId()

actual fun decodeImageBitmap(bytes: ByteArray): ImageBitmap =
    error("Reader is not available on web yet (PW-021 PDF.js)")

@androidx.compose.runtime.Composable
actual fun PlatformBackHandler(enabled: Boolean, onBack: () -> Unit) {
    // Browser back is not hooked yet (web shell is PW-011).
}
