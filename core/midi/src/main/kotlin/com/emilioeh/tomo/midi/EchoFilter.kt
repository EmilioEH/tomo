package com.emilioeh.tomo.midi

import com.emilioeh.tomo.profiles.FomniKeys

/**
 * Suppresses MIDI loopback echoes from the FM-1 (design spec, Section 3).
 *
 * - Exact 2–3 byte channel messages sent within the last 200 ms are dropped.
 * - On FoMni-1 ([fomniMode] = true), a strum/Ch 1 note-on opens a 200 ms suppress window for
 *   incoming Ch 1 note-ons, and a Ch 2 chord note-on opens a 200 ms suppress window for incoming
 *   Ch 2 note-ons. Channel 10 is never suppressed. Note-offs with no sounding note are ignored.
 */
class EchoFilter(
    private val windowNanos: Long = DEFAULT_WINDOW_NANOS,
) {
    private data class ShortKey(val status: Int, val data1: Int, val data2: Int)
    private data class NoteKey(val channel: Int, val note: Int)

    private val recentOutgoing = HashMap<ShortKey, Long>()
    private val soundingIncoming = HashSet<NoteKey>()

    @Volatile
    var fomniMode: Boolean = false

    private var suppressCh1UntilNanos: Long = Long.MIN_VALUE
    private var suppressCh2UntilNanos: Long = Long.MIN_VALUE
    private var writesSincePrune: Int = 0

    fun recordOutgoing(bytes: ByteArray, nanos: Long) {
        forEachChannelMessage(bytes) { status, data1, data2 ->
            val key = ShortKey(status, data1, data2)
            recentOutgoing[key] = nanos

            if (fomniMode) {
                val type = status and 0xF0
                val channel = (status and 0x0F) + 1
                if (type == 0x90 && data2 > 0) {
                    val isFomniStrumKey = channel == 3 && data1 in FomniKeys.WHITE_KEY_NOTES
                    if (channel == 1 || isFomniStrumKey) {
                        suppressCh1UntilNanos = maxOf(suppressCh1UntilNanos, nanos + windowNanos)
                    } else if (channel == 2) {
                        suppressCh2UntilNanos = maxOf(suppressCh2UntilNanos, nanos + windowNanos)
                    }
                }
            }
        }
        if (++writesSincePrune >= 64 || recentOutgoing.size > 256) {
            prune(nanos)
            writesSincePrune = 0
        }
    }

    /** Returns `true` if the incoming channel message should be forwarded, or `false` to drop it as echo. */
    fun shouldAcceptIncoming(status: Int, data1: Int, data2: Int, nanos: Long): Boolean {
        if (status !in 0x80..0xEF) return true

        val type = status and 0xF0
        val channel = (status and 0x0F) + 1
        val isNoteOn = type == 0x90 && data2 > 0
        val isNoteOff = type == 0x80 || (type == 0x90 && data2 == 0)

        // On FoMni-1, Channel 10 (drums) is never suppressed by echo windows.
        if (fomniMode && channel == 10) {
            if (isNoteOn) {
                soundingIncoming.add(NoteKey(channel, data1))
                return true
            }
            if (isNoteOff) {
                return soundingIncoming.remove(NoteKey(channel, data1))
            }
            return true
        }

        // Letting go of a key that is down is never an echo to drop: the note would hang.
        if (isNoteOff && soundingIncoming.remove(NoteKey(channel, data1))) return true

        val lastSent = recentOutgoing[ShortKey(status, data1, data2)]
        if (lastSent != null) {
            val delta = nanos - lastSent
            if (delta >= -LOOKAHEAD_TOLERANCE_NANOS && delta <= windowNanos) {
                return false
            }
        }

        if (fomniMode) {
            if (isNoteOn) {
                if (channel == 1 && nanos <= suppressCh1UntilNanos) return false
                if (channel == 2 && nanos <= suppressCh2UntilNanos) return false
            }
            if (isNoteOff) return false
        }

        if (isNoteOn) soundingIncoming.add(NoteKey(channel, data1))
        return true
    }

    /** Keys that are down on the FM-1 itself, echoes left out. */
    fun forEachSounding(action: (channel: Int, note: Int) -> Unit) {
        for (key in soundingIncoming) action(key.channel, key.note)
    }

    fun reset() {
        recentOutgoing.clear()
        soundingIncoming.clear()
        suppressCh1UntilNanos = Long.MIN_VALUE
        suppressCh2UntilNanos = Long.MIN_VALUE
        writesSincePrune = 0
    }

    private fun prune(nowNanos: Long) {
        val it = recentOutgoing.entries.iterator()
        while (it.hasNext()) {
            val entry = it.next()
            if (nowNanos - entry.value > windowNanos) {
                it.remove()
            }
        }
    }

    companion object {
        const val DEFAULT_WINDOW_NANOS: Long = 200_000_000L
        const val LOOKAHEAD_TOLERANCE_NANOS: Long = 100_000_000L
    }
}

internal inline fun forEachChannelMessage(
    bytes: ByteArray,
    action: (status: Int, data1: Int, data2: Int) -> Unit,
) {
    var i = 0
    while (i < bytes.size) {
        val status = bytes[i].toInt() and 0xFF
        when {
            status in 0xC0..0xDF -> {
                if (i + 1 >= bytes.size) return
                val d1 = bytes[i + 1].toInt() and 0xFF
                action(status, d1, -1)
                i += 2
            }
            status in 0x80..0xEF -> {
                if (i + 2 >= bytes.size) return
                val d1 = bytes[i + 1].toInt() and 0xFF
                val d2 = bytes[i + 2].toInt() and 0xFF
                action(status, d1, d2)
                i += 3
            }
            status == 0xF0 -> {
                val end = (i + 1 until bytes.size).firstOrNull { (bytes[it].toInt() and 0xFF) == 0xF7 } ?: return
                i = end + 1
            }
            status == 0xF1 || status == 0xF3 -> i += 2
            status == 0xF2 -> i += 3
            else -> i += 1
        }
    }
}
