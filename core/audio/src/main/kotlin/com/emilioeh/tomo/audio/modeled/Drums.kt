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
import kotlin.math.sin

// The circuits of two classic drum machines, worked out part by part. One hit each, at 48 kHz, for a softer or harder
// [touch] from 0 to 1. Pitches are parts of the sample rate, everything else goes from 0 to 1.

private const val RATE = 48_000.0

internal fun softClip(x: Double) = if (x < -3) -1.0 else if (x > 3) 1.0 else x * (27 + x * x) / (27 + 9 * x * x)

private fun diode(x: Double) = if (x >= 0) x else (x * 2).let { .7 * it / (1 + abs(it)) }

/** What the first kick circuit was: a filter that rings when a short pulse hits it. */
internal class RoundKick(touch: Double, private val f: Double, tone: Double, decay: Double, private val attack: Double, private val bends: Double) {
    private val body = Ringer()
    private val scale = .001 / f
    private val q = 1_500 * ratio(decay * 80)
    private val opens = minOf(4 * f * ratio(tone * 108), 1.0)
    private val leak = .08 * (tone + .25)
    private val height = 3 + 7 * touch
    private var left = 48
    private var bending = 288
    private var pulse = 0.0
    private var pulseSoft = 0.0
    private var bend = 0.0
    private var again = 0.0
    private var low = 0.0
    private var out = 0.0

    fun next(): Double {
        if (left > 0) pulse = if (--left > 0) height else height - 1 else pulse *= 1 - 1 / (.0002 * RATE)
        pulseSoft += (pulse - pulseSoft) / (.0001 * RATE)
        val hit = diode(pulse - pulseSoft + pulse * .044)
        var up = 0.0
        if (bending > 0) {
            up = 1.0
            again = if (--bending > 0) 0.0 else -.8
        } else again *= 1 - 1 / (.05 * RATE)
        bend += (up - bend) / (.0001 * RATE)
        val punch = .7 + diode(10 * low - 1)
        val now = (f * (1 + bend * 1.7 * attack + punch * .08 * bends)).coerceIn(0.0, .4)
        body.set(now, 1 + q * now, rough = true)
        body.next((hit - again * .2) * scale)
        low = body.low
        out += (hit * leak + body.band - out) * opens
        return out
    }
}

internal class RoundSnare(touch: Double, f: Double, tone: Double, decay: Double, snappy: Double, seed: Int) {
    private val noise = Noise(seed)
    private val modes = Array(5) { Ringer() }
    private val loud = DoubleArray(5)
    private val rattle = Ringer()
    private val wires = (snappy * 1.1 - .05).coerceIn(0.0, 1.0)
    private val leak = snappy * (2 - snappy) * .1
    private val fades = 1 - .0017 * ratio(-decay * (50 + snappy * 10))
    private val height = 3 + 7 * touch
    private var left = 48
    private var pulse = 0.0
    private var pulseSoft = 0.0
    private var rush = 2.0

    init {
        val q = 2_000 * ratio(decay * (1 + decay * (decay - 1)) * 84)
        val at = doubleArrayOf(1.0, 2.0, 3.18, 4.16, 5.62)
        for (i in 0..4) minOf(f * at[i], .499).let { modes[i].set(it, 1 + it * if (i == 0) q else q * .25) }
        if (tone < 2 / 3.0) {
            val t = tone * 1.5
            loud[0] = 1.5 + (1 - t) * (1 - t) * 4.5
            loud[1] = 2 * t + .15
        } else {
            var t = (tone - 2 / 3.0) * 3
            loud[0] = 1.5 - t * .5
            loud[1] = 2.15 - t * .7
            for (i in 2..4) { loud[i] = t; t *= t }
        }
        val hiss = minOf(f * 16, .499)
        rattle.set(hiss, 1 + hiss * 1.5)
    }

    fun next(): Double {
        if (left > 0) pulse = if (--left > 0) height else height - 1 else pulse *= 1 - 1 / (.0001 * RATE)
        pulseSoft += (pulse - pulseSoft) * .75
        var shell = 0.0
        for (i in 0..4) {
            val x = if (i == 0) pulse - pulseSoft + .006 * pulse else .026 * pulse
            modes[i].next(x)
            shell += loud[i] * (modes[i].band + x * leak)
        }
        rush *= fades
        rattle.next(maxOf(2 * noise.next() - 1, 0.0) * rush * wires * 2)
        return rattle.band + softClip(shell) * (1 - wires)
    }
}

