package com.emilioeh.tomo.audio.synth

import com.emilioeh.tomo.audio.NoteSource
import com.emilioeh.tomo.audio.SAMPLE_RATE

/** The basic shapes a synthesizer starts from. */
internal enum class Wave { SAW, PULSE, TRIANGLE, SINE }

/**
 * One tone generator, or several slightly out of tune with each other.
 *
 * @property semitones how far above the note
 * @property copies how many sound together
 * @property detune how far apart the outermost copies are, in hundredths of a semitone
 * @property wide 0 to 1: how far apart the copies are between left and right
 * @property pulse how much of each round a pulse is up
 * @property sway how much [pulse] moves back and forth, slowly
 */
internal class Oscillator(
    val wave: Wave,
    val level: Double,
    val semitones: Double = 0.0,
    val copies: Int = 1,
    val detune: Double = 0.0,
    val wide: Double = 0.0,
    val pulse: Double = 0.5,
    val sway: Double = 0.0,
)

/** One tone that shakes another so fast that it changes its color: what the electric pianos of the 1980s did. Times as in [Shape]. */
internal class Shaken(
    val ratio: Double,
    val level: Double,
    val ring: Double,
    val byRatio: Double,
    /** How hard it is shaken at first, and how much of that stays. */
    val depth: Double,
    val depthRing: Double,
    val depthStays: Double = 0.0,
    /** How much more a hard touch shakes it. */
    val hardness: Double = 0.6,
    /** Hundredths of a semitone. Turns the other way on the other side. */
    val detune: Double = 0.0,
)

/** How something comes and goes, in seconds. [stays] is what is left of it while the note is held. */
internal class Shape(val attack: Double, val decay: Double, val stays: Double, val release: Double)

/**
 * Takes the brightness away above [hz] and opens as [shape] says.
 *
 * @property opens how many octaves it opens
 * @property peak 0 to 1: how much it sings at the edge. From about 0.85 on it squelches
 * @property follows 0 to 1: how much higher notes open it
 * @property hardness how many octaves a hard touch opens it further
 * @property sways how many octaves it moves by itself, and how often a second
 */
internal class Brightness(
    val hz: Double,
    val opens: Double,
    val shape: Shape,
    val peak: Double = 0.1,
    val follows: Double = 0.5,
    val hardness: Double = 1.0,
    val sways: Double = 0.0,
    val swayRate: Double = 0.3,
)

/** Everything that makes one synthesizer sound. Notes only read it. */
internal class Patch(
    val oscillators: List<Oscillator> = emptyList(),
    val shaken: List<Shaken> = emptyList(),
    val hiss: Double = 0.0,
    val brightness: Brightness? = null,
    val loudness: Shape,
    val level: Double,
    /** How many semitones too high it starts, and how many seconds until that is gone. */
    val drop: Double = 0.0,
    val dropTime: Double = 0.03,
    /** Hundredths of a semitone, how often a second, and how many seconds until it sets in. */
    val vibrato: Double = 0.0,
    val vibratoRate: Double = 5.2,
    val vibratoAfter: Double = 0.35,
    /** Seconds to slide from the last note to the next. Above 0 it plays one note at a time. */
    override val glide: Double = 0.0,
    /** How hard it is pushed into the red. This is what makes a very low note audible on a phone. */
    val drive: Double = 0.0,
    /** 0 to 1: a second and third player, never quite together. */
    override val chorus: Double = 0.0,
    /** Loudness in 16 steps, sixty times a second, as an old game console did it. */
    val steps: Boolean = false,
) : NoteSource {
    override val releaseFrames = (loudness.release * 1.6 * SAMPLE_RATE).toInt().coerceAtLeast(480)
}
