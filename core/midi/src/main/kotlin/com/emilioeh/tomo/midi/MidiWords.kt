package com.emilioeh.tomo.midi

/**
 * One short line for the "what just happened" ticker: `C4 E4 G4`, `Snare`, `Knob 74: 54`.
 * Null for what would only make noise there: notes let go, clock ticks and Tomo's own questions.
 */
internal fun midiWords(bytes: ByteArray): String? {
    val notes = StringBuilder()
    var other: String? = null
    forEachChannelMessage(bytes) { status, data1, data2 ->
        val words = shortWords(status, data1, data2)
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
    return if (bytes.size == 1) shortWords(bytes[0].toInt() and 0xFF, -1, -1) else null
}

internal fun shortWords(status: Int, data1: Int, data2: Int): String? = when {
    status == 0xFA -> "Start"
    status == 0xFB -> "Continue"
    status == 0xFC -> "Stop"
    status !in 0x80..0xEF -> null
    status and 0xF0 == 0x90 && data2 > 0 -> if (status == DRUM_NOTE_ON) drumWord(data1) else noteWord(data1)
    status and 0xF0 == 0xB0 && data1 < FIRST_CHANNEL_MODE_CC -> "Knob $data1: $data2"
    status and 0xF0 == 0xC0 -> "Program ${data1 + 1}"
    else -> null
}

private fun noteWord(note: Int): String = NOTE_NAMES[note.mod(12)] + (note / 12 - 1)

private fun drumWord(note: Int): String = when (note) {
    36 -> "Kick"
    38 -> "Snare"
    39 -> "Clap"
    42 -> "Closed hat"
    else -> "Drum $note"
}

private const val DRUM_NOTE_ON = 0x99
private const val FIRST_CHANNEL_MODE_CC = 120
private val NOTE_NAMES = listOf("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B")