/** Both hats: six square tones that fit nowhere, or three pairs of tones multiplied with each other. */
internal class Metal(touch: Double, f: Double, tone: Double, private val decay: Double, noisiness: Double, private val paired: Boolean, seed: Int) {
    private val noise = Noise(seed)
    private val phase = DoubleArray(6)
    private val step: DoubleArray
    private val colour = Ringer()
    private val thin = Ringer()
    private val fades = 1 - .003 * ratio(-decay * 84)
    private val cuts = 1 - .0025 * ratio(-decay * 36)
    private val dirt = noisiness * noisiness
    private val clock = minOf(f * (16 + 16 * (1 - dirt)), .5)
    private var ticks = 0.0
    private var held = 0.0
    private var loud = (1.5 + .5 * (1 - decay)) * (.3 + .7 * touch)

    init {
        val from = 2 * f
        step = if (paired) DoubleArray(6) { PAIRS[it] / RATE * from / (.01 + from) } else DoubleArray(6) { minOf(from * SQUARES[it], .499) }
        val cutoff = minOf(150 / RATE * ratio(tone * 72), 16_000 / RATE)
        colour.set(cutoff, if (paired) 1.0 else 3 + 3 * tone)
        thin.set(cutoff, .5)
    }

    fun next(): Double {
        for (i in 0..5) { phase[i] += step[i]; if (phase[i] >= 1) phase[i] -= 1.0 }
        var x = 0.0
        if (paired) for (i in 0..4 step 2) x += square(phase[i], step[i]) * saw(phase[i + 1], step[i + 1])
        else { for (i in 0..5) if (phase[i] >= .5) x++; x = .33 * x - 1 }
        colour.next(x)
        x = colour.band
        ticks += clock
        if (ticks >= 1) { ticks -= 1.0; held = noise.next() - .5 }
        x += dirt * (held - x)
        loud *= if (loud > .5 || !paired) fades else cuts
        x = if (paired) x * loud else (x * if (x > 0) 4.0 else .1).let { (it / (1 + abs(it)) + .1) * loud }
        thin.next(x)
        return thin.high
    }

    private fun saw(phase: Double, step: Double) = 2 * phase - 1 - edge(phase, step)
    private fun square(phase: Double, step: Double) = (if (phase < .5) 1.0 else -1.0) + edge(phase, step) - edge(if (phase < .5) phase + .5 else phase - .5, step)
    private fun edge(phase: Double, step: Double) = when {
        phase < step -> (phase / step).let { it + it - it * it - 1 }
        phase > 1 - step -> ((phase - 1) / step).let { it * it + it + it + 1 }
        else -> 0.0
    }

    private companion object {
        val SQUARES = doubleArrayOf(1.0, 1.304, 1.466, 1.787, 1.932, 2.536)
        val PAIRS = doubleArrayOf(200.0, 7_530.0, 510.0, 8_075.0, 730.0, 10_500.0)
    }
}

/** The harder kick that came later: one tone that falls, and a click. */
internal class HardKick(touch: Double, private val f: Double, private val tone: Double, decay: Double, dirt: Double, private val falls: Double, fallTime: Double, seed: Int) {
    private val noise = Noise(seed)
    private val dirty = dirt * maxOf(1 - 8 * f, 0.0)
    private val fallFades = 1 - 1 / (.008 * (1 + fallTime * fallTime * 4) * RATE)
    private val fades = 1 - 1 / (.02 * RATE) * ratio(-decay * decay * 60)
    private val opens = minOf(4 * f * ratio(tone * 108), 1.0)
    private val click = Ringer().apply { set(5_000 / RATE, 2.0) }
    private var clickLow = 0.0
    private var clickHigh = 0.0
    private var airLow = 0.0
    private var airHigh = 0.0
    private var phase = .25
    private var shakes = 0.0
    private var fall = 1.0
    private var fallSoft = 0.0
    private var body = .3 + .7 * touch
    private var bodySoft = 0.0
    private var start = body
    private var startSoft = 0.0
    private var holds = 48
    private var waits = 62
    private var out = 0.0

