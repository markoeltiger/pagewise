package com.pagewise.sync.storage

/**
 * Pure-Kotlin SHA-256 (FIPS 180-4) so file-hash validation works on every
 * target, including wasm where java.security is unavailable (PW-035).
 */
object Sha256 {
    private val K = intArrayOf(
        1116352408, 1899447441, -1245643825, -373957723, 961987163, 1508970993, -1841331548, -1424204075,
        -670586216, 310598401, 607225278, 1426881987, 1925078388, -2132889090, -1680079193, -1046744716,
        -459576895, -272742522, 264347078, 604807628, 770255983, 1249150122, 1555081692, 1996064986,
        -1740746414, -1473132947, -1341970488, -1084653625, -958395405, -710438585, 113926993, 338241895,
        666307205, 773529912, 1294757372, 1396182291, 1695183700, 1986661051, -2117940946, -1838011259,
        -1564481375, -1474664885, -1035236496, -949202525, -778901479, -694614492, -200395387, 275423344,
        430227734, 506948616, 659060556, 883997877, 958139571, 1322822218, 1537002063, 1747873779,
        1955562222, 2024104815, -2067236844, -1933114872, -1866530822, -1538233109, -1090935817, -965641998,
    )

    fun hex(bytes: ByteArray): String {
        val digest = digest(bytes)
        val sb = StringBuilder(64)
        for (w in digest) sb.append(w.toUInt().toString(16).padStart(8, '0'))
        return sb.toString()
    }

    private fun digest(data: ByteArray): IntArray {
        var h0 = 0x6a09e667; var h1 = -0x4498517b; var h2 = 0x3c6ef372; var h3 = -0x5ab00ac6
        var h4 = 0x510e527f; var h5 = -0x64fa9774; var h6 = 0x1f83d9ab; var h7 = 0x5be0cd19

        val bitLen = data.size.toLong() * 8
        val padded = data + byteArrayOf(0x80.toByte())
        val total = (padded.size + 8 + 63) / 64 * 64
        val msg = ByteArray(total)
        padded.copyInto(msg)
        for (i in 0 until 8) msg[total - 1 - i] = (bitLen shr (8 * i)).toByte()

        val w = IntArray(64)
        for (chunk in 0 until total / 64) {
            val base = chunk * 64
            for (t in 0 until 16) {
                w[t] = (msg[base + t * 4].toInt() and 0xFF shl 24) or
                    (msg[base + t * 4 + 1].toInt() and 0xFF shl 16) or
                    (msg[base + t * 4 + 2].toInt() and 0xFF shl 8) or
                    (msg[base + t * 4 + 3].toInt() and 0xFF)
            }
            for (t in 16 until 64) {
                val s0 = w[t - 15].rotateRight(7) xor w[t - 15].rotateRight(18) xor (w[t - 15] ushr 3)
                val s1 = w[t - 2].rotateRight(17) xor w[t - 2].rotateRight(19) xor (w[t - 2] ushr 10)
                w[t] = w[t - 16] + s0 + w[t - 7] + s1
            }
            var a = h0; var b = h1; var c = h2; var d = h3
            var e = h4; var f = h5; var g = h6; var h = h7
            for (t in 0 until 64) {
                val s1 = e.rotateRight(6) xor e.rotateRight(11) xor e.rotateRight(25)
                val ch = (e and f) xor (e.inv() and g)
                val t1 = h + s1 + ch + K[t] + w[t]
                val s0 = a.rotateRight(2) xor a.rotateRight(13) xor a.rotateRight(22)
                val maj = (a and b) xor (a and c) xor (b and c)
                val t2 = s0 + maj
                h = g; g = f; f = e; e = d + t1
                d = c; c = b; b = a; a = t1 + t2
            }
            h0 += a; h1 += b; h2 += c; h3 += d
            h4 += e; h5 += f; h6 += g; h7 += h
        }
        return intArrayOf(h0, h1, h2, h3, h4, h5, h6, h7)
    }
}
