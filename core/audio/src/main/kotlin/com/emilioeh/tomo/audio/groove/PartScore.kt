package com.emilioeh.tomo.audio.groove

import com.emilioeh.tomo.audio.EngineCommand
import com.emilioeh.tomo.contracts.Chord
import com.emilioeh.tomo.contracts.GrooveNote
import com.emilioeh.tomo.contracts.GroovePart
import com.emilioeh.tomo.contracts.GroovePattern
import com.emilioeh.tomo.contracts.JamKey

/** What a part plays from now on, from the very next note. Null or no notes leaves it empty. */
class SetPartNotes(val part: GroovePart, val notes: PartScore?) : EngineCommand

/**
 * A note played by hand with the part's own sound: [pitch] is a MIDI note, or for Drums the drum's place in `DrumVoice`.
 * Velocity 0 lets go. It is heard whatever the part's own notes do, and Tape Stop leaves it alone.
 */
class PlayPart(val part: GroovePart, val pitch: Int, val chord: Chord?, val velocity: Int) : EngineCommand

/** A pattern worked out for the audio thread: plain numbers, in the order in which they are heard. Never changes. */
class PartScore private constructor(val part: GroovePart, internal val beats: Double, heard: List<HeardNote>, key: JamKey) {
    private val notes = heard.map { it.note }
    val size = notes.size
    internal val at = DoubleArray(size) { heard[it].beat }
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
            val notes = pattern.timing().notes.filter { (_, note) -> note.beat >= 0 && note.beat < beats && if (part == GroovePart.DRUMS) note.drum != null else note.drum == null && note.place?.step in 0..6 }
            return PartScore(part, beats, notes.sortedBy { it.beat }, key)
        }
    }
}
