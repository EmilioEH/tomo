package com.emilioeh.tomo.midi

import com.emilioeh.tomo.contracts.FirmwareId
import com.emilioeh.tomo.profiles.FomniKeys
import com.emilioeh.tomo.profiles.KEY_LIGHTS
import com.emilioeh.tomo.profiles.drumChannelOf

/** What a message means on one firmware, where the same note can be a pitch, a key or a light. */
internal class MidiWords(private val firmware: FirmwareId) {
    private val drums = drumChannelOf(firmware)

    /** False for notes that are something else than a pitch, so they make no chord. */
    fun hasPitch(channel: Int, note: Int): Boolean = when {
        firmware == FirmwareId.FOMNI -> channel == 2 // 1 and 3 are strings, keys and bass
        firmware == FirmwareId.LOOM8 && channel == 11 -> false
        firmware == FirmwareId.STOCK_V16 && note < KEY_LIGHTS -> false
        else -> channel != drums
    }

    /**
     * One short line for the "what just happened" ticker: `C4 E4 G4`, `Snare`, `Knob 74: 54`.
     * Null for what would only make noise there: notes let go, clock ticks, lights and Tomo's own questions.
     */
    fun of(bytes: ByteArray): String? {
        val notes = StringBuilder()
        var other: String? = null
        forEachChannelMessage(bytes) { status, data1, data2 ->
            val words = of(status, data1, data2)
            if (words != null) {
                if (status and 0xF0 == 0x90) {
                    if (notes.isNotEmpty()) notes.append(' ')
                    notes.append(words)
                } else {
                    other = words
                }
            }
        }
        if (notes.isNotEmpty()) return notes.toString()
        if (other != null) return other
        return if (bytes.size == 1) of(bytes[0].toInt() and 0xFF, -1, -1) else null
    }

    fun of(status: Int, data1: Int, data2: Int): String? = when {
        status == 0xFA -> "Start"
        status == 0xFB -> "Continue"
        status == 0xFC -> "Stop"
        status !in 0x80..0xEF -> null
        status and 0xF0 == 0x90 -> if (data2 > 0) struckWord((status and 0x0F) + 1, data1) else null
        status and 0xF0 == 0xB0 && data1 < FIRST_CHANNEL_MODE_CC -> "Knob $data1: $data2"
        status == SONG_PROGRAM && firmware == FirmwareId.LOOM8 -> "Scene ${data1 + 1}"
        status and 0xF0 == 0xC0 -> "Program ${data1 + 1}"
        else -> null
    }

    private fun struckWord(channel: Int, note: Int): String? = when {
        channel == drums -> drumWord(note)
        firmware == FirmwareId.FOMNI && channel == 3 && note in FomniKeys.WHITE_KEY_NOTES ->
            "String ${FomniKeys.WHITE_KEY_NOTES.indexOf(note) + 1}"
        firmware == FirmwareId.LOOM8 && channel == 11 -> "Throw"
        firmware == FirmwareId.STOCK_V16 && note < KEY_LIGHTS -> null
        else -> noteWord(note)
    }
}

private fun noteWord(note: Int): String = NOTE_NAMES[note.mod(12)] + (note / 12 - 1)

private fun drumWord(note: Int): String = when (note) {
    36 -> "Kick"
    38 -> "Snare"
    39 -> "Clap"
    42 -> "Closed hat"
    else -> "Drum $note"
}

private const val SONG_PROGRAM = 0xCA
private const val FIRST_CHANNEL_MODE_CC = 120
private val NOTE_NAMES = listOf("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B")
