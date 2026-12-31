package com.emilioeh.tomo.audio

import com.emilioeh.tomo.audio.groove.HisKit
import com.emilioeh.tomo.audio.groove.KitPad
import com.emilioeh.tomo.audio.groove.PartSound
import com.emilioeh.tomo.audio.recorded.Recorded
import com.emilioeh.tomo.audio.synth.Patch
import com.emilioeh.tomo.contracts.DrumVoice
import com.emilioeh.tomo.contracts.GroovePart
import kotlin.math.exp
import kotlin.math.pow

/** What he can change about a sound, each from 0 to 1. At [start] it is as Tomo made it. [id] is its name in saved jams. */
enum class ShapeKnob(val id: String, val start: Float) {
    BRIGHT("bright", .5f),
    START("start", .5f),
    LENGTH("length", .5f),
    WOBBLE("wobble", 0f),
    THICK("thick", 0f),
    SLIDE("slide", 0f),
    TONE("tone", .5f),
    PITCH("pitch", .5f);

    /** For one drum of a kit alone, on top of what all of them have. */
    fun of(drum: DrumVoice): String = "${drum.ordinal}.$id"

    companion object {
        /** The ones that do something for a part like [part]. Sliding is for one note at a time, so not for chords. */
        fun of(part: GroovePart): List<ShapeKnob> = when (part) {
            GroovePart.DRUMS -> listOf(TONE, LENGTH, PITCH)
            GroovePart.BASS, GroovePart.LEAD -> listOf(BRIGHT, START, LENGTH, WOBBLE, THICK, SLIDE)
            GroovePart.RHYTHM -> listOf(BRIGHT, START, LENGTH, WOBBLE, THICK)
            else -> emptyList()
        }

        /** Without what stands where it began, so that nothing is left of a sound that he put back. What this version does not know stays. */
        fun moved(shape: Map<String, Float>): Map<String, Float> = shape.filter { (name, value) ->
            value.isFinite() && (named(name)?.let { kotlin.math.abs(it.start - value) > .004f } ?: true)
        }

        private fun named(name: String) = name.substringAfter('.').let { id -> entries.firstOrNull { it.id == id } }
    }
}

/**
 * One of Tomo's sounds the way he shaped it, ready to be played. The sound itself stays as it is. Making one takes a moment,
 * so it is not made on the audio thread.
 */
class ShapedSound(val sound: PartSound, val shape: Map<String, Float>, /** What the drums are, where they are not those of [sound]. */ kit: HisKit? = null) {
    internal val keys: NoteSource?
    internal val strings: NoteSource?

    /** For each drum, null where it is as it was. */
    internal val drums: Array<DrumTouch?>?

    init {
        if (sound.part == GroovePart.DRUMS) {
            keys = null
            strings = null
            drums = Array(DrumVoice.entries.size) { drum -> drumTouch(DrumVoice.entries[drum], kit?.pads?.get(drum)) }
        } else {
            drums = null
            val turned = Turned(
                bright = side(ShapeKnob.BRIGHT), start = side(ShapeKnob.START), length = side(ShapeKnob.LENGTH), wobble = amount(ShapeKnob.WOBBLE),
                thick = amount(ShapeKnob.THICK), slide = if (sound.part == GroovePart.RHYTHM) 0.0 else amount(ShapeKnob.SLIDE), low = sound.part == GroovePart.BASS,
                edge = when (sound.part) { GroovePart.BASS -> 500.0; GroovePart.RHYTHM -> 1_200.0; else -> 2_000.0 },
                level = Evened.notes(sound, side(ShapeKnob.BRIGHT), side(ShapeKnob.START), side(ShapeKnob.LENGTH), amount(ShapeKnob.THICK)) * (1 + .13 * amount(ShapeKnob.WOBBLE)),
            )
            keys = sound.keys?.shaped(turned)
            strings = if (sound.strings === sound.keys) keys else sound.strings?.shaped(turned)
        }
    }

    private fun value(name: String, start: Float) = (shape[name]?.takeIf { it.isFinite() } ?: start).coerceIn(0f, 1f)
    private fun amount(knob: ShapeKnob) = value(knob.id, knob.start).toDouble()

    /** From -1 to 1, with 0 in the middle. */
    private fun side(knob: ShapeKnob) = amount(knob) * 2 - 1

