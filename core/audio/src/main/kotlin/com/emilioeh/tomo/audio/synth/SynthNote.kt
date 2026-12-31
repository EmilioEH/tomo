package com.emilioeh.tomo.audio.synth

import com.emilioeh.tomo.audio.SAMPLE_RATE
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

private const val MOST_COPIES = 16
private const val MOST_SHAKEN = 5

/** Brightness and pitch are worked out anew every 16 frames, a third of a millisecond. */
private const val STEP = 16

private const val TURNS = 4_096
private val SINE = DoubleArray(TURNS + 1) { sin(2 * PI * it / TURNS) }

/** The sine of [turns] whole turns, from a table, because the phone's own is slow. */
private fun turned(turns: Double): Double {
    val at = (turns - floor(turns)) * TURNS
    val i = at.toInt()
    return SINE[i] + (SINE[i + 1] - SINE[i]) * (at - i)
}

/** Nearly tanh, and much faster. */
private fun soft(x: Double): Double {
    if (x >= 3) return 1.0
    if (x <= -3) return -1.0
    return x * (27 + x * x) / (27 + 9 * x * x)
}

/** One note of a [Patch]. Audio thread only, and it allocates nothing after it is made. */
internal class SynthNote {
    private var patch: Patch? = null
    var on = false
        private set
    private var key = 0
    private var held = false

    private val phase = DoubleArray(MOST_COPIES)
    private val pace = DoubleArray(MOST_COPIES) // of the note's own
    private val gainLeft = DoubleArray(MOST_COPIES)
    private val gainRight = DoubleArray(MOST_COPIES)
    private val owner = IntArray(MOST_COPIES)
    private var copies = 0

    private val carrier = DoubleArray(MOST_SHAKEN * 2)
    private val shaker = DoubleArray(MOST_SHAKEN * 2)
    private val ring = DoubleArray(MOST_SHAKEN)
    private val ringKeeps = DoubleArray(MOST_SHAKEN)
    private val depth = DoubleArray(MOST_SHAKEN)
    private val depthKeeps = DoubleArray(MOST_SHAKEN)
    private val depthStays = DoubleArray(MOST_SHAKEN)

    private val mixLeft = DoubleArray(STEP)
    private val mixRight = DoubleArray(STEP)

    /** Both sides are the same, so the work is only done once. */
    private var centred = false

    private val filterLeft = Ladder()
    private val filterRight = Ladder()
    private val loud = Envelope()
    private val bright = Envelope()

    private var beforeLeft = 0.0
    private var beforeRight = 0.0
    private var centredLeft = 0.0
    private var centredRight = 0.0

    private var hz = 0.0
    private var target = 0.0
    private var force = 1.0
    private var age = 0
    private var seed = 1

