package com.emilioeh.tomo.play

import com.emilioeh.tomo.contracts.Chord
import com.emilioeh.tomo.contracts.ChordQuality

/** In the order they are drawn: each of the first three has its minor partner right below it. */
val CHORD_PADS: List<Chord> = listOf(
    Chord(5, ChordQuality.MAJOR),
    Chord(0, ChordQuality.MAJOR),
    Chord(7, ChordQuality.MAJOR),
    Chord(10, ChordQuality.MAJOR),
    Chord(2, ChordQuality.MINOR),
    Chord(9, ChordQuality.MINOR),
    Chord(4, ChordQuality.MINOR),
    Chord(7, ChordQuality.SEVENTH),
)

const val SCALE_PADS = 8

/** LOOM-8's live effects, in the order of their notes. */
val THROWS = listOf("Mute", "Warble", "Stutter", "Pan", "Repeat", "Echo", "Octave", "Build", "Chop", "Floor", "Ring", "Jumble")

private val FLAT_NAMES = listOf("C", "Db", "D", "Eb", "E", "F", "Gb", "G", "Ab", "A", "Bb", "B")
private val SHARP_NAMES = listOf("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B")
private val ROOT_NAMES = listOf("C", "Db", "D", "Eb", "E", "F", "F#", "G", "Ab", "A", "Bb", "B")

/** As written on a pad: `F`, `Fm`, `F7`, `Fm7`. */
val Chord.name: String
    get() = ROOT_NAMES[root] + quality.written

val ChordQuality.written: String
    get() = when (this) {
        ChordQuality.MAJOR -> ""
        ChordQuality.MINOR -> "m"
        ChordQuality.SEVENTH -> "7"
        ChordQuality.MINOR_SEVENTH -> "m7"
        ChordQuality.SIXTH -> "6"
        ChordQuality.MINOR_SIXTH -> "m6"
        ChordQuality.NINTH -> "9"
        ChordQuality.MINOR_NINTH -> "m9"
        ChordQuality.SUS, ChordQuality.MINOR_SUS -> "sus"
        ChordQuality.MAJOR_SEVENTH -> "maj7"
        ChordQuality.MAJOR_SEVENTH_NINTH -> "maj9"
        ChordQuality.MAJOR_SHARP_ELEVENTH -> "maj7#11"
        ChordQuality.SIXTH_NINTH -> "6/9"
        ChordQuality.MINOR_SEVENTH_NINTH -> "m9"
        ChordQuality.MINOR_ELEVENTH -> "m11"
        ChordQuality.MINOR_SIXTH_NINTH -> "m6/9"
        ChordQuality.HALF_DIMINISHED -> "m7b5"
        ChordQuality.DIMINISHED -> "dim7"
        ChordQuality.SEVENTH_NINTH -> "9"
        ChordQuality.THIRTEENTH -> "13"
        ChordQuality.SEVENTH_SUS -> "9sus"
        ChordQuality.SEVENTH_SHARP_ELEVENTH -> "7#11"
        ChordQuality.SEVENTH_SHARP_FIFTH -> "7#5"
        ChordQuality.SEVENTH_FLAT_NINTH -> "7b9"
        ChordQuality.ALTERED -> "7alt"
    }

