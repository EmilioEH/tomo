package com.emilioeh.tomo.audio.groove

import com.emilioeh.tomo.audio.EngineCommand
import com.emilioeh.tomo.contracts.Chord
import com.emilioeh.tomo.contracts.GrooveNote
import com.emilioeh.tomo.contracts.GroovePart
import com.emilioeh.tomo.contracts.GroovePattern
import com.emilioeh.tomo.contracts.JamKey

/** What a part plays from now on, from the very next note. Null or no notes leaves it empty. */
class SetPartNotes(val part: GroovePart, val notes: PartScore?) : EngineCommand

/** A pattern worked out for the audio thread: plain numbers, in the order in which they are heard. Never changes. */
class PartScore private constructor(val part: GroovePart, internal val beats: Double, notes: List<GrooveNote>, key: JamKey) {
    val size = notes.size
    internal val at = DoubleArray(size) { notes[it].beat }
    internal val long = DoubleArray(size) { notes[it].beats.coerceAtLeast(SHORTEST) }
    internal val velocity = IntArray(size) { notes[it].velocity.coerceIn(1, 127) }

    /** A drum's place in `DrumVoice`, or a MIDI note. */
    internal val pitch = IntArray(size) { i -> notes[i].drum?.ordinal ?: key.note(notes[i].place!!).coerceIn(0, 127) }
    internal val chord = Array(size) { i -> notes[i].chord?.let { Chord(pitch[i] % 12, it) } }

    /** How many notes start before [beat]. */
    internal fun before(beat: Double): Int {
        var low = 0
        var high = size
        while (low < high) {
            val middle = (low + high) / 2
            if (at[middle] < beat) low = middle + 1 else high = middle
        }
        return low
    }

    companion object {
        private const val SHORTEST = 1 / 32.0

        /** Any thread but the audio thread. Notes that make no sense for this part are left out. */
        fun of(part: GroovePart, pattern: GroovePattern, key: JamKey): PartScore {
            val beats = pattern.bars * 4.0
            val notes = pattern.takes.flatMap { it.notes }.filter { it.beat >= 0 && it.beat < beats && if (part == GroovePart.DRUMS) it.drum != null else it.drum == null && it.place?.step in 0..6 }
            return PartScore(part, beats, notes.sortedBy { it.beat }, key)
        }
    }
}
