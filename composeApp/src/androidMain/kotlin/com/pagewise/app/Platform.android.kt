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

@androidx.compose.runtime.Composable
actual fun PlatformBackHandler(enabled: Boolean, onBack: () -> Unit) {
    androidx.activity.compose.BackHandler(enabled = enabled, onBack = onBack)
}
