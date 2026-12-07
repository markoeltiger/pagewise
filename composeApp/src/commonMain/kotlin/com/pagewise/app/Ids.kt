package com.pagewise.app

import kotlin.random.Random

/**
 * Id for entities created in UI code. Must be a UUID: server primary keys
 * are Postgres uuid columns, so any non-uuid id is rejected at upload time
 * (PostgREST 22P02). The prefix parameter is kept for call-site readability
 * only; the id itself is a random v4 UUID.
 */
fun newId(prefix: String): String {
    val b = Random.nextBytes(16)
    b[6] = (b[6].toInt() and 0x0F or 0x40).toByte() // version 4
    b[8] = (b[8].toInt() and 0x3F or 0x80).toByte() // variant 10
    val hex = b.joinToString("") { (it.toInt() and 0xFF).toString(16).padStart(2, '0') }
    return "${hex.substring(0, 8)}-${hex.substring(8, 12)}-${hex.substring(12, 16)}-" +
        "${hex.substring(16, 20)}-${hex.substring(20)}"
}
