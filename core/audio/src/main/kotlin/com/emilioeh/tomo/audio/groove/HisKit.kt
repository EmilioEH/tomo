package com.emilioeh.tomo.audio.groove

import com.emilioeh.tomo.audio.DrumVoices
import com.emilioeh.tomo.audio.SAMPLE_RATE
import com.emilioeh.tomo.audio.sampler.SampleEdits
import com.emilioeh.tomo.contracts.DrumVoice
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sqrt

/** What one drum of his kit plays: the drum [from] of the built-in [kit], or a [sample] of his. */
class KitPad private constructor(/** Of no use when it has a [sample]. */ val kit: PartSound, val from: DrumVoice, val sample: SampleEdits?, val level: Float) {
    constructor(kit: PartSound, from: DrumVoice, level: Float = 1f) : this(kit, from, null, level)
    constructor(sample: SampleEdits, level: Float = 1f) : this(PartSound.DRUM_KIT, DrumVoice.KICK, sample, level)

    fun at(level: Float) = KitPad(kit, from, sample, level)

    /** "Hat", or "Side stick". Null for a sound of his. */
    val title: String? get() = if (sample != null) null else kit.pads.getOrNull(from.ordinal)
    internal val isOpenHat = title == "Open hat"
    internal val isHat = title == "Hat"
}

/** His own drum kit, whole: a pad for each drum, in the order of [DrumVoice]. */
class HisKit(val pads: List<KitPad>) {
    init {
        require(pads.size == DrumVoice.entries.size) { "a kit has a pad for every drum" }
    }

    /** Closing a hi-hat ends the open one, whichever kits they are from. A sound of his closes it when it is where the hat was. */
    internal fun closes(drum: Int) = pads[drum].isHat || pads[drum].sample != null && drum == DrumVoice.CLOSED_HAT.ordinal
}

/**
 * How loud one hit of [pad] is to an ear, so that a drum can take the place of another and be as loud. 0 for silence. It plays the
 * hit to find out, so not on the main thread.
 */
fun loudnessOf(pad: KitPad): Float {
    val drums = DrumVoices().apply { use(null, his = HisKit(List(DrumVoice.entries.size) { pad.at(1f) })) }
    val left = FloatArray(PIECE_FRAMES)
    val right = FloatArray(PIECE_FRAMES)
    drums.hit(DrumVoice.KICK, 100)
    // A phone and an ear both hear little of the lowest tones, so those count for less.
    val slow = exp(-2 * PI * LOW_HZ / SAMPLE_RATE).toFloat()
    var lowLeft = 0f
    var lowRight = 0f
    var most = 0.0
    var before = 0.0
    repeat(PIECES) {
        left.fill(0f)
        right.fill(0f)
        drums.render(left, right, PIECE_FRAMES)
        var sum = 0.0
        for (i in 0 until PIECE_FRAMES) {
            lowLeft = left[i] + (lowLeft - left[i]) * slow
            lowRight = right[i] + (lowRight - right[i]) * slow
            val l = left[i] - lowLeft
            val r = right[i] - lowRight
            sum += l * l + r * r
        }
        most = maxOf(most, before + sum)
        before = sum
    }
    return sqrt(most / (4 * PIECE_FRAMES)).toFloat()
}

/** How the sound of one hit of [pad] goes, in [parts] pieces from 0 to 1, to draw it. It plays the hit to find out, so not on the main thread. */
fun waveOf(pad: KitPad, parts: Int): FloatArray {
    val drums = DrumVoices().apply { use(null, his = HisKit(List(DrumVoice.entries.size) { pad.at(1f) })) }
    val frames = WAVE_FRAMES / parts
    val left = FloatArray(frames)
    val right = FloatArray(frames)
    drums.hit(DrumVoice.KICK, 100)
    val wave = FloatArray(parts) {
        left.fill(0f)
        right.fill(0f)
        drums.render(left, right, frames)
        var most = 0f
        for (i in 0 until frames) most = maxOf(most, abs(left[i]), abs(right[i]))
        most
    }
    val most = wave.max()
    return if (most > 0) FloatArray(parts) { wave[it] / most } else wave
}

/** Most of any drum is over by then. */
private const val WAVE_FRAMES = SAMPLE_RATE * 45 / 100

// The loudest 50 ms of the first half second.
private const val PIECE_FRAMES = SAMPLE_RATE / 40
private const val PIECES = 20
private const val LOW_HZ = 90.0
