package com.emilioeh.tomo.groove

import androidx.compose.ui.graphics.Color
import com.emilioeh.tomo.audio.groove.HeardNote
import com.emilioeh.tomo.audio.groove.soundPlace
import com.emilioeh.tomo.audio.groove.soundSlot
import com.emilioeh.tomo.contracts.Chord
import com.emilioeh.tomo.contracts.ChordQuality
import com.emilioeh.tomo.audio.groove.PartSound
import com.emilioeh.tomo.contracts.DrumVoice
import com.emilioeh.tomo.contracts.GrooveNote
import com.emilioeh.tomo.contracts.GroovePart
import com.emilioeh.tomo.contracts.JamKey
import com.emilioeh.tomo.contracts.KeyPlace
import com.emilioeh.tomo.play.CHORD_PADS
import com.emilioeh.tomo.play.Key
import com.emilioeh.tomo.play.Scale
import com.emilioeh.tomo.play.name
import com.emilioeh.tomo.play.spoken
import com.emilioeh.tomo.play.spokenNote
import com.emilioeh.tomo.ui.theme.Tomo

/** One thing a part can play: a drum, a note of the key, or a chord. A pad on Play live, a row on Tap steps. */
class Lane(
    val label: String,
    val spoken: String,
    val drum: DrumVoice? = null,
    val place: KeyPlace? = null,
    val chord: ChordQuality? = null,
    val sound: Int? = null,
    /** What the strings under the pad play. On Bass the pad itself is only the lowest note of it. */
    val strings: ChordQuality? = chord,
) {
    fun note(beat: Double, beats: Double) = GrooveNote(beat, beats, drum = drum, place = place, chord = chord)
    infix fun plays(note: GrooveNote) = note.drum == drum && note.place == place && note.chord == chord

    /** As the engine wants it when it is played by hand. */
    fun pitch(key: JamKey): Int = drum?.ordinal ?: sound?.let { DrumVoice.entries.size + it } ?: key.note(place!!)
}

val GroovePart.word: String
    get() = when (this) {
        GroovePart.DRUMS -> "Drums"
        GroovePart.BASS -> "Bass"
        GroovePart.RHYTHM -> "Rhythm"
        GroovePart.LEAD -> "Lead"
    }

/** In Tomo's own kit. Others have their own words, see [PartSound.pads]. */
val DrumVoice.word: String get() = PartSound.DRUM_KIT.pads[ordinal]

val Key.jam: JamKey get() = JamKey(root, minor = scale == Scale.MINOR)
val JamKey.shown: Key get() = Key(root, if (minor) Scale.MINOR else Scale.MAJOR)

/** The Play page's eight chords, moved so that they belong to this key. A minor key has the same ones as its major partner. */
fun chordsOf(key: Key): List<Chord> {
    val up = if (key.scale == Scale.MINOR) key.root + 3 else key.root
    return CHORD_PADS.map { it.copy(root = (it.root + up) % 12) }
}

/** Every part has one color, on every page. */
val GroovePart.color: Color
    get() = when (this) {
        GroovePart.DRUMS -> Tomo.Drums
        GroovePart.BASS -> Tomo.Bass
        GroovePart.RHYTHM -> Tomo.Rhythm
        GroovePart.LEAD -> Tomo.Lead
    }

/** What a part offers in this key, from low to high. */
fun lanesOf(part: GroovePart, key: Key, drumPads: List<String> = PartSound.DRUM_KIT.pads): List<Lane> = when (part) {
    GroovePart.DRUMS -> DrumVoice.entries.map { Lane(drumPads[it.ordinal], drumPads[it.ordinal], drum = it) }
    GroovePart.RHYTHM -> chordsOf(key).map { chord ->
        // Only which note it is matters: the synth finds the best octave for a chord by itself.
        Lane(chord.name, chord.spoken, place = key.jam.place(60 + chord.root).copy(octave = 0), chord = chord.quality)
    }
    else -> List(8) { pad ->
        val name = key.label(pad)
        Lane(name, spokenNote(name) + if (pad == 7) ", higher" else "", place = KeyPlace(pad % 7, pad / 7 + if (part == GroovePart.BASS) -2 else 0))
    }
}

/** How many of his own sounds lie under the drums. */
const val PAD_SOUNDS = 4

/** What lies under his fingers on Play: drums and his own sounds, or eight chords for each of the others. */
fun padsOf(part: GroovePart, key: Key, seventh: Boolean, drumPads: List<String> = PartSound.DRUM_KIT.pads, soundName: (Int) -> String?): List<Lane> {
    if (part == GroovePart.DRUMS) return lanesOf(part, key, drumPads) + List(PAD_SOUNDS) { slot -> (soundName(slot) ?: "").let { Lane(it, it.ifEmpty { "Empty sound ${slot + 1}" }, place = soundPlace(slot), sound = slot) } }
    return chordsOf(key).map { if (seventh) it.copy(quality = it.quality.withSeventh) else it }.map { chord ->
        if (part == GroovePart.BASS) {
            Lane(chord.name, "${chord.spoken}, lowest note", place = key.jam.place(LOWEST_BASS + (chord.root - LOWEST_BASS).mod(12)), strings = chord.quality)
        } else {
            Lane(chord.name, chord.spoken, place = key.jam.place(60 + chord.root).copy(octave = 0), chord = chord.quality)
        }
    }
}

