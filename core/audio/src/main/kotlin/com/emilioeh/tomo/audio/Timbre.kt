package com.emilioeh.tomo.audio

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.log2
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * One tone inside a note. Struck and plucked things ring as a handful of these, each fading at its own speed.
 *
 * @property ratio how many times higher than the note
 * @property level how strong, next to the others
 * @property ring seconds until it has faded by 60 dB, for middle C. 0 means it goes on until let go
 * @property hardness how much more of it a hard touch brings out
 */
internal class Partial(val ratio: Double, val level: Double, val ring: Double, val hardness: Double = 0.0)

/** What one kind of note sounds like, worked out ahead for every key so that starting a note is cheap. */
internal class Timbre(
    private val partials: List<Partial>,
    private val level: Double,
    val attackFrames: Int,
    /** 0 to 1: how much of the difference between low and high notes on a phone's speaker is evened out. */
    private val evenness: Double,
    /** Low notes ring longer than high ones: 0 is all the same, 0.5 is like real strings. */
    private val pitchRing: Double = 0.5,
    /** How much more overtone low notes get, and high notes less. A phone plays little of a low note but its overtones. */
    private val lowRich: Double = 0.5,
    /** How strong the slightly detuned copies are that make left and right differ. */
    private val width: Double = 0.25,
    /** How long a note takes to go after it is let go. */
    override val releaseFrames: Int = 19_200,
    override val chorus: Double = 0.0,
    override val glide: Double = 0.0,
    override val touch: Touch? = null,
    override val after: After? = null,
    plain: Timbre? = null,
) : NoteSource {
    override val plain: Timbre = plain ?: this

    /** The same tones, but others are strong, and they ring and start another way. */
    fun shaped(turned: Turned): Timbre {
        val rings = if (turned.length < 0) 1.0 else 4.0.pow(turned.long)
        val tilt = turned.bright * if (turned.bright > 0) 1.0 else 1.7
        val tones = partials.map { Partial(it.ratio, it.level * it.ratio.pow(tilt), it.ring * rings, it.hardness) }
        // One with hardly any overtones gets some, or there would be nothing to be brighter.
        val overtones = if (turned.bright <= 0 || partials.size > 6) emptyList() else
            (2..5).map { Partial(it + .003, tones[0].level * .5 * turned.bright / it.toDouble().pow(.7), tones[0].ring * .7, .3) }
        // Copies a little off to both sides, so that it stays in tune, and for what is no bass a tone an octave below.
        val more = if (turned.thick == 0.0) emptyList() else tones.take(3).flatMap { listOf(1.0042, .9962).map { off -> Partial(it.ratio * off, it.level * .45 * turned.thick, it.ring, it.hardness) } } +
            if (turned.low) emptyList() else listOf(Partial(.5, tones[0].level * .5 * turned.thick, tones[0].ring))
        return Timbre(
            tones + overtones + more, level, maxOf(minOf(attackFrames, 24), (attackFrames * (1 - .9 * turned.snappy)).toInt()), evenness, pitchRing, lowRich, width,
            (releaseFrames * turned.releases).toInt().coerceIn(minOf(releaseFrames, 1_200), 144_000), chorus + .7 * turned.thick, turned.glide, turned.touch(own = turned.length > 0),
            turned.after(0.0), plain,
        )
    }

    val keys = Array(128) { Key(partials, it, level, evenness, width) }

    /** The numbers behind one note. Tones from [centre] on go to the left and, upside down, to the right. */
    inner class Key(partials: List<Partial>, note: Int, level: Double, evenness: Double, width: Double) {
        /** How far each tone turns in a frame. */
        val turns: DoubleArray
        val turn: DoubleArray
        val fade: DoubleArray
        val start: DoubleArray
        val hardness: DoubleArray
        val centre: Int
        val lifeFrames: Int

        init {
            val hz = 440 * 2.0.pow((note - 69) / 12.0)
            val stretch = (261.63 / hz).pow(pitchRing)
            val richer = lowRich * log2(261.63 / hz).coerceIn(-2.5, 2.0)
            val heard = partials.filter { hz * it.ratio < 17_000 }.map { Partial(it.ratio, it.level * it.ratio.pow(richer), it.ring, it.hardness) }
            val wide = if (width > 0) heard.filter { hz * it.ratio < 6_000 && it.ring != 0.0 || it.ring == 0.0 }.take(3) else emptyList()
            val tones = heard.map { Tone(it, hz * it.ratio, 1.0) } + wide.map { Tone(it, hz * it.ratio + 0.35 + hz * it.ratio * 0.0011, width) }

            var energy = 1e-12
            for (tone in tones.take(heard.size)) {
                val ring = if (tone.partial.ring == 0.0) 1e9 else tone.partial.ring * stretch
                val lasting = minOf(1.0, ring / 13.8 / 0.3 * (1 - exp(-0.3 * 13.8 / ring))) // over the first 0.3 s
                energy += (tone.partial.level * phoneSpeaker(tone.hz)).pow(2) * lasting
            }
            val gain = level * (REFERENCE / sqrt(energy)).pow(evenness)

            centre = heard.size
            val turns = DoubleArray(tones.size) { 2 * PI * tones[it].hz / SAMPLE_RATE }
            this.turns = turns
            val keep = tones.map { if (it.partial.ring == 0.0) 1.0 else exp(-ln(1_000.0) / (it.partial.ring * stretch * SAMPLE_RATE)) }
            turn = DoubleArray(tones.size) { 2 * keep[it] * cos(turns[it]) }
            fade = DoubleArray(tones.size) { -keep[it] * keep[it] }
            start = DoubleArray(tones.size) { -gain * tones[it].scale * tones[it].partial.level * sin(turns[it]) / keep[it] }
            hardness = DoubleArray(tones.size) { tones[it].partial.hardness }
            lifeFrames = if (heard.any { it.ring == 0.0 }) Int.MAX_VALUE
            else (heard.maxOf { it.ring + it.ring / 3 * log10(it.level) } * stretch * 1.4 * SAMPLE_RATE).toInt() + 1 // to -84 dB
        }
    }

    private class Tone(val partial: Partial, val hz: Double, val scale: Double)

    private companion object {
        const val REFERENCE = 0.7

        /** Roughly how loud a tone comes across from a phone: little below 500 Hz, and ears are keenest around 3 kHz. */
        fun phoneSpeaker(hz: Double): Double = (1 + 0.9 / (1 + (2_200 / hz).pow(3))) / sqrt(1 + (500 / hz).pow(4))
    }
}

