package com.emilioeh.tomo.audio.groove

import com.emilioeh.tomo.audio.EngineCommand
import com.emilioeh.tomo.audio.sampler.ITS_PAD
import com.emilioeh.tomo.audio.sampler.SLOTS
import com.emilioeh.tomo.contracts.Chord
import com.emilioeh.tomo.contracts.DrumVoice
import com.emilioeh.tomo.contracts.GrooveNote
import com.emilioeh.tomo.contracts.GroovePart
import com.emilioeh.tomo.contracts.GroovePattern
import com.emilioeh.tomo.contracts.JamKey
import com.emilioeh.tomo.contracts.Quantize
import com.emilioeh.tomo.contracts.KeyPlace

/** What a part plays from now on, from the very next note. Null or no notes leaves it empty. */
class SetPartNotes(val part: GroovePart, val notes: PartScore?) : EngineCommand

/** Whether the phone plays [part]'s looping notes. False silences the phone lane while keeping playback running for the FM-1. */
data class SetPartPlayer(val part: GroovePart, val onPhone: Boolean) : EngineCommand

/** Swaps the scores of all parts at [atBeat] on the transport clock. Null [scores] cancels any waiting swap. */
class QueuePartsAt(val atBeat: Double, val scores: List<PartScore?>?) : EngineCommand

/**
 * A note played by hand with the part's own sound: [pitch] is a MIDI note, or for Drums the drum's place in `DrumVoice`,
 * or for Samples what [soundPitch] says.
 * Velocity 0 lets go. It is heard whatever the part's own notes do, and a finger on the tape leaves it alone. Only a chord wants to know
 * the track's [octaves], because it finds its own place.
 */
class PlayPart(val part: GroovePart, val pitch: Int, val chord: Chord?, val velocity: Int, val octaves: Int = 0) : EngineCommand

/** In a [PartScore]: the first of his own sounds. The number goes on with [KEY_STEP] for each key it can be played on. */
internal const val SOUND_PITCH = 1_000
private const val KEY_STEP = 64

/** One of his sounds as [PlayPart] and a [PartScore] want it. [key] is a MIDI note, or [ITS_PAD]. */
fun soundPitch(slot: Int, key: Int = ITS_PAD): Int = SOUND_PITCH + slot + (key + 1) * KEY_STEP
internal fun slotIn(pitch: Int) = (pitch - SOUND_PITCH) % KEY_STEP
internal fun keyIn(pitch: Int) = (pitch - SOUND_PITCH) / KEY_STEP - 1

/**
 * A Drums note without a drum is one of his own sounds. Its place then says which: far above any note that can be
 * heard, seven to an octave.
 */
fun soundPlace(slot: Int) = KeyPlace(slot % 7, SOUND_OCTAVE + slot / 7)
val KeyPlace.soundSlot: Int? get() = ((octave - SOUND_OCTAVE) * 7 + step).takeIf { it in 0 until SLOTS && !halfUp }
private const val SOUND_OCTAVE = 100

/** The MIDI notes of a chord near middle C, matching PlayModel's voicing, or some [octaves] away. A jazz one lies as a hand plays it. */
fun Chord.midiNotes(octaves: Int = 0): IntArray {
    leanHand()?.let { hand -> return IntArray(hand.size) { hand[it] + 12 * octaves } }
    val lowest = (if (root > 6) 48 + root else 60 + root) + 12 * octaves
    // A ninth lies on top, where it rings instead of rubbing.
    val steps = quality.steps.map { if (it in 1..2) it + 12 else it }.sorted()
    return IntArray(steps.size) { lowest + steps[it] }
}

/** A pattern worked out for the audio thread: plain numbers, in the order in which they are heard. Never changes. */
class PartScore private constructor(/** One of the first five. */ val kind: GroovePart, internal val beats: Double, heard: List<HeardNote>, key: JamKey, /** How far the whole track is moved. */ internal val octaves: Int) {
    private val notes = heard.map { it.note }
    val size = notes.size
    internal val at = DoubleArray(size) { heard[it].beat }
    internal val long = DoubleArray(size) { notes[it].beats.coerceAtLeast(SHORTEST) }
    internal val velocity = IntArray(size) { notes[it].velocity.coerceIn(1, 127) }

    /** A drum's place in `DrumVoice`, one of his sounds from [SOUND_PITCH] on, or a MIDI note. */
    internal val pitch = IntArray(size) { i ->
        val note = notes[i]
        when (kind) {
            GroovePart.DRUMS -> note.drum?.ordinal ?: soundPitch(note.place!!.soundSlot!!)
            GroovePart.SAMPLES -> soundPitch(note.sound!!, note.place?.let { key.note(it).coerceIn(0, 127) } ?: ITS_PAD)
            else -> heardIn(octaves, key.note(note.place!!)).coerceIn(0, 127)
        }
    }

    /** Some of its notes are his own sounds, which only the phone has. */
    internal val hasSounds = kind == GroovePart.SAMPLES || kind == GroovePart.DRUMS && notes.any { it.drum == null }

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

        private fun GrooveNote.fits(kind: GroovePart) = when (kind) {
            GroovePart.DRUMS -> drum != null || (chord == null && sound == null && place?.soundSlot != null)
            GroovePart.SAMPLES -> drum == null && chord == null && sound in 0 until SLOTS && (place == null || place!!.step in 0..6)
            else -> drum == null && sound == null && place?.step in 0..6
        }

        /** Any thread but the audio thread. [kind] is one of the first five, and notes that make no sense for it are left out. With [only], so is every other drum. */
        fun of(kind: GroovePart, pattern: GroovePattern, key: JamKey, octaves: Int = 0, swing: Double = SWING, quantize: Quantize? = null, only: DrumVoice? = null): PartScore {
            val beats = pattern.bars * 4.0
            val notes = pattern.timing(swing, quantize).notes.filter { (_, note) -> note.beat >= 0 && note.beat < beats && note.fits(kind) && (only == null || note.drum == only) }
            return PartScore(kind, beats, notes.sortedBy { it.beat }, key, octaves.coerceIn(octavesOf(kind)))
        }
    }
}