/** A phone's speaker plays hardly anything below this G. */
private const val LOWEST_BASS = 31

/** How many strings lie under the pads of a part. */
val GroovePart.stringCount: Int get() = if (this == GroovePart.RHYTHM) 16 else 12

private val GroovePart.lowestString: Int
    get() = when (this) {
        GroovePart.BASS -> LOWEST_BASS
        GroovePart.LEAD -> 52
        else -> 40
    }

/** One string of a part: the chord's notes upwards, as on Tomo's harp. */
fun Chord.string(part: GroovePart, string: Int): Int {
    val steps = quality.steps
    val all = (part.lowestString..127).filter { (it - root).mod(12) in steps }
    return all[string.coerceIn(0, all.lastIndex)]
}

/** One string when all notes of the key lie on them, for a melody. */
fun Key.string(part: GroovePart, string: Int): Int {
    val lowest = if (part == GroovePart.BASS) LOWEST_BASS else if (part == GroovePart.LEAD) 60 else 48
    // The first one is the key's own note, so that he finds his way.
    val first = lowest + (root - lowest).mod(12)
    return first + scale.steps[string.coerceAtLeast(0) % 7] + 12 * (string.coerceAtLeast(0) / 7)
}

private val ChordQuality.steps: List<Int>
    get() = when (this) {
        ChordQuality.MAJOR -> listOf(0, 4, 7)
        ChordQuality.MINOR -> listOf(0, 3, 7)
        ChordQuality.SEVENTH -> listOf(0, 4, 7, 10)
        ChordQuality.MINOR_SEVENTH -> listOf(0, 3, 7, 10)
    }

private val ChordQuality.withSeventh: ChordQuality
    get() = when (this) {
        ChordQuality.MAJOR, ChordQuality.SEVENTH -> ChordQuality.SEVENTH
        ChordQuality.MINOR, ChordQuality.MINOR_SEVENTH -> ChordQuality.MINOR_SEVENTH
    }

/** The name on a note: a chord's or a note's. */
fun nameOf(note: GrooveNote, key: Key): String {
    val place = note.place ?: return note.drum?.word.orEmpty()
    place.soundSlot?.let { return "Sound ${it + 1}" }
    val pitch = key.jam.note(place)
    return note.chord?.let { Chord(pitch.mod(12), it).name } ?: key.nameOf(pitch)
}

/** A stretch of a pattern with one chord. */
class ChordSpan(val from: Double, val until: Double, val name: String, val notes: Set<Int>)

/** Which chord the Rhythm part is on, all the way round. Between two chords the first one still counts. */
fun chordSpans(rhythm: List<HeardNote>, beats: Int, key: Key): List<ChordSpan> {
    val chords = rhythm.filter { it.note.chord != null }.sortedBy { it.beat }
    if (chords.isEmpty()) return emptyList()
    fun span(chord: HeardNote, from: Double, until: Double): ChordSpan {
        val root = key.jam.note(chord.note.place!!).mod(12)
        val steps = chord.note.chord!!.steps
        return ChordSpan(from, until, nameOf(chord.note, key), steps.map { (root + it) % 12 }.toSet())
    }
    val spans = ArrayList<ChordSpan>()
    if (chords[0].beat > .1) spans += span(chords.last(), 0.0, chords[0].beat)
    chords.forEachIndexed { i, chord ->
        val same = spans.lastOrNull()?.takeIf { it.name == nameOf(chord.note, key) }
        val until = chords.getOrNull(i + 1)?.beat ?: beats.toDouble()
        spans += span(chord, same?.from ?: if (i == 0 && chord.beat <= .1) 0.0 else chord.beat, until)
        if (same != null) spans.removeAt(spans.size - 2)
    }
    return spans
}

/** The chord that belongs to a step of the key by itself. */
private fun own(step: Int, minor: Boolean) = if (minor) (if (step in listOf(2, 5, 6)) ChordQuality.MAJOR else ChordQuality.MINOR) else if (step in listOf(0, 3, 4)) ChordQuality.MAJOR else ChordQuality.MINOR

/** From sunny to moody or back: a chord that was the key's own becomes the new key's own on the same step. */
fun GrooveNote.toMode(minor: Boolean): GrooveNote {
    val place = place ?: return this
    if (chord == null || place.halfUp || chord != own(place.step, !minor)) return this
    return copy(chord = own(place.step, minor))
}
