package com.emilioeh.tomo.audio.fx

import com.emilioeh.tomo.audio.SAMPLE_RATE
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.round
import kotlin.math.sin
import kotlin.math.sqrt

/** What distortion does to a sound: an old amplifier that is turned up, a fuzz box, or a cheap digital toy. */
enum class DirtKind {
    CRUNCH, FUZZ, CRUSHED;

    /** As a jam keeps it, with room for more kinds. */
    val knob: Float get() = ordinal / 10f

    companion object {
        fun of(knob: Float) = entries[(knob * 10 + .5f).toInt().coerceIn(0, entries.size - 1)]
    }
}

/**
 * Distortion, from a little to a lot.
 *
 * It gets dirtier and not louder: how loud it comes out follows how loud it goes in. How dirty it is does not depend on that,
 * so a track that he turns down keeps its sound. The lowest tones go past it, because a bass that is bent loses its ground,
 * and they are what makes chords growl. It works at four times the usual rate, or high notes would whistle along with
 * tones that nobody plays.
 *
 * Audio thread only. It allocates nothing after it is made. At rest it does nothing.
 */
internal class Dirt {
    val much = Glide(0f, .03)
    var kind = DirtKind.CRUNCH

    private var now = kind
    private var mix = 0f // against the sound as it is, only while it comes, goes, or becomes another kind
    private val one = Side()
    private val two = Side()

    /** Both sides are the same, so the work is only done once. */
    private var centred = true

    /** The loudest that there was lately. What is bent is measured against it. */
    private var top = 0f
    private var count = 0
    private var gain = 1f

    // How loud it goes in, how much of that goes past, and how loud the bent part is. Over a second and a half.
    private var energyIn = 0f
    private var energyPast = 0f
    private var energyBent = 0f

    val resting get() = much.now == 0f && much.target == 0f && mix == 0f

    /** For a mix that starts from nothing. */
    fun settle() {
        much.jump()
        now = kind
        mix = if (much.now > 0) 1f else 0f
    }

    fun process(left: FloatArray, right: FloatArray, frames: Int) {
        if (resting) {
            now = kind
            return
        }
        if (mix == 0f) clear()
        if (isStill(left, right, frames)) return
        var same = centred
        var i = 0
        while (same && i < frames) {
            same = left[i] == right[i]
            i++
        }
        if (!same && centred) two.become(one)
        centred = same
        for (n in 0 until frames) {
            val a = much.next()
            val wanted = if (much.target > 0 && now == kind) 1f else 0f
            mix = if (mix < wanted) minOf(1f, mix + FADE) else maxOf(wanted, mix - FADE)
            if (mix == 0f && now != kind) {
                now = kind
                clear()
            }
            if (count-- <= 0) {
                count = STEP - 1
                // It never gets quite silent, so the way it goes with nothing under the slider is short.
                turnTo(maxOf(a, .02f))
            }
            val l = left[n]
            val r = right[n]
            top = maxOf(abs(l), maxOf(abs(r), maxOf(top * TOP_KEEPS, 1e-5f)))
            left[n] = one.next(l, this)
            right[n] = if (same) left[n] else two.next(r, this)
        }
    }

    /** Nothing has come in for so long that nothing of it is left. Most tracks are silent most of the time. */
    private fun isStill(left: FloatArray, right: FloatArray, frames: Int): Boolean {
        var i = 0
        while (i < frames && left[i] == 0f && right[i] == 0f) i++
        if (i < frames) {
            silent = 0
            return false
        }
        silent = minOf(silent + frames, SILENT)
        if (silent < SILENT) return false
        much.jump()
        now = kind
        mix = if (much.now > 0) 1f else 0f
        if (top > 0f) {
            clear()
            top = 0f
        }
        return true
    }

    private var silent = 0

    private fun clear() {
        one.clear()
        two.clear()
        centred = true
        count = 0
        gain = 1f
        energyIn = 0f
        energyPast = 0f
        energyBent = 0f
    }

    // What the slider means for the kind that is heard.
    private var drive = 1f
    private var makeup = 1f
    private var past = 1f
    private var tone = 1f
    private var tight = 0f
    private var octave = 0f
    private var pace = 1f
    private var levels = 1f

    private fun turnTo(a: Float) {
        when (now) {
            DirtKind.CRUNCH -> { drive = driveOf(now, a); tight = CRUNCH_TIGHT; tone = .62f - .14f * a; octave = 0f }
            DirtKind.FUZZ -> { drive = driveOf(now, a); tight = FUZZ_TIGHT; tone = .74f; octave = maxOf(0f, a - .55f) * .8f }
            DirtKind.CRUSHED -> { pace = paceOf(a); levels = levelsOf(a); tight = 0f; tone = minOf(1f, 7 * pace) }
        }
        val at = a * (POINTS - 1)
        val i = at.toInt().coerceIn(0, POINTS - 2)
        val table = MAKEUP[now.ordinal]
        makeup = table[i] + (table[i + 1] - table[i]) * (at - i)
        past = 1 - .1f * a
        // For the first moment it goes by what is usual for the kind, and then by what it hears.
        val usual = .02f * top * top + 1e-12f
        val room = maxOf(energyIn - past * past * energyPast, .25f * energyIn) + usual
        val now = sqrt(room / (energyBent + usual)).coerceIn(.2f, 5f) * (1 - .07f * a)
        gain += (now - gain) * GAIN_GLIDES
    }

