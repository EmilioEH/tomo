package com.emilioeh.tomo.midi

/**
 * A MIDI byte sequence verified by [OutboundGate]. Only `:core:midi` can create one,
 * so transports that accept only [GatedMessage] cannot transmit unvetted SysEx.
 */
class GatedMessage internal constructor(internal val bytes: ByteArray) {
    fun copyBytes(): ByteArray = bytes.copyOf()
}

/**
 * Outbound allowlist gate enforcing Tomo's SysEx safety invariants (design spec, Section 3).
 *
 * Non-SysEx MIDI 1.0 messages pass only when structurally complete and free of stray status
 * or data bytes. SysEx frames pass only when byte-for-byte equal to an active allowlist entry,
 * with no embedded realtime bytes. Editor commands (`F0 7D 46 4C ...`, including `INFO`) and
 * OTA/UBOOT commands (`F0 22 24 35 ...`) are always dropped.
 */
class OutboundGate {
    @Volatile
    var screenReaderAllowed: Boolean = false

    fun admit(bytes: ByteArray): GatedMessage? {
        if (bytes.isEmpty()) return null
        val copy = bytes.copyOf()
        val srAllowed = screenReaderAllowed

        var i = 0
        while (i < copy.size) {
            val status = copy[i].toInt() and 0xFF
            if (status < 0x80) return null

            i = when {
                status in 0x80..0xEF -> {
                    val dataCount = if (status in 0xC0..0xDF) 1 else 2
                    if (!hasValidDataBytes(copy, i + 1, dataCount)) return null
                    i + 1 + dataCount
                }

                status == 0xF0 -> {
                    val end = findValidSysExEnd(copy, i) ?: return null
                    if (!isAllowedSysEx(copy, i, end + 1, srAllowed)) return null
                    end + 1
                }

                status == 0xF1 || status == 0xF3 -> {
                    if (!hasValidDataBytes(copy, i + 1, 1)) return null
                    i + 2
                }

                status == 0xF2 -> {
                    if (!hasValidDataBytes(copy, i + 1, 2)) return null
                    i + 3
                }

                status == 0xF6 -> i + 1

                status == 0xF8 || status == 0xFA || status == 0xFB || status == 0xFC || status == 0xFE -> i + 1

                // Reject 0xF4, 0xF5, stray 0xF7, undefined 0xF9/0xFD, and 0xFF (Reset).
                else -> return null
            }
        }

        return GatedMessage(copy)
    }

    private fun hasValidDataBytes(bytes: ByteArray, start: Int, count: Int): Boolean {
        if (start + count > bytes.size) return false
        for (idx in start until start + count) {
            if ((bytes[idx].toInt() and 0xFF) >= 0x80) return false
        }
        return true
    }

    /** Returns the index of the closing `0xF7`, or `null` if truncated or interrupted by any status/realtime byte. */
    private fun findValidSysExEnd(bytes: ByteArray, start: Int): Int? {
        for (idx in start + 1 until bytes.size) {
            val b = bytes[idx].toInt() and 0xFF
            if (b == 0xF7) return idx
            if (b >= 0x80) return null
        }
        return null
    }

    private fun isAllowedSysEx(bytes: ByteArray, start: Int, endExclusive: Int, srAllowed: Boolean): Boolean {
        if (matchesAny(bytes, start, endExclusive, IDENTITY_ALLOWLIST)) return true
        return srAllowed && matchesAny(bytes, start, endExclusive, SCREEN_READER_ALLOWLIST)
    }

    private fun matchesAny(
        bytes: ByteArray,
        start: Int,
        endExclusive: Int,
        candidates: Array<ByteArray>,
    ): Boolean {
        val len = endExclusive - start
        for (candidate in candidates) {
            if (candidate.size != len) continue
            var same = true
            for (j in 0 until len) {
                if (bytes[start + j] != candidate[j]) {
                    same = false
                    break
                }
            }
            if (same) return true
        }
        return false
    }

    companion object {
        private val IDENTITY_SHORT = byteArrayOf(
            0xF0.toByte(), 0x00, 0x32, 0x45, 0x00, 0x00, 0x00, 0x40, 0x7F, 0xF7.toByte(),
        )
        private val IDENTITY_FULL = byteArrayOf(
            0xF0.toByte(), 0x00, 0x32, 0x45, 0x08, 0x00, 0x00, 0x40, 0x00, 0x7E, 0x01, 0xF7.toByte(),
        )
        private val SCREEN_READER_HELLO = byteArrayOf(
            0xF0.toByte(), 0x7D, 0x53, 0x52, 0x01, 0x01, 0xF7.toByte(),
        )
        private val SCREEN_READER_BYE = byteArrayOf(
            0xF0.toByte(), 0x7D, 0x53, 0x52, 0x02, 0x00, 0xF7.toByte(),
        )
        private val SCREEN_READER_WHERE = byteArrayOf(
            0xF0.toByte(), 0x7D, 0x53, 0x52, 0x03, 0x00, 0xF7.toByte(),
        )

        private val IDENTITY_ALLOWLIST = arrayOf(IDENTITY_SHORT, IDENTITY_FULL)
        private val SCREEN_READER_ALLOWLIST = arrayOf(SCREEN_READER_HELLO, SCREEN_READER_BYE, SCREEN_READER_WHERE)

        fun identityShortQuery(): ByteArray = IDENTITY_SHORT.copyOf()
        fun identityFullQuery(): ByteArray = IDENTITY_FULL.copyOf()
        fun screenReaderHello(): ByteArray = SCREEN_READER_HELLO.copyOf()
        fun screenReaderBye(): ByteArray = SCREEN_READER_BYE.copyOf()
        fun screenReaderWhere(): ByteArray = SCREEN_READER_WHERE.copyOf()
    }
}