    /** Starts at the pitch [from] and goes to [hz] if the patch glides. */
    fun start(patch: Patch, key: Int, hz: Double, from: Double, velocity: Int) {
        this.patch = patch
        this.key = key
        this.hz = if (patch.glide > 0) from else hz
        target = hz
        force = velocity.coerceIn(1, 127) / 100.0
        on = true
        held = true
        age = 0
        seed = key * 7_919 + 12_345
        copies = 0
        for (o in patch.oscillators.indices) {
            val oscillator = patch.oscillators[o]
            for (c in 0 until oscillator.copies) {
                if (copies == MOST_COPIES) break
                val place = if (oscillator.copies == 1) 0.0 else 2.0 * c / (oscillator.copies - 1) - 1 // -1 to 1
                val i = copies++
                owner[i] = o
                pace[i] = 2.0.pow((oscillator.semitones + place * oscillator.detune / 200) / 12)
                // Neighbours in pitch go to opposite sides, so neither side is flat or sharp.
                val pan = place * oscillator.wide * if (c % 2 == 0) 1 else -1
                val each = oscillator.level / sqrt(oscillator.copies.toDouble())
                gainLeft[i] = each * cos((pan + 1) * PI / 4) * sqrt(2.0)
                gainRight[i] = each * sin((pan + 1) * PI / 4) * sqrt(2.0)
                // Few copies start close together, so that every note is equally full. Many are spread, or they would start with a bang.
                phase[i] = if (oscillator.copies <= 3) c * 0.17 else (i * 0.618034) % 1.0
            }
        }
        centred = patch.shaken.isEmpty()
        for (i in 0 until copies) if (abs(gainLeft[i] - gainRight[i]) > 1e-9) centred = false
        val rings = (261.63 / hz).pow(0.35) // low ones ring longer
        for (s in patch.shaken.indices) {
            val tone = patch.shaken[s]
            carrier[s * 2] = 0.0
            carrier[s * 2 + 1] = 0.0
            shaker[s * 2] = 0.0
            shaker[s * 2 + 1] = 0.0
            ring[s] = tone.level * force.pow(tone.hardness * 0.5)
            ringKeeps[s] = keeps(tone.ring * rings)
            // High notes are shaken less, or they turn to glass.
            depth[s] = tone.depth * force.pow(1 + tone.hardness) * (261.63 / hz).pow(0.35).coerceAtMost(1.6)
            depthKeeps[s] = keeps(tone.depthRing * rings)
            depthStays[s] = tone.depthStays
        }
        filterLeft.clear()
        filterRight.clear()
        beforeLeft = 0.0
        beforeRight = 0.0
        centredLeft = 0.0
        centredRight = 0.0
        loud.start(patch.loudness)
        patch.brightness?.let { bright.start(it.shape) }
    }

    /** He turns the knobs while it sounds. Only for the same patch, with as many sources. */
    fun go(on: Patch) {
        val before = patch ?: return
        if (on.oscillators.size == before.oscillators.size && on.shaken.size == before.shaken.size) patch = on
    }

    fun letGo() {
        if (!held) return
        held = false
        loud.letGo()
        bright.letGo()
    }

    /** Adds [frames] to both. */
    fun render(left: FloatArray, right: FloatArray, frames: Int) {
        val patch = patch ?: return
        var at = 0
        val gain = patch.level * force.pow(1.2)
        val glide = if (patch.glide > 0) 1 - exp(-STEP / (patch.glide / 3 * SAMPLE_RATE)) else 1.0
        while (at < frames && on) {
            val count = minOf(STEP - age % STEP, frames - at)
            if (age % STEP == 0) hz *= (target / hz).pow(glide)
            val t = age / SAMPLE_RATE.toDouble()
            var bend = patch.drop * exp(-t / patch.dropTime)
            if (patch.vibrato > 0) bend += patch.vibrato / 100 * ((t - patch.vibratoAfter) / 0.3).coerceIn(0.0, 1.0) * sin(2 * PI * patch.vibratoRate * t)
            val turn = hz * 2.0.pow(bend / 12) / SAMPLE_RATE
            val filter = patch.brightness
            var edge = 0.0
            if (filter != null) {
                val octaves = filter.opens * bright.value + filter.hardness * (force - 0.8) + filter.sways * sin(2 * PI * filter.swayRate * t + key)
                edge = filter.hz * (hz / 130.81).pow(filter.follows) * 2.0.pow(octaves)
                filterLeft.set(edge, filter.peak)
                filterRight.set(edge, filter.peak)
            }
            val sway = sin(2 * PI * 0.7 * t + key)
            sources(patch, count, turn, sway)
            for (i in 0 until count) {
                var l = mixLeft[i]
                var r = if (centred) l else mixRight[i]
                if (filter != null) {
                    l = filterLeft.next(l)
                    r = if (centred) l else filterRight.next(r)
                    bright.next()
                }
                var volume = loud.next()
                if (patch.steps) volume = floor(volume * 15 + 0.5) / 15
                l *= volume
                r *= volume
                if (patch.drive > 0) {
                    // A little lopsided, so that even overtones come too, as from a tube.
                    l = push(l, patch.drive)
                    r = if (centred) l else push(r, patch.drive)
                }
                if (copies > 0) {
                    // What is off centre nobody hears, but it takes room away.
                    centredLeft = l - beforeLeft + CENTRES * centredLeft
                    centredRight = r - beforeRight + CENTRES * centredRight
                    beforeLeft = l
                    beforeRight = r
                    l = centredLeft
                    r = centredRight
                }
                left[at + i] += (l * gain).toFloat()
                right[at + i] += (r * gain).toFloat()
            }
            at += count
            age += count
            if (loud.over) on = false
        }
    }

