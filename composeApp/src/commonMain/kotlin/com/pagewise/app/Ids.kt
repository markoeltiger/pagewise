package com.pagewise.app

import kotlin.random.Random
import kotlin.time.Clock

/** Collision-safe-enough local id for entities created in common UI code. */
fun newId(prefix: String): String {
    val rand = Random.nextBytes(8).joinToString("") { (it.toInt() and 0xFF).toString(16).padStart(2, '0') }
    return "$prefix-${Clock.System.now().toEpochMilliseconds().toString(36)}-$rand"
}
