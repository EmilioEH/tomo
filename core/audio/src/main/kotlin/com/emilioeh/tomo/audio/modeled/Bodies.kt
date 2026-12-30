// Ported to Kotlin from the "eurorack" and "stmlib" projects, https://github.com/pichenettes/eurorack
// Copyright 2014-2016 Emilie Gillet.
//
// Permission is hereby granted, free of charge, to any person obtaining a copy
// of this software and associated documentation files (the "Software"), to deal
// in the Software without restriction, including without limitation the rights
// to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
// copies of the Software, and to permit persons to whom the Software is
// furnished to do so, subject to the following conditions:
//
// The above copyright notice and this permission notice shall be included in
// all copies or substantial portions of the Software.
//
// THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
// IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
// FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
// AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
// LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
// OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN
// THE SOFTWARE.

package com.emilioeh.tomo.audio.modeled

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.pow

// Things that ring when they are struck or plucked. Pitches are parts of the sample rate, so .25 is 12 kHz.

internal fun ratio(semitones: Double) = 2.0.pow(semitones / 12)

/** A quick tangent that stays small near the top, which the filters are tuned to. */
private fun tanFast(f: Double) = f * (PI + f * f * (.3260 * PI.pow(3) + .1823 * PI.pow(5) * f * f))
private fun tanRough(f: Double) = f * (PI + .3736 * PI.pow(3) * f * f)

internal class Noise(private var seed: Int) {
    /** 0 to 1. */
    fun next(): Double {
        seed = seed * 1_664_525 + 1_013_904_223
        return (seed ushr 8) / 16_777_216.0
    }
}

/** A filter that can also ring by itself. */
internal class Ringer {
    var g = 0.0
        private set
    var r = 0.0
        private set
    var h = 0.0
        private set
    var one = 0.0
    var two = 0.0
    var low = 0.0
        private set
    var band = 0.0
        private set
    var high = 0.0
        private set

    fun set(f: Double, q: Double, rough: Boolean = false) {
        g = if (rough) tanRough(f) else tanFast(f)
        r = 1 / q
        h = 1 / (1 + r * g + g * g)
    }

    fun next(x: Double) {
        high = (x - r * one - g * one - two) * h
        band = g * high + one
        one = g * high + band
        low = g * band + two
        two = g * band + low
    }
}

/** Where the tones of a body lie: below .25 closer together than a string's, up to .3 like a string's, then ever wider, as in a bar. */
private fun stiffnessOf(structure: Double): Double = when {
    structure < .25 -> (structure - .25) * .25
    structure < .3 -> 0.0
    structure < .9 -> .01 * 10.0.pow((structure - .3) / .6 * 2.005) - .01
    else -> ((structure - .9) / .1).let { if (it >= .98) 2.0 else 1.5 - cos(it * it * PI) / 2 }
}

/**
 * A bar, a bowl or a bell: up to 60 tones, struck once.
 *
 * [brightness], [damping] (how long it rings) and [position] (where it is struck) go from 0 to 1.
 */
internal class Struck(f: Double, structure: Double, brightness: Double, damping: Double, position: Double) {
    private val mallet = Ringer()
    private var hit: Double
    private var tones: Int
    private var age = 0
    private val g = DoubleArray(MOST)
    private val rAndG = DoubleArray(MOST)
    private val h = DoubleArray(MOST)
    private val one = DoubleArray(MOST)
    private val two = DoubleArray(MOST)
    private val loud = DoubleArray(MOST)

    /** The odd tones, among them the lowest. */
    var odd = 0.0
        private set
    var even = 0.0
        private set

    init {
        val cutoff = minOf(f * ratio((brightness * (2 - brightness) - .5) * 96), .499)
        mallet.set(cutoff, 1.5, rough = true)
        hit = .25 * ratio(cutoff * cutoff * 24) / cutoff

        var stiffness = stiffnessOf(structure)
        var harmonic = f
        var stretch = 1.0
        var q = 500 * 10.0.pow(4 * damping)
        val shine = brightness * brightness * (1 - .2 * (1 - structure).pow(8))
        var keeps = shine * (2 - shine) * .85 + .15
        val keepsMore = structure * (2 - structure) * .1
        var count = 0
        for (i in 0 until MOST) {
            val at = harmonic * stretch
            if (at >= .49) break
            count++
            g[i] = tanFast(at)
            val r = 1 / (1 + at * q)
            rAndG[i] = r + g[i]
            h[i] = 1 / (1 + r * g[i] + g[i] * g[i])
            loud[i] = (.5 + .5 * cos(2 * PI * position * i)) * .125
            stretch += stiffness
            stiffness *= if (stiffness < 0) .93 else .98
            keeps += keepsMore * (1 - keeps)
            harmonic += f
            q *= keeps
        }
        tones = count
    }