    private fun drumTouch(drum: DrumVoice, pad: KitPad?): DrumTouch? {
        fun both(knob: ShapeKnob) = (side(knob) + value(knob.of(drum), .5f) * 2 - 1).coerceIn(-1.0, 1.0)
        val tone = both(ShapeKnob.TONE)
        val length = both(ShapeKnob.LENGTH)
        val pitch = both(ShapeKnob.PITCH)
        if (tone == 0.0 && length == 0.0 && pitch == 0.0) return null
        // Nobody measured a sound of his, so that one is only as loud as it comes.
        if (pad?.sample != null) return DrumTouch.of(drum, tone, length, pitch, 1.0)
        val from = pad?.from ?: drum
        return DrumTouch.of(from, tone, length, pitch, Evened.drum(pad?.kit ?: sound, from.ordinal, tone, length, pitch))
    }
}

/** Where the sliders stand: the first three from -1 to 1, with 0 for as it was made, and the others from 0 to 1. */
internal class Turned(val bright: Double, val start: Double, val length: Double, val wobble: Double, val thick: Double, val slide: Double, /** A bass has nothing below it. */ val low: Boolean, val level: Double, val edge: Double) {
    val soft get() = maxOf(0.0, -start)
    val snappy get() = maxOf(0.0, start)
    val short get() = maxOf(0.0, -length)
    val long get() = maxOf(0.0, length)

    /** Seconds from one note to the next. */
    val glide get() = if (slide <= 0) 0.0 else .03 * 20.0.pow(slide)

    /** How long letting go takes, against how long it took. */
    val releases get() = if (length < 0) .2.pow(short) else 5.0.pow(long)

    fun touch(own: Boolean): Touch? {
        // Below half of it, a short sound hardly differs from a dull one, so it goes there quickly.
        val gone = if (short == 0.0 || own) 0.0 else 1.6 * .06.pow(short)
        val grows = if (long == 0.0 || own) 0.0 else 9 * long
        if (soft == 0.0 && snappy == 0.0 && gone == 0.0 && grows == 0.0) return null
        return Touch((soft * soft * .5 * SAMPLE_RATE).toInt(), 1.1 * snappy, gone, grows)
    }

    fun after(tone: Double): After? = After(tone.toFloat(), (thick * .75).toFloat(), wobble.toFloat(), level.toFloat(), edge).takeIf { tone != 0.0 || thick != 0.0 || wobble != 0.0 || level != 1.0 }
}

private fun NoteSource.shaped(turned: Turned): NoteSource = when (this) {
    is Timbre -> shaped(turned)
    is Patch -> shaped(turned)
    is Recorded -> shaped(turned)
    else -> this
}

/**
 * How a note comes and goes, on top of what its sound does by itself.
 *
 * @property attack frames until it is all there
 * @property accent how much louder its first moment is
 * @property fades seconds until it is 60 dB softer. 0 is never
 * @property grows dB a second that it is held up against its own fading, 12 dB at the most
 */
internal class Touch(val attack: Int, val accent: Double, val fades: Double, val grows: Double) {
    val accentKeeps = exp(-1 / (.022 * SAMPLE_RATE)).toFloat()
    val fadeKeeps = if (fades == 0.0) 1f else exp(-6.9 / (fades * SAMPLE_RATE)).toFloat()
    val growKeeps = 10.0.pow(grows / 20 / SAMPLE_RATE).toFloat()
}

/** What one drum of a kit has on top of its recording. */
internal class DrumTouch(
    /** How fast it is played, which is how high it sounds. */
    val pace: Double,
    /** How far the low pass is open, 1 is all the way. */
    val dark: Float,
    val bright: Float,
    val fadeKeeps: Float,
    val growKeeps: Float,
    val gain: Float,
) {
    companion object {
        /** How far down a drum's low pass goes, so that a dark one can still be heard. */
        private val DARKEST = doubleArrayOf(350.0, 800.0, 4_000.0, 2_400.0)

        fun of(drum: DrumVoice, tone: Double, length: Double, pitch: Double, gain: Double): DrumTouch {
            val dark = maxOf(0.0, -tone)
            return DrumTouch(
                pace = 2.0.pow(pitch * 10 / 12),
                dark = if (dark == 0.0) 1f else (1 - exp(-2 * kotlin.math.PI * 14_000 * (DARKEST[drum.ordinal] / 14_000).pow(dark) / SAMPLE_RATE)).toFloat(),
                bright = maxOf(0.0, tone).toFloat() * 1.6f,
                fadeKeeps = if (length >= 0) 1f else exp(-6.9 / (1.4 * .045.pow(-length) * SAMPLE_RATE)).toFloat(),
                growKeeps = if (length <= 0) 1f else 10.0.pow(50 * length / 20 / SAMPLE_RATE).toFloat(),
                gain = gain.toFloat(),
            )
        }
    }
}