    fun next(): Double {
        shakes += (noise.next() - .5 - shakes) * .002
        if (waits > 0) { waits--; phase = .25 } else {
            fall *= fallFades
            phase += minOf(f * (1 + falls * 3.5 * fallSoft), .5)
            if (phase >= 1) phase -= 1.0
        }
        if (holds > 0) holds-- else { body *= fades; start *= 1 - 1 / (.005 * RATE) }
        bodySoft += (body - bodySoft) * .1
        startSoft += (start - startSoft) * .1
        fallSoft += (fall - fallSoft) * .1

        val x = if (holds > 0) 0.0 else 1.0
        clickLow += (x - clickLow) * if (x > clickLow) .5 else .1
        clickHigh += (clickLow - clickHigh) * .04
        click.next(clickLow - clickHigh)
        airLow += (noise.next() - airLow) * .05
        airHigh += (airLow - airHigh) * .005

        val mix = -valve(bent(phase + shakes * dirty), bodySoft) - (click.low + airLow - airHigh) * startSoft * tone
        out += (mix - out) * opens
        return out
    }

    private fun bent(at: Double): Double {
        val p = at - kotlin.math.floor(at)
        val triangle = (if (p < .5) p else 1 - p) * 4 - 1
        val rough = 2 * triangle / (1 + abs(triangle))
        return rough + (1 - dirty) * (sin(2 * PI * (p + .75)) - rough)
    }

    private fun valve(x: Double, gain: Double) = ((x - .6) * gain).let { 3 * it / (2 + abs(it)) + gain * .3 }
}

internal class HardSnare(touch: Double, private val f: Double, bends: Double, decay: Double, snappy: Double, seed: Int) {
    private val noise = Noise(seed)
    private val bend = bends * bends
    private val wires = (snappy * 1.1 - .05).coerceIn(0.0, 1.0)
    private val drumFades = 1 - 1 / (.015 * RATE) * ratio(-decay * (1 + decay * (decay - 1)) * 72 - bend * 12 + snappy * 7)
    private val wireFades = 1 - 1 / (.01 * RATE) * ratio(-decay * 60 - snappy * 7)
    private val bright = Ringer().apply { set(minOf(35 * f, .499), .5 + 2 * wires) }
    private val thins = PI * minOf(10 * f, .45)
    private val closes = PI * minOf(3 * f, .45)
    private var a = 0.0
    private var b = 0.0
    private var drum = .3 + .7 * touch
    private var wire = drum
    private var fall = 1.0
    private var holds = ((.04 + decay * .03) * RATE).toInt()
    private var drumLow = 0.0
    private var wireLow = 0.0
    private var even = false

    fun next(): Double {
        even = !even
        // Its long tail is what is left of the shell.
        if (drum > .03 || even) drum *= drumFades
        if (holds > 0) holds-- else wire *= wireFades
        fall *= 1 - 1 / (.007 * RATE)
        val much = ((.125 - f) * 8).coerceIn(0.0, 1.0).let { it * it * bend }
        val early = ((if (a > .5) -1 else 1) + (if (b > .5) -1 else 1)) * much * .025
        val step = f * (1 + bend * 4 * fall)
        a += step
        b += step * 1.47
        // The two tones pull at each other, which is where its grit comes from.
        if (much > .1) {
            if (a >= 1 + early) a = 1 - a
            if (b >= 1 + early) b = 1 - b
        } else {
            if (a >= 1) a -= 1.0
            if (b >= 1) b -= 1.0
        }
        val shell = (-.1 + bent(a) * .6 + bent(b) * .25) * drum * kotlin.math.sqrt(1 - wires)
        drumLow += (shell - drumLow) * closes / (1 + closes)
        bright.next(noise.next())
        wireLow += (bright.low - wireLow) * thins / (1 + thins)
        return drumLow + (bright.low - wireLow + .1) * (wire + fall) * kotlin.math.sqrt(wires)
    }

    private fun bent(p: Double) = ((if (p < .5) p else 1 - p) * 4 - 1.3).let { 2 * it / (1 + abs(it)) }
}
