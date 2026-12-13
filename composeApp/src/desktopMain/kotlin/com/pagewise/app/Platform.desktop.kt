package com.pagewise.app

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import org.jetbrains.skia.Image
import java.io.File
import java.util.UUID

actual fun deviceId(): String {
    val file = File(System.getProperty("user.home"), ".pagewise/device_id")
    if (file.isFile) return file.readText().trim()
    val id = UUID.randomUUID().toString()
    file.parentFile.mkdirs()
    file.writeText(id)
    return id
}

actual fun decodeImageBitmap(bytes: ByteArray): ImageBitmap =
    Image.makeFromEncoded(bytes).toComposeImageBitmap()

private fun uiPrefs() = java.util.prefs.Preferences.userRoot().node("pagewise")

actual fun uiFlag(key: String): Boolean =
    runCatching { uiPrefs().getBoolean(key, false) }.getOrDefault(false)

actual fun setUiFlag(key: String, value: Boolean) {
    runCatching { uiPrefs().putBoolean(key, value) }
}

/** Desktop JVMs have room for a sharp page; the scale still follows the display. */
actual fun pageRenderScaleCap(): Float = 6f

@androidx.compose.runtime.Composable
actual fun PlatformBackHandler(enabled: Boolean, onBack: () -> Unit) {
    // Desktop navigates back via the reader toolbar button; no system back gesture.
}