    /** What comes before the filter, [count] frames of it. One source after the other, which a phone does much faster than frame by frame. */
    private fun sources(patch: Patch, count: Int, turn: Double, sway: Double) {
        mixLeft.fill(0.0)
        mixRight.fill(0.0)
        for (c in 0 until copies) {
            val oscillator = patch.oscillators[owner[c]]
            val step = turn * pace[c]
            val toLeft = gainLeft[c]
            val toRight = gainRight[c]
            var now = phase[c]
            // Too high to be heard, it only turns on.
            val silent = step >= 0.45
            for (i in 0 until count) {
                if (!silent) {
                    val wave = wave(oscillator, now, step, sway)
                    mixLeft[i] += wave * toLeft
                    mixRight[i] += wave * toRight
                }
                now += step
                if (now >= 1) now -= floor(now)
            }
            phase[c] = now
        }
        for (s in patch.shaken.indices) {
            val tone = patch.shaken[s]
            val stays = depthStays[s] * force
            var loudness = ring[s]
            var shake = depth[s]
            for (side in 0..1) {
                val k = s * 2 + side
                val mix = if (side == 0) mixLeft else mixRight
                val off = turn * (1 + (if (side == 0) tone.detune else -tone.detune) * 0.000578)
                val step = off * tone.ratio
                val byStep = off * tone.byRatio
                var now = carrier[k]
                var by = shaker[k]
                loudness = ring[s]
                shake = depth[s]
                for (i in 0 until count) {
                    mix[i] += turned(now + (shake + stays) * turned(by) * (1 / (2 * PI))) * loudness
                    now += step
                    if (now >= 1) now -= floor(now)
                    by += byStep
                    if (by >= 1) by -= floor(by)
                    loudness *= ringKeeps[s]
                    shake *= depthKeeps[s]
                }
                carrier[k] = now
                shaker[k] = by
            }
            ring[s] = loudness
            depth[s] = shake
        }
        if (patch.hiss > 0) for (i in 0 until count) {
            seed = seed * 1_103_515_245 + 12_345
            val hiss = patch.hiss * (seed shr 16) / 32_768.0
            mixLeft[i] += hiss
            mixRight[i] += hiss
        }
    }

    private fun push(x: Double, drive: Double) = (soft(x * (1 + drive) + 0.25) - LOPSIDED) / (1 + 0.35 * drive)

    private fun wave(oscillator: Oscillator, phase: Double, step: Double, sway: Double): Double = when (oscillator.wave) {
        Wave.SAW -> 2 * phase - 1 - edge(phase, step)
        Wave.PULSE -> {
            val up = oscillator.pulse + oscillator.sway * sway
            var later = phase + 1 - up
            if (later >= 1) later -= 1
            (if (phase < up) 1.0 else -1.0) + edge(phase, step) - edge(later, step) + 1 - 2 * up
        }
        Wave.TRIANGLE -> 1 - 4 * abs(phase - 0.5)
        Wave.SINE -> turned(phase)
    }

    /** Rounds off a jump, or high notes would whistle along with tones that do not belong. */
    private fun edge(phase: Double, step: Double): Double = when {
        phase < step -> (phase / step).let { it + it - it * it - 1 }
        phase > 1 - step -> ((phase - 1) / step).let { it * it + it + it + 1 }
        else -> 0.0
    }

