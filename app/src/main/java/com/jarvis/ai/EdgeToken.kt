package com.jarvis.ai

import java.util.Locale

/**
 * The Sec-MS-GEC token the Edge read-aloud endpoint asks for.
 *
 * Ported from the MIT-licensed edge-tts project (rany2/edge-tts, drm.py).
 * The token is a pair of digests of "<windows-ticks><trusted token>", where the
 * ticks are rounded down to five minutes. Microsoft changes the Chromium
 * version string from time to time; [EDGE_VERSION] is the one that worked when
 * this was written.
 */
object EdgeToken {

    const val TRUSTED_CLIENT_TOKEN = "6A5AA1D4EAFF4E9FB37E23D68491D6F4"

    const val EDGE_VERSION = "143.0.3650.75"

    const val SEC_MS_GEC_VERSION = "2-143.0.3650.75"

    private const val M = 0xFFFFFFFFL

    private val INITIAL = longArrayOf(
        0x6A09E667L, 0xBB67AE85L, 0x3C6EF372L, 0xA54FF53AL,
        0x510E527FL, 0x9B05688CL, 0x1F83D9ABL, 0x5BE0CD19L
    )

    private val START_STATE = longArrayOf(
        0xFD9FBEA2L, 0x91243CE7L, 0xBE499094L, 0xCD2E1E0AL,
        0x6C006F49L, 0x04BD35ABL, 0xFEB0A7E4L, 0x03EFFBD2L
    )

    private val SCHEDULE = longArrayOf(
        0xEB24BF9EL, 0x1558691FL, 0xA0C09EE2L, 0x0CFA32BAL,
        0xA622EE8CL, 0xD1DD9491L, 0xC0DD25A0L, 0xF9E70AB6L,
        0xF0C31573L, 0x7058CE4EL, 0x7188E606L, 0x00E5AB33L,
        0xD258B060L, 0x72766564L
    )

    private val K = longArrayOf(
        0x428A2F98L, 0x71374491L, 0xB5C0FBCFL, 0xE9B5DBA5L,
        0x3956C25BL, 0x59F111F1L, 0x923F82A4L, 0xAB1C5ED5L,
        0xD807AA98L, 0x12835B01L, 0x243185BEL, 0x550C7DC3L,
        0x72BE5D74L, 0x80DEB1FEL, 0x9BDC06A7L, 0xC19BF174L,
        0xE49B69C1L, 0xEFBE4786L, 0x0FC19DC6L, 0x240CA1CCL,
        0x2DE92C6FL, 0x4A7484AAL, 0x5CB0A9DCL, 0x76F988DAL,
        0x983E5152L, 0xA831C66DL, 0xB00327C8L, 0xBF597FC7L,
        0xC6E00BF3L, 0xD5A79147L, 0x06CA6351L, 0x14292967L,
        0x27B70A85L, 0x2E1B2138L, 0x4D2C6DFCL, 0x53380D13L,
        0x650A7354L, 0x766A0ABBL, 0x81C2C92EL, 0x92722C85L,
        0xA2BFE8A1L, 0xA81A664BL, 0xC24B8B70L, 0xC76C51A3L,
        0xD192E819L, 0xD6990624L, 0xF40E3585L, 0x106AA070L,
        0x19A4C116L, 0x1E376C08L, 0x2748774CL, 0x34B0BCB5L,
        0x391C0CB3L, 0x4ED8AA4AL, 0x5B9CCA4FL, 0x682E6FF3L,
        0x748F82EEL, 0x78A5636FL, 0x84C87814L, 0x8CC70208L,
        0x90BEFFFAL, 0xA4506CEBL, 0xBEF9A3F7L, 0xC67178F2L
    )

    private const val ADJUSTMENT = 0xC9DC06A7L

    private const val SIGMA0_ADJUSTMENT = 0x059C0B80L

    private const val SIGMA1_ADJUSTMENT = 0x000B92C0L

    private val COEFFICIENTS = longArrayOf(
        0xE82E91B1L, 0xB32700D0L,
        0x44DE24C6L, 0x88DFF51DL,
        0x3BEB65BCL, 0x29514038L,
        0xC89C5933L, 0xB328CBDFL,
        0x8D1EC211L, 0xD405B4D5L,
        0x314EF5D5L, 0x26E55F3CL,
        0xE92491B1L, 0x607801C6L,
        0xF0A5B9D5L, 0x82B2C1FBL,
        0x06064CF3L, 0xFA51A3DAL,
        0xDA79FA60L, 0x207CC464L,
        0xBED20560L, 0x3C3C74F3L,
        0x89F9C9F8L, 0xD2D14B61L,
        0x35FA38C6L, 0xBB04A2C1L,
        0xCB49E3C6L, 0xC5626167L
    )

    private const val FACTOR = 0x82893933L

    private const val ADJ0 = 0xF2F90B1AL

    private const val ADJ1 = 0x0B1A0000L

