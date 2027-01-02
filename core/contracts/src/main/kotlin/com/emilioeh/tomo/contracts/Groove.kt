package com.emilioeh.tomo.contracts

import kotlinx.serialization.Serializable

/**
 * The eight tracks, in the order of the loops: part n uses the loop, the loudness and the mute of `TrackDoc` n. The first
 * five are always there and are what they are called. The others are only there once he adds them, and each is like one of
 * the first five: [PartDoc.like].
 */
@Serializable enum class GroovePart { DRUMS, BASS, RHYTHM, LEAD, SAMPLES, SIXTH, SEVENTH, EIGHTH }

@Serializable enum class PartPlayer { PHONE, FM1 }

/** How a take is played back. The saved timing never changes, so going back to AS_PLAYED is exact. */
@Serializable enum class Feel { AS_PLAYED, A_LITTLE_TIGHTER, TIGHT, SWUNG }

/** Which beats notes are pulled onto. AUTO finds out for each beat what he meant, threes too. */
@Serializable enum class QuantizeTo { OFF, AUTO, QUARTER, EIGHTH, SIXTEENTH }

/** How a whole track sits on the beat. Like [Feel] it changes only what is heard: every note keeps the place where it was played. */
@Serializable data class Quantize(
    val to: QuantizeTo = QuantizeTo.OFF,
    val triplets: Boolean = false, // three where there are two, for the sizes
    val strength: Int = 100, // how much of the way, 0..100
)

/** A place in the jam's key: scale step 0..6, or the note a half step above it. Octave 0 is the one the Play pads start in. */
@Serializable data class KeyPlace(val step: Int, val octave: Int = 0, val halfUp: Boolean = false)

/** root 0 = C .. 11 = B. Notes are kept as places, so a new key moves them all along. */
@Serializable data class JamKey(val root: Int = 0, val minor: Boolean = false) {
    /** The MIDI note at [place]. */
    fun note(place: KeyPlace): Int = lowest + 12 * place.octave + steps[place.step] + if (place.halfUp) 1 else 0

    /** Every MIDI note has exactly one place in every key. */
    fun place(note: Int): KeyPlace {
        val above = note - lowest
        val inOctave = above.mod(12)
        val step = steps.indexOfLast { it <= inOctave }
        return KeyPlace(step, above.floorDiv(12), halfUp = steps[step] != inOctave)
    }

    // The nearest one to middle C, so that changing the key moves notes by half an octave at most.
    private val lowest get() = if (root > 6) 48 + root else 60 + root
    private val steps get() = if (minor) MINOR else MAJOR

    private companion object {
        val MAJOR = intArrayOf(0, 2, 4, 5, 7, 9, 11)
        val MINOR = intArrayOf(0, 2, 3, 5, 7, 8, 10)
    }
}

/**
 * One note. [beat] counts quarter notes from the pattern's first beat and is where it was really played,
 * fraction included; never a step number. It lies in 0 until the pattern's length.
 *
 * Drums set [drum]. Bass, Rhythm and Lead set [place], and for a chord it is the root, with [chord]. Samples set [sound],
 * the number of its pad, and [place] too when it was played as a tune on the keys.
 */
@Serializable data class GrooveNote(
    val beat: Double,
    val beats: Double, // how long it is held
    val velocity: Int = 100, // 1..127
    val drum: DrumVoice? = null,
    val place: KeyPlace? = null,
    val chord: ChordQuality? = null,
    val sound: Int? = null,
)

/** One chord of a progression that may leave the key: its root is [up] half tones above the key's own note, 0..11, and it lasts [beats]. */
@Serializable data class ChordStep(val up: Int, val quality: ChordQuality, val beats: Int = 4)

/** What came in between starting and stopping. Undo takes the newest one out. */
@Serializable data class GrooveTake(
    val notes: List<GrooveNote>,
    val feel: Feel = Feel.AS_PLAYED,
    val tapped: Boolean = false, // tapped in as steps, so already on the beat
    /** Which step of the key the chord of the progression stood on while he played, for each half bar of four bars; plus 10 when it lies a half tone lower. Empty without one. */
    val on: List<Int> = emptyList(),
    /** The same for a progression of [ChordStep]s, which says more than a step of the key: the chords of those four bars, one after the other. Then [on] is empty. */
    val over: List<ChordStep> = emptyList(),
    /** With [over]: the key was a minor one then. The notes go along when he changes that, and this says from where. */
    val overMinor: Boolean = false,
)

/** One part under one letter. It repeats inside the jam's length. */
@Serializable data class GroovePattern(
    val bars: Int = 1, // 1, 2 or 4
    val takes: List<GrooveTake> = emptyList(),
    val beatsInThrees: List<Int> = emptyList(), // beats he set to three squares himself
)

/**
 * A part holds notes or a recording. While `TrackDoc` with the same index has sound, that plays in every letter,
 * and notes kept here wait for Undo.
 */
@Serializable data class PartDoc(
    val part: GroovePart,
    val player: PartPlayer = PartPlayer.PHONE,
    val sound: String? = null, // a sound's name from :core:audio; null is the part's first one
    val patterns: List<GroovePattern> = emptyList(), // A, B, C, D; a missing letter is empty
    val like: GroovePart? = null, // what a track he added is like; null for one that is not there, and for the first five
    val squares: Int = 4, // how many steps a beat has for him to tap: 1, 2, 4, 8 or 3; it says nothing about the notes
    val octave: Int = 0, // how many octaves higher the whole part is heard than its notes say
    val name: String? = null, // his own word for it; null is what it is always called
    /** All of what he made himself and the part plays, so a jam never needs the one he kept. Null while [sound] is as it was made. */
    val own: OwnSound? = null,
    /** Under every letter. Null: he never picked one, and each take is heard as its [Feel] says. Otherwise a feel only says whether it swings. */
    val quantize: Quantize? = null,
)

@Serializable data class GrooveDoc(
    val key: JamKey = JamKey(),
    val letter: Int = 0, // 0 = A .. 3 = D
    val parts: List<PartDoc> = GroovePart.entries.map { PartDoc(it) },
    val swing: Double = .6, // where in a beat its second half starts, for the takes that are Swung
    /** The letters one after the other, each for one round of the jam: 0 = A .. 3 = D. Empty without a song. */
    val song: List<Int> = emptyList(),
    /** A progression that goes round, four bars long. Empty without one, and for four pads of the key, which `SessionDoc.fx` has. */
    val chords: List<ChordStep> = emptyList(),
)