    private fun keeps(seconds: Double) = exp(-6.9 / (seconds * SAMPLE_RATE))

    private companion object {
        val LOPSIDED = soft(0.25)
        const val CENTRES = 0.998 // takes away what is below 15 Hz
    }
}

private class Envelope {
    var value = 0.0
        private set
    var over = true
        private set
    private var stays = 0.0
    private var rises = 0.0
    private var falls = 0.0
    private var goes = 0.0
    private var state = 0 // 0 rising, 1 held, 2 let go

    fun start(shape: Shape) {
        value = 0.0
        over = false
        stays = shape.stays
        rises = 1 / (maxOf(shape.attack, 0.0005) * SAMPLE_RATE)
        // Falling reaches 1 % in the time given.
        falls = 1 - exp(-4.6 / (maxOf(shape.decay, 0.001) * SAMPLE_RATE))
        goes = exp(-4.6 / (maxOf(shape.release, 0.004) * SAMPLE_RATE))
        state = 0
    }

    fun letGo() {
        state = 2
    }

    fun next(): Double {
        when (state) {
            0 -> {
                value += rises
                if (value >= 1) {
                    value = 1.0
                    state = 1
                }
            }
            1 -> value += (stays - value) * falls
            else -> value *= goes
        }
        if (state > 0 && value < 0.0002 && stays < 0.0002 || state == 2 && value < 0.0002) over = true
        return value
    }
}

/** Four steps that each take away brightness, fed back into themselves: the filter of the big analog synthesizers. */
private class Ladder {
    private var a = 0.0
    private var b = 0.0
    private var c = 0.0
    private var d = 0.0
    private var g = 0.0
    private var one = 0.0
    private var back = 0.0
    private var solve = 1.0

    fun clear() {
        a = 0.0
        b = 0.0
        c = 0.0
        d = 0.0
    }

    fun set(hz: Double, peak: Double) {
        g = tan(PI * hz.coerceIn(20.0, 19_000.0) / SAMPLE_RATE)
        one = g / (1 + g)
        back = peak * 4
        solve = 1 / (1 + back * one * one * one * one)
    }

    fun next(x: Double): Double {
        val kept = (one * one * one * a + one * one * b + one * c + d) / (1 + g)
        // What the feedback takes away from the low end is given back in part.
        var y = soft(((1 + back * 0.4) * x - back * kept) * solve)
        var v = (y - a) * one
        y = v + a
        a = y + v
        v = (y - b) * one
        y = v + b
        b = y + v
        v = (y - c) * one
        y = v + c
        c = y + v
        v = (y - d) * one
        y = v + d
        d = y + v
        return y
    }
}

/** Two late copies whose lateness drifts, one for each side. */
internal class Chorus {
    private val ring = FloatArray(SIZE)
    private var at = 0
    private var turns = 0.0
    private var amount = 0.0

    /** Nothing of it is heard any more. */
    val still get() = amount < 0.001

    fun process(left: FloatArray, right: FloatArray, frames: Int, wanted: Double) {
        for (i in 0 until frames) {
            amount += (wanted - amount) * 0.001
            ring[at and MASK] = (left[i] + right[i]) / 2
            turns += 0.6 / SAMPLE_RATE
            if (turns >= 1) turns -= 1
            val sway = turned(turns)
            val l = late(560 + 150 * sway)
            val r = late(680 - 150 * sway)
            val dry = 1 - 0.25 * amount
            left[i] = (left[i] * dry + l * amount * 0.6).toFloat()
            right[i] = (right[i] * dry + r * amount * 0.6).toFloat()
            at++
        }
    }

    private fun late(frames: Double): Double {
        val whole = frames.toInt()
        val part = frames - whole
        return ring[(at - whole) and MASK] * (1 - part) + ring[(at - whole - 1) and MASK] * part
    }

    private companion object {
        const val SIZE = 2_048
        const val MASK = SIZE - 1
    }
}
