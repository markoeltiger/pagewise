package com.pagewise.sync

@JsFun("(key) => window.localStorage.getItem(key)")
private external fun lsGet(key: String): String?

@JsFun("(key, value) => window.localStorage.setItem(key, value)")
private external fun lsSet(key: String, value: String)

/** Persists the install's device id in localStorage on web. */
class LocalStorageDeviceIdProvider(private val key: String = "pagewise-device-id") : DeviceIdProvider {
    private var cached: String? = null

    override fun deviceId(): String {
        cached?.let { return it }
        val existing = runCatching { lsGet(key) }.getOrNull()?.takeIf { it.isNotEmpty() }
        val id = existing ?: randomDeviceId().also { runCatching { lsSet(key, it) } }
        cached = id
        return id
    }
}