    private inner class Side {
        private val up = Halfband(8)
        private val upper = Halfband(4)
        private val downer = Halfband(4)
        private val down = Halfband(8)
        private var last = 0.0
        private var lastArea = 0.0
        private var under = 0f
        private var bothWays = 0f
        private var soft1 = 0f
        private var soft2 = 0f
        private var near = 0f // how loud it is right now, for the gate
        private var pastOne = 0f
        private var pastTwo = 0f
        private var bentOne = 0f
        private var bentTwo = 0f
        private var earIn = 0f
        private var earPast = 0f
        private var earBent = 0f
        private var phase = 0f
        private var held = 0f
        private var before1 = 0f
        private var before2 = 0f

        fun clear() {
            up.clear(); upper.clear(); downer.clear(); down.clear()
            last = 0.0; lastArea = areaOf(0.0)
            under = 0f; bothWays = 0f; soft1 = 0f; soft2 = 0f; near = 0f
            pastOne = 0f; pastTwo = 0f; bentOne = 0f; bentTwo = 0f; earIn = 0f; earPast = 0f; earBent = 0f
            phase = 0f; held = 0f; before1 = 0f; before2 = 0f
        }

        fun become(it: Side) {
            up.become(it.up); upper.become(it.upper); downer.become(it.downer); down.become(it.down)
            last = it.last; lastArea = it.lastArea
            under = it.under; bothWays = it.bothWays; soft1 = it.soft1; soft2 = it.soft2; near = it.near
            pastOne = it.pastOne; pastTwo = it.pastTwo; bentOne = it.bentOne; bentTwo = it.bentTwo; earIn = it.earIn; earPast = it.earPast; earBent = it.earBent
            phase = it.phase; held = it.held; before1 = it.before1; before2 = it.before2
        }

        fun next(x: Float, dirt: Dirt): Float {
            val bent = (if (dirt.now == DirtKind.CRUSHED) crushed(x / top) else amplified(x / top)) * top * makeup
            soft1 += (bent - soft1) * tone + TINY
            soft2 += (soft1 - soft2) * tone + TINY
            pastOne += (x - pastOne) * PAST + TINY
            pastTwo += (pastOne - pastTwo) * PAST + TINY
            bentOne += (soft2 - bentOne) * PAST + TINY
            bentTwo += (bentOne - bentTwo) * PAST + TINY
            val low = pastTwo
            val high = soft2 - bentTwo
            // The ear hears what is above 1.5 kHz better.
            earIn += (x - earIn) * EAR + TINY
            earPast += (low - earPast) * EAR + TINY
            earBent += (high - earBent) * EAR + TINY
            energyIn += (square(x + .6f * (x - earIn)) - energyIn) * SLOW
            energyPast += (square(low + .6f * (low - earPast)) - energyPast) * SLOW
            energyBent += (square(high + .6f * (high - earBent)) - energyBent) * SLOW
            val y = high * gain + low * past
            return if (mix == 1f) y else x + (y - x) * mix
        }

        /** An amplifier with [drive]. [x] goes from -1 to 1. */
        private fun amplified(x: Float): Float {
            under += (x - under) * tight + TINY
            var v = x - under
            if (octave > 0f) {
                val both = abs(v)
                bothWays += (both - bothWays) * .003f
                v += (both - bothWays) * octave * 2
            }
            // What only hisses is not made as loud as the music.
            val loud = abs(x)
            near += (loud - near) * if (loud > near) .02f else .0004f
            v *= square(near / (near + GATE))
            val d = drive
            up.put(v * d)
            val a = up.between()
            val b = up.middle()
            down.put(twice(a), twice(b))
            return down.half()
        }

        private fun twice(x: Float): Float {
            upper.put(x)
            val a = bend(upper.between().toDouble())
            val b = bend(upper.middle().toDouble())
            downer.put(a, b)
            return downer.half()
        }

        /** The mean of the bent curve on the way from the last sample to this one, which leaves out most of what is too high. */
        private fun bend(x: Double): Float {
            val u = x + bias()
            val area = areaOf(u)
            val way = u - last
            val y = if (abs(way) > 1e-4) (area - lastArea) / way else curveOf((u + last) / 2)
            last = u
            lastArea = area
            return y.toFloat()
        }

        /** Fewer steps in loudness and in time. */
        private fun crushed(x: Float): Float {
            // What is too high for the pace is taken away first, or chords would turn into noise.
            val edge = minOf(1f, 3.2f * pace)
            before1 += (x - before1) * edge + TINY
            before2 += (before1 - before2) * edge + TINY
            phase += pace
            if (phase < 1f) return held
            phase -= 1f
            val old = held
            val size = sqrt(minOf(1f, abs(before2)))
            val step = round(size * levels) / levels
            held = if (before2 < 0) -step * step else step * step
            // The jump falls between two samples.
            return old + (held - old) * minOf(1f, phase / pace)
        }
    }

