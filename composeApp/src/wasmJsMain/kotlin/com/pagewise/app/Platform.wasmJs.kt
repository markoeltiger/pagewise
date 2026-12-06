package com.pagewise.app

import androidx.compose.ui.graphics.ImageBitmap

actual fun deviceId(): String = "web"

actual fun decodeImageBitmap(bytes: ByteArray): ImageBitmap =
    error("Reader is not available on web yet (PW-011 gate)")