/**
 * One of the sounds he can choose: a chord sound and a string sound that belong together. The drums are always the same.
 * For a button, go through [entries] and show the [title]. To remember his pick, save [name] and read it with [named].
 */
enum class SoundCharacter(val title: String, internal val keys: Timbre, internal val strings: Timbre) {
    /** A soft electric piano, and a harp. */
    SOFT_PIANO(
        title = "Soft piano",
        keys = Timbre(
            listOf(
                Partial(1.0, 1.0, 6.0),
                Partial(2.0, 0.60, 4.5, 0.3),
                Partial(2.0045, 0.12, 4.0, 0.3), // two tones this close move against each other, slowly
                Partial(3.0, 0.32, 3.0, 0.6),
                Partial(4.0, 0.19, 2.0, 0.9),
                Partial(5.0, 0.09, 1.2, 1.1),
                Partial(6.0, 0.05, 0.9, 1.2),
                Partial(7.07, 0.12, 0.18, 1.4),
            ),
            level = 0.09, attackFrames = 96, evenness = 0.35,
        ),
        strings = Timbre(harp(), level = 0.115, attackFrames = 24, evenness = 0.75, lowRich = 0.9),
    ),

    /** Little bells, an octave up. */
    MUSIC_BOX(
        title = "Music box",
        keys = Timbre(
            listOf(
                Partial(1.0, 0.35, 3.0),
                Partial(2.0, 1.0, 4.0),
                Partial(4.0, 0.16, 1.6, 0.4),
                Partial(5.52, 0.22, 0.7, 0.6),
                Partial(10.8, 0.12, 0.25, 1.0),
            ),
            level = 0.081, attackFrames = 24, evenness = 0.35, lowRich = 0.2,
        ),
        strings = Timbre(
            listOf(
                Partial(1.0, 1.0, 4.5),
                Partial(2.0, 0.22, 3.5, 0.3),
                Partial(3.0, 0.10, 2.5, 0.4),
                Partial(2.76, 0.28, 0.9, 0.5),
                Partial(5.40, 0.18, 0.35, 0.9),
                Partial(8.93, 0.10, 0.15, 1.2),
            ),
            level = 0.115, attackFrames = 12, evenness = 0.75, lowRich = 0.8,
        ),
    ),

    /** A small organ that sounds for as long as you hold it, and strings like a vibraphone. */
    SOFT_ORGAN(
        title = "Soft organ",
        keys = Timbre(
            listOf(
                Partial(1.0, 1.0, 0.0),
                Partial(1.0019, 0.35, 0.0),
                Partial(2.0, 0.55, 0.0),
                Partial(2.0027, 0.22, 0.0),
                Partial(3.0, 0.22, 0.0),
                Partial(4.0, 0.16, 0.0),
                Partial(6.0, 0.05, 0.0),
            ),
            level = 0.0715, attackFrames = 1_920, evenness = 0.35,
        ),
        strings = Timbre(
            listOf(
                Partial(1.0, 1.0, 5.5),
                Partial(2.0, 0.24, 4.0, 0.2),
                Partial(3.0, 0.08, 2.5, 0.4),
                Partial(4.0, 0.22, 1.6, 0.5),
                Partial(9.9, 0.08, 0.2, 1.2),
            ),
            level = 0.115, attackFrames = 24, evenness = 0.75, lowRich = 0.8,
        ),
    ),
    ;

    companion object {
        /** The sound saved as [name], or the soft piano if there is none by that name. */
        fun named(name: String): SoundCharacter = entries.firstOrNull { it.name == name } ?: SOFT_PIANO
    }
}

/** Plucked a bit off the middle, so some overtones are weak and it does not twang. Real strings are a hair sharp up high. */
private fun harp(): List<Partial> = List(9) { i ->
    val k = i + 1.0
    Partial(
        ratio = k * sqrt(1 + 0.00008 * k * k),
        level = abs(sin(PI * k * 0.29)) / sin(PI * 0.29) / k.pow(1.35),
        ring = 4.5 / (1 + 0.28 * (k - 1).pow(1.15)),
        hardness = 0.12 * i,
    )
} + Partial(ratio = 11.3, level = 0.05, ring = 0.04, hardness = 1.0) // the finger
