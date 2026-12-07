package com.pagewise.sync

import kotlin.random.Random

/**
 * Stable per-install device id. Namespaces download cursors and tags locally
 * written reading_progress rows, so two devices of one account never share a
 * cursor (PW-037).
 */
interface DeviceIdProvider {
    fun deviceId(): String
}

/** Fixed id for tests and ephemeral contexts. */
class FixedDeviceIdProvider(private val id: String) : DeviceIdProvider {
    override fun deviceId(): String = id
}

internal fun randomDeviceId(): String =
    "dev-" + Random.nextBytes(8).joinToString("") { (it.toInt() and 0xFF).toString(16).padStart(2, '0') }
