package com.pagewise.sync

import java.io.File

/** Persists the install's device id next to the session file on desktop. */
class FileDeviceIdProvider(private val file: File) : DeviceIdProvider {
    @Volatile private var cached: String? = null

    override fun deviceId(): String = synchronized(this) {
        cached?.let { return@synchronized it }
        val existing = runCatching { file.readText().trim() }.getOrNull()?.takeIf { it.isNotEmpty() }
        val id = existing ?: randomDeviceId().also {
            file.parentFile?.mkdirs()
            file.writeText(it)
        }
        cached = id
        id
    }
}