    /** The token for the current five-minute window. */
    fun secMsGec(nowMillis: Long = System.currentTimeMillis()): String {

        var ticks = nowMillis / 1000.0 + 11644473600.0
        ticks -= ticks % 300.0
        ticks *= 1e9 / 100

        val data = String.format(Locale.US, "%.0f", ticks) + TRUSTED_CLIENT_TOKEN

        val bytes = data.toByteArray(Charsets.US_ASCII)

        val digest = sha256(bytes)

        val cs = cs64(bytes, digest)

        // Two 32-bit words, little-endian, upper-case hex, then the digest.
        val prefix = StringBuilder(16)
        for (word in cs) {
            for (shift in intArrayOf(0, 8, 16, 24)) {
                val v = ((word ushr shift) and 0xFF).toInt()
                prefix.append(HEX[v ushr 4]).append(HEX[v and 0x0F])
            }
        }

        val digestHex = StringBuilder(64)
        for (b in digest) {
            val v = b.toInt() and 0xFF
            digestHex.append(HEX[v ushr 4]).append(HEX[v and 0x0F])
        }

        return prefix.toString() + "-" + digestHex.toString()
    }

    private val HEX = "0123456789ABCDEF".toCharArray()

    // ==============================
    // SHA-256 with the Edge initial state
    // ==============================

    private fun rotr(x: Long, n: Int): Long {
        val v = x and M
        return ((v ushr n) or (v shl (32 - n))) and M
    }

    private fun rol16(x: Long): Long {
        val v = x and M
        return ((v shl 16) or (v ushr 16)) and M
    }

    private fun sigma0(x: Long): Long =
        (rotr(x, 7) xor rotr(x, 18) xor ((x and M) ushr 3)) and M

    private fun sigma1(x: Long): Long =
        (rotr(x, 17) xor rotr(x, 19) xor ((x and M) ushr 10)) and M

    private fun rounds(
        state: LongArray,
        words: LongArray,
        firstRound: Int
    ): LongArray {

        var a = state[0]
        var b = state[1]
        var c = state[2]
        var d = state[3]
        var e = state[4]
        var f = state[5]
        var g = state[6]
        var h = state[7]

        val constants = if (firstRound == 14) {
            LongArray(64) { i ->
                when {
                    i < 14 -> K[i]
                    i == 14 -> ADJUSTMENT
                    else -> K[i]
                }
            }
        } else {
            K
        }

        for (i in firstRound until 64) {

            val t1 = (h +
                (rotr(e, 6) xor rotr(e, 11) xor rotr(e, 25)) +
                (g xor (e and (f xor g))) +
                constants[i] + words[i]) and M

            val t2 = ((rotr(a, 2) xor rotr(a, 13) xor rotr(a, 22)) +
                ((a and b) or (c and (a or b)))) and M

            h = g
            g = f
            f = e
            e = (d + t1) and M
            d = c
            c = b
            b = a
            a = (t1 + t2) and M
        }

        return longArrayOf(a, b, c, d, e, f, g, h)
    }

    private fun expand(words: LongArray, first: Int) {

        for (i in first until 64) {
            val x = words[i - 2]
            val y = words[i - 15]
            words[i] = (sigma1(x) + words[i - 7] + sigma0(y) + words[i - 16]) and M
        }
    }

    private fun shaInit(data: ByteArray): LongArray {

        val words = LongArray(64)

        words[14] = ((data[0].toLong() and 0xFF) shl 16) or
            ((data[1].toLong() and 0xFF) shl 8) or
            (data[2].toLong() and 0xFF)

        words[15] = ((data[3].toLong() and 0xFF) shl 24) or
            ((data[4].toLong() and 0xFF) shl 16) or
            ((data[5].toLong() and 0xFF) shl 8) or
            (data[6].toLong() and 0xFF)

        for (i in 16 until 30) {

            var value = SCHEDULE[i - 16]

            if (i - 2 >= 14) {
                value += if (i == 16) {
                    sigma1(words[i - 2]) xor SIGMA1_ADJUSTMENT
                } else {
                    sigma1(words[i - 2])
                }
            }

            if (i - 7 >= 14) {
                value += words[i - 7]
            }

            if (i - 15 >= 14) {
                value += if (i == 29) {
                    sigma0(words[i - 15]) xor SIGMA0_ADJUSTMENT
                } else {
                    sigma0(words[i - 15])
                }
            }

            words[i] = value and M
        }

        words[30] = (sigma1(words[28]) + words[23] + sigma0(words[15]) +
            words[14] + ADJUSTMENT - K[14]) and M

        expand(words, 31)

        val working = rounds(START_STATE, words, 14)

        val out = LongArray(8)
        for (i in 0 until 8) {
            out[i] = (INITIAL[i] + working[i]) and M
        }

        return out
    }

