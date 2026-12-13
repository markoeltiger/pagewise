package com.pagewise.app

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap

// Persisted in localStorage so per-device reading progress survives reloads.
private external fun pagewiseDeviceId(): String

actual fun deviceId(): String = pagewiseDeviceId()

actual fun decodeImageBitmap(bytes: ByteArray): ImageBitmap =
    org.jetbrains.skia.Image.makeFromEncoded(bytes).toComposeImageBitmap()

@JsFun("(key) => window.localStorage.getItem(key)")
private external fun uiFlagGet(key: String): String?

@JsFun("(key, value) => window.localStorage.setItem(key, value)")
private external fun uiFlagSet(key: String, value: String)

actual fun uiFlag(key: String): Boolean =
    runCatching { uiFlagGet(key) == "1" }.getOrDefault(false)

actual fun setUiFlag(key: String, value: Boolean) {
    runCatching { uiFlagSet(key, if (value) "1" else "0") }
}

/** Browsers give a tab far more room than a phone; keep a ceiling so a 4K pinch stays sane. */
actual fun pageRenderScaleCap(): Float = 6f

@androidx.compose.runtime.Composable
actual fun PlatformBackHandler(enabled: Boolean, onBack: () -> Unit) {
    // Browser back is not hooked yet (web shell is PW-011).
}
