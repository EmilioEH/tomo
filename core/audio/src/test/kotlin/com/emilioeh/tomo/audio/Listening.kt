package com.emilioeh.tomo.audio

import com.emilioeh.tomo.contracts.PlayGesture
import java.lang.management.ManagementFactory
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.test.assertTrue

internal const val RATE = 48_000

/** Left and right of a finished render. */
internal class Take(val left: FloatArray, val right: FloatArray) {
    val frames get() = left.size
    val mono = FloatArray(left.size) { (left[it] + right[it]) / 2 }
}

/** What to do at which frame. Things happen at the start of the block that holds the frame. */
internal class Script {
    private val steps = ArrayList<Pair<Int, (TomoAudioEngine) -> Unit>>()

    fun at(frame: Int, step: (TomoAudioEngine) -> Unit) = apply { steps += frame to step }
    fun play(frame: Int, gesture: PlayGesture) = at(frame) { it.perform(gesture) }

    fun render(frames: Int, block: Int = 128, engine: TomoAudioEngine = KotlinDspEngine()): Take {
        val left = FloatArray(frames)
        val right = FloatArray(frames)
        val out = FloatArray(block * 2)
        val waiting = steps.sortedBy { it.first }
        var next = 0
        var at = 0
        while (at < frames) {
            while (next < waiting.size && waiting[next].first <= at) waiting[next++].second(engine)
            engine.renderBlock(out, block, at * 1_000_000_000L / RATE)
            for (i in 0 until minOf(block, frames - at)) {
                left[at + i] = out[i * 2]
                right[at + i] = out[i * 2 + 1]
            }
            at += block
        }
        return Take(left, right)
    }
}

internal fun seconds(s: Double) = (s * RATE).toInt()

internal fun FloatArray.peak(from: Int = 0, to: Int = size): Float {
    var most = 0f
    for (i in from until to) most = maxOf(most, abs(this[i]))
    return most
}

/** Loudness in dB below a full-scale square wave. -120 is silence. */
internal fun FloatArray.rmsDb(from: Int = 0, to: Int = size): Double {
    var sum = 0.0
    for (i in from until to) sum += this[i].toDouble() * this[i]
    return 10 * log10(sum / (to - from) + 1e-12)
}

/** How much of [hz] there is, looked at through a smooth window. */
internal fun FloatArray.strengthAt(hz: Double, from: Int, to: Int): Double {
    var re = 0.0
    var im = 0.0
    val n = to - from
    val step = 2 * PI * hz / RATE
    for (i in 0 until n) {
        val value = this[from + i] * (0.5 - 0.5 * cos(2 * PI * i / n))
        re += value * cos(step * i)
        im += value * sin(step * i)
    }
    return sqrt(re * re + im * im) * 4 / n
}

internal fun hzOf(note: Int) = 440.0 * 2.0.pow((note - 69) / 12.0)

/** How far the tone near [note] is from it, in cents. Looks 60 cents to each side. */
internal fun FloatArray.centsOff(note: Int, from: Int, to: Int): Double {
    fun strongest(cents: IntProgression) = cents.maxBy { strengthAt(hzOf(note) * 2.0.pow(it / 1200.0), from, to) }
    val near = strongest(-60..60 step 10)
    return strongest(near - 10..near + 10).toDouble()
}

/** Roughly what is left after a phone's speaker, weighted for the ear: little below 500 Hz, a bit more above 2 kHz. */
internal fun FloatArray.throughPhoneSpeaker(): FloatArray {
    val low = Biquad.highPass(500.0)
    val ear = Biquad.highShelf(1_700.0, 4.0)
    return FloatArray(size) { ear.next(low.next(this[it].toDouble())).toFloat() }
}

internal class Biquad(private val b0: Double, private val b1: Double, private val b2: Double, private val a1: Double, private val a2: Double) {
    private var x1 = 0.0
    private var x2 = 0.0
    private var y1 = 0.0
    private var y2 = 0.0

    fun next(x: Double): Double {
        val y = b0 * x + b1 * x1 + b2 * x2 - a1 * y1 - a2 * y2
        x2 = x1; x1 = x; y2 = y1; y1 = y
        return y
    }

    companion object {
        fun highPass(hz: Double): Biquad {
            val w = 2 * PI * hz / RATE
            val alpha = sin(w) / (2 * 0.7071)
            val a0 = 1 + alpha
            return Biquad((1 + cos(w)) / 2 / a0, -(1 + cos(w)) / a0, (1 + cos(w)) / 2 / a0, -2 * cos(w) / a0, (1 - alpha) / a0)
        }

        fun highShelf(hz: Double, gainDb: Double): Biquad {
            val a = 10.0.pow(gainDb / 40)
            val w = 2 * PI * hz / RATE
            val c = cos(w)
            val s = 2 * sqrt(a) * sin(w) / (2 * 0.7071)
            val a0 = (a + 1) - (a - 1) * c + s
            return Biquad(
                a * ((a + 1) + (a - 1) * c + s) / a0, -2 * a * ((a - 1) + (a + 1) * c) / a0, a * ((a + 1) + (a - 1) * c - s) / a0,
                2 * ((a - 1) - (a + 1) * c) / a0, ((a + 1) - (a - 1) * c - s) / a0,
            )
        }
    }
}

/**
 * [block] makes no objects. While Java swaps in faster code it puts back an object or two of its own, a handful of times
 * and at a moment that depends on the computer. Anything of ours would come again and again, so [stretch] blocks in a row,
 * long enough for everything to happen that can happen, have to pass without a single byte. [notCounted] comes before each one, for what other threads do.
 */
internal inline fun assertMakesNoObjects(stretch: Int, stretches: Int = 12, notCounted: (Int) -> Unit = {}, block: (Int) -> Unit) {
    val meter = ManagementFactory.getThreadMXBean() as com.sun.management.ThreadMXBean
    val used = LongArray(stretches)
    for (i in 0 until stretch * stretches) {
        notCounted(i)
        val before = meter.currentThreadAllocatedBytes
        block(i)
        used[i / stretch] += meter.currentThreadAllocatedBytes - before
    }
    assertTrue(used.any { it == 0L }, "bytes in every $stretch blocks: ${used.toList()}")
}
