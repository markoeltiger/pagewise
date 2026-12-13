package com.pagewise.app

import android.graphics.BitmapFactory
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.content.edit
import com.pagewise.app.di.AndroidContextHolder
import java.util.UUID

actual fun deviceId(): String {
    val prefs = AndroidContextHolder.context.getSharedPreferences("pagewise", 0)
    val existing = prefs.getString("device_id", null)
    if (existing != null) return existing
    val id = UUID.randomUUID().toString()
    prefs.edit { putString("device_id", id) }
    return id
}

actual fun decodeImageBitmap(bytes: ByteArray): ImageBitmap =
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size).asImageBitmap()

actual fun uiFlag(key: String): Boolean =
    AndroidContextHolder.context.getSharedPreferences("pagewise", 0).getBoolean(key, false)

actual fun setUiFlag(key: String, value: Boolean) {
    AndroidContextHolder.context.getSharedPreferences("pagewise", 0).edit { putBoolean(key, value) }
}

/**
 * A page bitmap is RGBA, so the scale a phone can hold comes from its heap: reserve a
 * third of the heap for page bitmaps, split across the pages kept alive, and take the
 * scale whose bitmap fits that share. A large-heap device gets a sharp page; a small
 * one renders smaller instead of being killed by the OOM killer.
 */
actual fun pageRenderScaleCap(): Float {
    val maxHeap = Runtime.getRuntime().maxMemory()
    val pagesAlive = 5.0
    val budget = (maxHeap * 0.30 / pagesAlive).toLong()
    val area = 612.0 * 792.0
    val scale = kotlin.math.sqrt(budget / 4.0 / area)
    return scale.toFloat().coerceIn(1.5f, 8f)
}

@androidx.compose.runtime.Composable
actual fun PlatformBackHandler(enabled: Boolean, onBack: () -> Unit) {
    androidx.activity.compose.BackHandler(enabled = enabled, onBack = onBack)
}