    private fun bias() = if (now == DirtKind.FUZZ) .3 else .45
    private fun curveOf(u: Double) = curve(now, u)
    private fun areaOf(u: Double) = if (now == DirtKind.FUZZ) { val s = abs(u); if (s < 1) u * u / 2 else s - .5 } else sqrt(1 + u * u)

    /**
     * Twice as many samples and back. [size] on each side of a point that lies between two others. Every second one needs no
     * work at all.
     */
    private class Halfband(private val size: Int) {
        private val weights = weightsFor(size)
        private val ring = FloatArray(4 * size)
        private val other = FloatArray(4 * size)
        private var at = 0

        fun clear() {
            ring.fill(0f)
            other.fill(0f)
        }

        fun become(it: Halfband) {
            it.ring.copyInto(ring)
            it.other.copyInto(other)
            at = it.at
        }

        fun put(x: Float) {
            at = if (at == 0) 2 * size - 1 else at - 1
            ring[at] = x
            ring[at + 2 * size] = x
        }

        /** Two samples at the double rate. */
        fun put(first: Float, second: Float) {
            put(first)
            other[at] = second
            other[at + 2 * size] = second
        }

        fun between(): Float {
            var sum = 0f
            for (k in 0 until size) sum += weights[k] * (ring[at + size - 1 - k] + ring[at + size + k])
            return sum
        }

        fun middle(): Float = ring[at + size - 1]
        fun half(): Float = .5f * (between() + other[at + size])
    }

    private companion object {
        const val STEP = 16
        const val TINY = 1e-18f
        const val FADE = 1f / 960 // 20 ms
        const val POINTS = 33
        const val SILENT = SAMPLE_RATE / 20
        const val GATE = .003f
        val TOP_KEEPS = exp(-1 / (1.2 * SAMPLE_RATE)).toFloat()
        val SLOW = (1 - exp(-1 / (1.5 * SAMPLE_RATE))).toFloat()
        val GAIN_GLIDES = (1 - exp(-STEP / (.06 * SAMPLE_RATE))).toFloat()
        val PAST = pole(230.0)
        val CRUNCH_TIGHT = pole(28.0)
        val FUZZ_TIGHT = pole(25.0)
        const val EAR = .18f

        fun pole(hz: Double) = (1 - exp(-2 * PI * hz / SAMPLE_RATE)).toFloat()
        fun square(x: Float) = x * x

        fun driveOf(kind: DirtKind, a: Float): Float = if (kind == DirtKind.FUZZ) 1.1f * 500f.pow(a) else .14f * 400f.pow(a)

        /** From 24,000 samples a second to 2,000. */
        fun paceOf(a: Float): Float = .5f * .084f.pow(a)
        fun levelsOf(a: Float): Float = 26f * .09f.pow(a)

        fun curve(kind: DirtKind, u: Double) = if (kind == DirtKind.FUZZ) u.coerceIn(-1.0, 1.0) else u / sqrt(1 + u * u)

        /** How much each kind has to be turned up or down to come out as loud as it went in, for a chord of three plain tones. */
        val MAKEUP: Array<FloatArray> = Array(DirtKind.entries.size) { k ->
            val kind = DirtKind.entries[k]
            val chord = DoubleArray(4_800) { (sin(it * .0274) + sin(it * .0345) + sin(it * .0411)) / 3 * (1 - it / 9_600.0) }
            fun loud(all: DoubleArray): Double { val mean = all.average(); return sqrt(all.sumOf { (it - mean) * (it - mean) } / all.size) }
            FloatArray(POINTS) { p ->
                if (kind == DirtKind.CRUSHED) 1f else {
                    val drive = driveOf(kind, p / (POINTS - 1f))
                    (loud(chord) / loud(DoubleArray(chord.size) { curve(kind, chord[it] * drive) })).toFloat()
                }
            }
        }

        fun weightsFor(size: Int): FloatArray {
            // A sinc under a Kaiser window.
            fun bessel(x: Double): Double { var sum = 1.0; var term = 1.0; for (k in 1..30) { term *= (x / 2 / k).pow(2); sum += term }; return sum }
            val beta = 5.6
            val weights = DoubleArray(size) { k ->
                val x = k + .5
                val inside = x / (size + .0)
                sin(PI * x) / (PI * x) * bessel(beta * sqrt(1 - inside * inside)) / bessel(beta)
            }
            val sum = weights.sum() * 2
            return FloatArray(size) { (weights[it] / sum).toFloat() }
        }
    }
}