/** As read out loud. */
val Chord.spoken: String
    get() = spokenNote(ROOT_NAMES[root]) + when (quality) {
        ChordQuality.MAJOR -> " major"
        ChordQuality.MINOR -> " minor"
        ChordQuality.SEVENTH -> " seventh"
        ChordQuality.MINOR_SEVENTH -> " minor seventh"
        ChordQuality.SIXTH -> " sixth"
        ChordQuality.MINOR_SIXTH -> " minor sixth"
        ChordQuality.NINTH -> " ninth"
        ChordQuality.MINOR_NINTH -> " minor ninth"
        ChordQuality.SUS, ChordQuality.MINOR_SUS -> " suspended"
        ChordQuality.MAJOR_SEVENTH -> " major seventh"
        ChordQuality.MAJOR_SEVENTH_NINTH -> " major ninth"
        ChordQuality.MAJOR_SHARP_ELEVENTH -> " major seventh, sharp eleven"
        ChordQuality.SIXTH_NINTH -> " six nine"
        ChordQuality.MINOR_SEVENTH_NINTH -> " minor ninth"
        ChordQuality.MINOR_ELEVENTH -> " minor eleventh"
        ChordQuality.MINOR_SIXTH_NINTH -> " minor six nine"
        ChordQuality.HALF_DIMINISHED -> " half diminished"
        ChordQuality.DIMINISHED -> " diminished"
        ChordQuality.SEVENTH_NINTH -> " ninth"
        ChordQuality.THIRTEENTH -> " thirteenth"
        ChordQuality.SEVENTH_SUS -> " ninth, suspended"
        ChordQuality.SEVENTH_SHARP_ELEVENTH -> " seventh, sharp eleven"
        ChordQuality.SEVENTH_SHARP_FIFTH -> " seventh, sharp five"
        ChordQuality.SEVENTH_FLAT_NINTH -> " seventh, flat nine"
        ChordQuality.ALTERED -> " altered seventh"
    }

fun spokenNote(name: String): String = name.replace("b", " flat").replace("#", " sharp")

/** What a second button does to a chord while he plays it. */
enum class Flavor(val word: String, val spoken: String) {
    SUS("sus", "Suspended flavor"), SIXTH("6", "Sixth flavor"), SEVENTH("7", "Seventh flavor"), NINTH("9", "Ninth flavor")
}

fun ChordQuality.with(flavor: Flavor?): ChordQuality = if (flavor != null && isRich) richWith(flavor) else when (flavor) {
    null -> this
    Flavor.SUS -> if (minor) ChordQuality.MINOR_SUS else ChordQuality.SUS
    Flavor.SIXTH -> if (minor) ChordQuality.MINOR_SIXTH else ChordQuality.SIXTH
    Flavor.SEVENTH -> if (minor) ChordQuality.MINOR_SEVENTH else ChordQuality.SEVENTH
    Flavor.NINTH -> if (minor) ChordQuality.MINOR_NINTH else ChordQuality.NINTH
}

/** The note a string plays on a firmware that only knows keys: the chord's notes, one after the other, upwards. */
internal fun Chord.stringNote(string: Int): Int {
    val steps = quality.steps
    val lowest = if (root > 6) 48 + root else 60 + root
    return lowest + steps[string % steps.size] + 12 * (string / steps.size)
}

enum class Scale(val word: String, val steps: List<Int>) {
    MAJOR("major", listOf(0, 2, 4, 5, 7, 9, 11)),
    MINOR("minor", listOf(0, 2, 3, 5, 7, 8, 10)),
}

data class Key(val root: Int, val scale: Scale) {
    val rootName: String get() = names[root]
    val name: String get() = "$rootName ${scale.word}"
    val spoken: String get() = "${spokenNote(rootName)} ${scale.word}"

    /** Pad 0 is the key's own note near middle C, pad 7 the same note an octave up. */
    fun note(pad: Int): Int {
        val lowest = if (root > 6) 48 + root else 60 + root
        return lowest + scale.steps[pad % 7] + 12 * (pad / 7)
    }

    fun label(pad: Int): String = nameOf(note(pad))
    fun nameOf(note: Int): String = names[note.mod(12)]

    operator fun contains(note: Int): Boolean = (note - root).mod(12) in scale.steps

    /** Sharps or flats, whichever this key is usually written with. */
    private val names: List<String>
        get() {
            val asMajor = if (scale == Scale.MINOR) (root + 3) % 12 else root
            return if (asMajor in FLAT_KEYS) FLAT_NAMES else SHARP_NAMES
        }

    companion object {
        private val FLAT_KEYS = setOf(5, 10, 3, 8, 1) // F, Bb, Eb, Ab, Db
    }
}
