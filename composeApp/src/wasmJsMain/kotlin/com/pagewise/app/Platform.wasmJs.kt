package com.pagewise.app

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap

// Persisted in localStorage so per-device reading progress survives reloads.
private external fun pagewiseDeviceId(): String

actual fun deviceId(): String = pagewiseDeviceId()

actual fun decodeImageBitmap(bytes: ByteArray): ImageBitmap =
    org.jetbrains.skia.Image.makeFromEncoded(bytes).toComposeImageBitmap()

@androidx.compose.runtime.Composable
actual fun PlatformBackHandler(enabled: Boolean, onBack: () -> Unit) {
    // Browser back is not hooked yet (web shell is PW-011).
}
