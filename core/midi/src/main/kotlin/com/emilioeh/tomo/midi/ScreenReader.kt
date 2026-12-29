package com.emilioeh.tomo.midi

/**
 * Reads what FoMni-1 and LOOM-8 say about their own screen (brief, Section 3; `announce.c`).
 * They speak only while someone says HELLO at least every five seconds.
 */
class ScreenReader {
    private var latest = ""
    private var kept = ""
    private var keptUntil = Long.MIN_VALUE

    /** The line to show at [nanos]. A warning stays up for five seconds, whatever else is said. */
    fun textAt(nanos: Long): String = if (kept.isNotEmpty() && nanos < keptUntil) kept else latest

    /** True when [sysEx] was something said about the screen. */
    fun hear(sysEx: ByteArray, nanos: Long): Boolean {
        val said = parse(sysEx) ?: return false
        if (said.keep) {
            kept = said.text
            keptUntil = nanos + KEEP_NANOS
        } else {
            latest = said.text
        }
        return true
    }

    fun reset() {
        latest = ""
        kept = ""
        keptUntil = Long.MIN_VALUE
    }

    private class Said(val text: String, val keep: Boolean)

    private fun parse(bytes: ByteArray): Said? {
        if (bytes.size < HEADER.size + 3) return null // header, command, flags, end
        if (HEADER.indices.any { bytes[it] != HEADER[it] }) return null
        if (bytes[HEADER.size].toInt() != SAY || bytes.last() != 0xF7.toByte()) return null
        val flags = bytes[HEADER.size + 1].toInt()
        val text = String(CharArray(bytes.size - HEADER.size - 3) { i ->
            val c = bytes[HEADER.size + 2 + i].toInt() and 0x7F
            if (c < 0x20 || c == 0x7F) ' ' else c.toChar()
        }).trim().take(MAX_TEXT)
        if (text.isEmpty()) return null
        return Said(text, keep = flags and FLAG_KEEP != 0)
    }

    companion object {
        const val HELLO_EVERY_MS: Long = 2_000L
        const val KEEP_NANOS: Long = 5_000_000_000L
        const val MAX_TEXT: Int = 240

        private const val SAY = 16
        private const val FLAG_KEEP = 2
        private val HEADER = byteArrayOf(0xF0.toByte(), 0x7D, 0x53, 0x52)
    }
}
