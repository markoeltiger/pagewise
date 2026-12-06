package com.pagewise.app

import androidx.compose.ui.graphics.ImageBitmap
import kotlin.js.JsFun

// Persisted in localStorage so per-device reading progress survives reloads.
@JsFun(
    """
    () => {
        let id = window.localStorage.getItem('pagewise_device_id');
        if (!id) {
            id = crypto.randomUUID();
            window.localStorage.setItem('pagewise_device_id', id);
        }
        return id;
    }
    """
)
private external fun webDeviceId(): String

actual fun deviceId(): String = webDeviceId()

actual fun decodeImageBitmap(bytes: ByteArray): ImageBitmap =
    error("Reader is not available on web yet (PW-021 PDF.js)")

@androidx.compose.runtime.Composable
actual fun PlatformBackHandler(enabled: Boolean, onBack: () -> Unit) {
    // Browser back is not hooked yet (web shell is PW-011).
}