    private fun sha256(data: ByteArray): ByteArray {

        val length = 57 + data.size

        val padCount = (((55 - length) % 64) + 64) % 64

        val tail = ByteArray((data.size - 7) + 1 + padCount + 8)

        System.arraycopy(data, 7, tail, 0, data.size - 7)
        tail[data.size - 7] = 0x80.toByte()

        val bitLength = length.toLong() * 8
        for (i in 0 until 8) {
            tail[tail.size - 1 - i] = ((bitLength ushr (8 * i)) and 0xFF).toByte()
        }

        var state = shaInit(data)

        var offset = 0
        while (offset < tail.size) {

            val words = LongArray(64)

            for (i in 0 until 16) {
                val base = offset + i * 4
                words[i] = ((tail[base].toLong() and 0xFF) shl 24) or
                    ((tail[base + 1].toLong() and 0xFF) shl 16) or
                    ((tail[base + 2].toLong() and 0xFF) shl 8) or
                    (tail[base + 3].toLong() and 0xFF)
            }

            expand(words, 16)

            val working = rounds(state, words, 0)

            val next = LongArray(8)
            for (i in 0 until 8) {
                next[i] = (state[i] + working[i]) and M
            }
            state = next

            offset += 64
        }

        val out = ByteArray(32)
        for (i in 0 until 8) {
            val v = state[i]
            out[i * 4] = ((v ushr 24) and 0xFF).toByte()
            out[i * 4 + 1] = ((v ushr 16) and 0xFF).toByte()
            out[i * 4 + 2] = ((v ushr 8) and 0xFF).toByte()
            out[i * 4 + 3] = (v and 0xFF).toByte()
        }

        return out
    }

    // ==============================
    // CS64
    // ==============================

    private fun cs64(data: ByteArray, digest: ByteArray): LongArray {

        var keyA = ((digest[3].toLong() and 0xFF) shl 24) or
            ((digest[2].toLong() and 0xFF) shl 16) or
            ((digest[1].toLong() and 0xFF) shl 8) or
            (digest[0].toLong() and 0xFF)

        var keyB = ((digest[7].toLong() and 0xFF) shl 24) or
            ((digest[6].toLong() and 0xFF) shl 16) or
            ((digest[5].toLong() and 0xFF) shl 8) or
            (digest[4].toLong() and 0xFF)

        keyA = keyA or 1
        keyB = keyB or 1

        val factorA = (keyA * FACTOR) and M
        val factorB = (keyB * FACTOR) and M
        val factors = longArrayOf(factorA, factorB)

        val terms = ArrayList<Long>(64)
        val offsets = ArrayList<Long>(64)

        var index = 0
        while (index < COEFFICIENTS.size / 2) {
            val coefficient = COEFFICIENTS[index * 2]
            val offset = COEFFICIENTS[index * 2 + 1]
            terms.add((coefficient * factors[index % 2]) and M)
            offsets.add(offset)
            index++
        }

        // b"\x00" + data, little-endian 32-bit words, zero padded to an even count
        val buffer = ByteArray(1 + data.size)
        System.arraycopy(data, 0, buffer, 1, data.size)

        val wordCount = (buffer.size + 3) / 4
        val words = ArrayList<Long>(wordCount + 1)

        for (i in 0 until wordCount) {
            var word = 0L
            for (b in 0 until 4) {
                val at = i * 4 + b
                val byte = if (at < buffer.size) buffer[at].toLong() and 0xFF else 0L
                word = word or (byte shl (8 * b))
            }
            words.add(word)
        }
        if (words.size % 2 == 1) words.add(0L)

        for (i in words.indices) {

            val word = words[i]

            var term = word * (if (i % 2 == 0) keyA else keyB)
            var offset = rol16(word) * (if (i % 2 == 0) 0xEF0569FBL else 0xC31713DBL)

            if (i == 0) {
                term += ADJ0 * factorA
                offset += ADJ1
            }

            terms.add(term and M)
            offsets.add(offset and M)
        }

        var swapAcc = 0L
        var swapLast = 0L
        var state = 0L
        var acc = 0L

        var i = 0
        while (i < terms.size) {

            val x = terms[i]
            val y = terms[i + 1]

            var t = rol16((offsets[i] + x) and M)
            var q = (t * 0x76F50F34L) and M
            swapAcc = (swapAcc + ((rol16(q) * 0xC3EFEA97L + q) and M)) and M

            t = rol16((offsets[i + 1] + y) and M)
            q = (t * 0x1881CE3CL) and M
            swapLast = (rol16(q) * 0x35BD1EC9L + q) and M
            swapAcc = (swapAcc + swapLast) and M

            state = (state * keyA + x) and M
            state = (rol16(state) * 0xCF98B111L) and M
            state = (rol16(state) * 0x87085B9FL) and M
            state = (rol16(state) * 0x12CEB96DL) and M
            state = (rol16(state) * 0x257E1D83L) and M
            acc = (acc + state) and M

            t = (state * keyB + y) and M
            t = (rol16(t) * 0xA27416F5L) and M
            t = (rol16(t) * 0xD38396FFL) and M
            state = (rol16((rol16(t) * 0x7C932B89L) and M) * 0xBFA49F69L) and M
            acc = (acc + state) and M

            i += 2
        }

        return longArrayOf((swapLast xor state) and M, (swapAcc xor acc) and M)
    }
}