    fun next() {
        mallet.next(hit)
        hit = 0.0
        val x = mallet.low
        odd = 0.0
        even = 0.0
        // The highest are gone first, and nobody has to work out silence.
        if (++age % 256 == 0) while (tones > 1 && abs(one[tones - 1]) + abs(two[tones - 1]) < 1e-8) tones--
        for (i in 0 until tones) {
            val high = (x - rAndG[i] * one[i] - two[i]) * h[i]
            val band = g[i] * high + one[i]
            one[i] = g[i] * high + band
            val low = g[i] * band + two[i]
            two[i] = g[i] * band + low
            if (i % 2 == 0) odd += band * loud[i] else even += band * loud[i]
        }
    }

    private companion object { const val MOST = 60 }
}

/** What has been, up to [size] frames ago. */
private class Past(size: Int) {
    val mask = Integer.highestOneBit(size * 2 - 1) - 1
    val line = DoubleArray(mask + 1)
    var at = 0

    fun write(x: Double) {
        line[at and mask] = x
        at--
    }

    fun read(late: Double): Double {
        val whole = late.toInt()
        val a = line[at + whole and mask]
        return a + (line[at + whole + 1 and mask] - a) * (late - whole)
    }

    fun smooth(late: Double): Double {
        val whole = late.toInt()
        val t = at + whole
        val before = line[t - 1 and mask]
        val x0 = line[t and mask]
        val x1 = line[t + 1 and mask]
        val c = (x1 - before) * .5
        val v = x0 - x1
        val w = c + v
        val a = w + v + (line[t + 2 and mask] - x0) * .5
        val f = late - whole
        return (((a * f) - (w + a)) * f + c) * f + x0
    }

    fun allpass(x: Double, late: Int, gain: Double): Double {
        val read = line[at + late and mask]
        val write = x + gain * read
        write(write)
        return -write * gain + read
    }
}

/**
 * A string. [bridge] above 0 makes it stiff like a thick wire, below 0 lets it buzz against a rounded bridge as on an
 * Indian lute.
 */
internal class Strung(f: Double, private val bridge: Double, brightness: Double, damping: Double, noiseSeed: Int) {
    private val noise = Noise(noiseSeed)
    private val string = Past(4_096)
    private val stretched = Past(2_048)
    private val delay = (1 / f).coerceIn(8.0, 4_000.0)
    private val late: Double
    private val keeps: Double
    private val shine = brightness * brightness
    private val softens = Ringer()
    private val rustles = ratio((brightness - 1) * 48)
    private var rustle = 0.0
    private var curve = 0.0
    private var x1 = 0.0
    private var x2 = 0.0
    private var before = 0.0
    private var centred = 0.0

    var out = 0.0
        private set

    /** What a second pickup hears. */
    var there = 0.0
        private set

    init {
        val low = damping * (2 - damping)
        val seconds = .07 * ratio(low * 96)
        keeps = ratio(maxOf(-120 * delay / (seconds * 48_000), -127.0))
        val cutoff = minOf(24 + damping * damping * 48 + shine * 24, 84.0)
        softens.set(minOf(f * ratio(cutoff), .499), .5)
        // The filters take time too, and it has to stay in tune.
        val shift = 1 - 2 * kotlin.math.atan(1 / ratio(cutoff)) / (2 * PI)
        late = delay * shift - 1
    }

    /** [frames] of it, for a string without a bridge: the same as [next], with all it needs at hand, because there are many of them. */
    fun run(x: DoubleArray, from: Double, moves: Double, here: DoubleArray, beside: DoubleArray, frames: Int) {
        val line = string.line
        val mask = string.mask
        var at = string.at
        val whole = late.toInt()
        val f = late - whole
        val straight = keeps * (1 + shine) * .5
        val sides = keeps * (1 - shine) * .25
        val g = softens.g
        val h = softens.h
        val rAndG = softens.r + g
        var one = softens.one
        var two = softens.two
        var a1 = x1
        var a2 = x2
        for (i in 0 until frames) {
            val t = at + whole
            val x0 = line[t and mask]
            val after = line[t + 1 and mask]
            val c = (after - line[t - 1 and mask]) * .5
            val v = x0 - after
            val w = c + v
            val a = w + v + (line[t + 2 and mask] - x0) * .5
            val s = (((a * f) - (w + a)) * f + c) * f + x0 + x[i]
            val high = (straight * a1 + sides * (s + a2) - rAndG * one - two) * h
            a2 = a1
            a1 = s
            val band = g * high + one
            one = g * high + band
            val low = g * band + two
            two = g * band + low
            line[at and mask] = low
            at--
            here[i] += low
            val position = from + moves * i
            val away = delay * (.5 - .98 * abs(position - .5))
            val steps = away.toInt()
            val near = line[at + steps and mask]
            beside[i] += near + (line[at + steps + 1 and mask] - near) * (away - steps)
        }
        string.at = at
        softens.one = one
        softens.two = two
        x1 = a1
        x2 = a2
    }

