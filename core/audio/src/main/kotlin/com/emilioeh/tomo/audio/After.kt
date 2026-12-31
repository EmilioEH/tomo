package com.emilioeh.tomo.audio

import com.emilioeh.tomo.audio.fx.Glide
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin

/**
 * What happens to all notes of a sound together.
 *
 * @property tone from -1 for dark to 1 for bright
 * @property body how much fuller the low end is
 * @property wobble how far the pitch goes up and down
 * @property level what keeps it as loud as it was
 * @property edge where bright begins, in Hz
 */
internal class After(val tone: Float, val body: Float, val wobble: Float, val level: Float, val edge: Double)

/** Does it. Every change glides, and at rest the sound comes out as it went in. Audio thread only. */
internal class Afterwards {
    private val tone = Glide(0f, .03)
    private val body = Glide(0f, .03)
    private val wobble = Glide(0f, .06)
    private val level = Glide(1f, .03)
    private val left = Side()
    private val right = Side()
    private var turns = 0.0
    private var at = 0

    // Worked out anew every few frames.
    private var count = 0
    private var dark = 1f
    private var bright = 0f
    private var sparkle = 0f

    /** [now] says how it is from the first note on. */
    fun set(after: After?, now: Boolean = false) {
        tone.target = after?.tone ?: 0f
        body.target = after?.body ?: 0f
        wobble.target = after?.wobble ?: 0f
        level.target = after?.level ?: 1f
        if (after != null) sparkle = (1 - exp(-2 * PI * after.edge / SAMPLE_RATE)).toFloat()
        if (!now) return
        tone.jump()
        body.jump()
        wobble.jump()
        level.jump()
    }

    val resting get() = tone.now == 0f && body.now == 0f && wobble.now == 0f && tone.target == 0f && body.target == 0f && wobble.target == 0f &&
        level.now == 1f && level.target == 1f

    fun process(toLeft: FloatArray, toRight: FloatArray, frames: Int) {
        for (i in 0 until frames) {
            val t = tone.next()
            val b = body.next()
            val w = wobble.next()
            if (count-- <= 0) {
                count = 15
                dark = if (t >= 0) 1f else (1 - exp(-2 * PI * 16_000 * .022.pow(-t.toDouble()) / SAMPLE_RATE)).toFloat()
                bright = maxOf(0f, t) * 2.8f
            }
            // At full dark the filter is far down, and near the middle it goes over to the sound as it is.
            val wet = minOf(1f, -t * 12).coerceAtLeast(0f)
            turns += RATE
            if (turns >= 1) turns -= 1
            var behind = 0f
            var loud = level.next()
            if (w != 0f) {
                behind = w * DEEP * (1 + sin(2 * PI * turns).toFloat())
                loud *= 1 - .16f * w * (1 + sin(2 * PI * turns + 1.2).toFloat())
            }
            toLeft[i] = left.next(toLeft[i], at, b, wet, behind) * loud
            toRight[i] = right.next(toRight[i], at, b, wet, behind) * loud
            at = (at + 1) and MASK
        }
    }

    private inner class Side {
        private val ring = FloatArray(SIZE)
        private var one = 0f
        private var two = 0f
        private var high = 0f
        private var low = 0f

        fun next(x: Float, at: Int, body: Float, wet: Float, behind: Float): Float {
            one += (x - one) * dark + TINY
            two += (one - two) * dark + TINY
            high += (x - high) * sparkle + TINY
            low += (x - low) * LOW + TINY
            val y = x + (two - x) * wet + (x - high) * bright + low * body
            ring[at] = y
            val whole = behind.toInt()
            val t = behind - whole
            if (t == 0f) return ring[(at - whole) and MASK]
            // The sample after the newest is not there yet, so the first one is a straight line.
            if (whole == 0) return y + (ring[(at - 1) and MASK] - y) * t
            return curve(ring[(at - whole + 1) and MASK], ring[(at - whole) and MASK], ring[(at - whole - 1) and MASK], ring[(at - whole - 2) and MASK], t)
        }
    }

    private companion object {
        const val SIZE = 256
        const val MASK = SIZE - 1
        const val TINY = 1e-18f
        const val RATE = 5.3 / SAMPLE_RATE

        /** At the most 45 cents up and down. */
        const val DEEP = 38f
        val LOW = (1 - exp(-2 * PI * 210 / SAMPLE_RATE)).toFloat()
    }
}