    fun next(x: Double, position: Double) {
        var s: Double
        if (bridge != 0.0) {
            rustle += rustles * ((2 * noise.next() - 1) / (.2 + rustles) - rustle)
            val much = if (bridge > .75) (4 * (bridge - .75)).pow(2) * .025 else 0.0
            val buzz = maxOf(-bridge, 0.0)
            val now = late * (1 + rustle * much - curve * buzz * buzz * .01)
            val split = if (bridge <= 0) 0.0 else now * bridge * (2 - bridge) * .475
            s = if (split >= 4 && now - split >= 4) stretched.allpass(string.smooth(now - split), split.toInt(), -.618 * bridge / (.15 + abs(bridge))) else string.smooth(now)
            centred = s - before + (1 - 20 / 48_000.0) * centred
            before = s
            s += buzz * (centred - s)
            val over = abs(s) - .025
            curve = (abs(over) + over) * if (s > 0) 1.0 else -1.5
        } else {
            s = string.smooth(late)
        }
        s += x
        val y = keeps * ((1 + shine) * .5 * x1 + (1 - shine) * .25 * (s + x2))
        x2 = x1
        x1 = s
        softens.next(y)
        out = softens.low
        string.write(out)
        there = string.read(delay * (.5 - .98 * abs(position - .5)))
    }
}

/**
 * A finger that plucks a string: a short rush of all tones at once. The original's is random, so there every pluck is a
 * little different. Here all notes of an instrument get the same one, stretched, or one would be dull beside the next.
 */
internal class Finger(f: Double, brightness: Double, private val position: Double) {
    private val soft = Ringer()
    private val line = Past(256)
    private val frames: Int
    private var at = 0
    private val period: Double

    init {
        var comb = 1 / f * (position * .9 + .05)
        frames = maxOf(comb.toInt(), 4)
        while (comb >= 255) comb *= .5
        period = comb
        soft.set(minOf(8 * minOf(f * ratio((brightness * (2 - brightness) - .5) * 96), .499), .499), 1.0, rough = true)
    }

    fun next(): Double {
        var x = 0.0
        if (at < frames) {
            val from = at * RUSH.size / frames
            val to = maxOf((at + 1) * RUSH.size / frames, from + 1)
            for (i in from until to) x += RUSH[i]
            x /= to - from
            at++
        }
        x += (1 - position) * .8 * line.read(period)
        line.write(x)
        soft.next(x)
        return soft.low
    }

    private companion object {
        val RUSH = DoubleArray(2_048).also { rush ->
            val noise = Noise(5)
            for (k in 1..256) {
                val turn = noise.next()
                for (i in rush.indices) rush[i] += .1 * cos(2 * PI * (k * i / 2_048.0 + turn))
            }
        }
    }
}

/** A plucked string with others beside it that only ring along, as loud as [halo]. [others] are how far away they are, in semitones. */
internal class Lute(f: Double, bridge: Double, private val brightness: Double, damping: Double, private val position: Double, others: DoubleArray, halo: Double, seed: Int) {
    private val finger = Finger(f, brightness, position)
    private val first = Strung(f, bridge, brightness, damping, seed + 1)
    private val count = others.size + 1
    private val along = Array(others.size) { i ->
        val shine = brightness * (2 - brightness)
        val rings = .7 + damping * .27
        Strung(f * ratio(others[i]), 0.0, shine * (2 - shine), rings + (i + 1.0) / count * (.95 - rings), seed + 2 + i)
    }
    private val gain = .2 / count * halo
    private val heres = DoubleArray(PIECE)
    private val theres = DoubleArray(PIECE)
    private val passed = DoubleArray(PIECE)
    private var at = PIECE
    private var pieces = 0

    var here = 0.0
        private set
    var there = 0.0
        private set

    fun next() {
        if (at == PIECE) more()
        here = heres[at]
        there = theres[at++]
    }

    private fun more() {
        at = 0
        for (i in 0 until PIECE) {
            first.next(finger.next(), position)
            heres[i] = first.out
            theres[i] = first.there
            passed[i] = gain * (first.out - first.there)
        }
        val moves = (.5 - abs(.5 - position)) * .9
        for (i in along.indices) {
            val turns = PACES[i % PACES.size] * PIECE / 48_000
            val from = position + moves * swing(pieces * turns)
            along[i].run(passed, from, (position + moves * swing((pieces + 1) * turns) - from) / PIECE, heres, theres, PIECE)
        }
        pieces++
    }

    /** Between -1 and 1 like a pendulum, nearly. */
    private fun swing(turns: Double): Double {
        val t = turns - floor(turns)
        val half = if (t < .5) t * 2 else t * 2 - 1
        val bow = 4 * half * (1 - half)
        return if (t < .5) bow else -bow
    }

    private companion object {
        val PACES = doubleArrayOf(.4, .35, .23, .211, .2, .171)
        const val PIECE = 128
    }
}
