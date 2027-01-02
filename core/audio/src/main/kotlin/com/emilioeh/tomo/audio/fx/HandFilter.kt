package com.emilioeh.tomo.audio.fx

import com.emilioeh.tomo.audio.SAMPLE_RATE
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.tan

/**
 * The filter under his finger on Live. To one side it closes from above, to the other from below, and in the middle it is not
 * there. Each way a track is played goes through filters of its own, and all of them stand alike. Audio thread only.
 */
internal class HandFilter(ways: Int) {
    val place = Glide(0f, .02)
    val moves get() = on || place.target != 0f
    private val states = Array(ways) { FloatArray(STATE) }
    private var on = false

    // How far open at the start of a piece, and how that changes with each frame. The first of two is the one from above.
    private val open = FloatArray(2)
    private val opens = FloatArray(2)
    private val much = FloatArray(2)
    private val mores = FloatArray(2)

    fun begin(frames: Int) {
        val from = place.now
        if (!on && from == 0f && place.target != 0f) for (state in states) state.fill(0f)
        for (i in 0 until frames) place.next()
        val to = place.now
        on = from != 0f || to != 0f
        if (!on) return
        set(0, maxOf(0f, -from), maxOf(0f, -to), frames)
        set(1, maxOf(0f, from), maxOf(0f, to), frames)
    }

    fun settle() {
        place.jump()
        on = false
    }

    private fun set(which: Int, from: Float, to: Float, frames: Int) {
        open[which] = openAt(which, from)
        opens[which] = (openAt(which, to) - open[which]) / frames
        much[which] = (from / FULL).coerceAtMost(1f)
        mores[which] = ((to / FULL).coerceAtMost(1f) - much[which]) / frames
    }

    private fun openAt(which: Int, far: Float): Float {
        val hertz = if (which == 0) HIGHEST * (MUFFLED / HIGHEST).pow(far) else LOWEST * (THIN / LOWEST).pow(far)
        return tan(PI * hertz / SAMPLE_RATE).toFloat()
    }

    fun process(way: Int, left: FloatArray, right: FloatArray, frames: Int) {
        if (!on) return
        pass(states[way], 0, left, frames)
        pass(states[way], 4, right, frames)
    }

    private fun pass(state: FloatArray, at: Int, sound: FloatArray, frames: Int) {
        var g0 = open[0]
        var g1 = open[1]
        var m0 = much[0]
        var m1 = much[1]
        var a = state[at]
        var b = state[at + 1]
        var c = state[at + 2]
        var d = state[at + 3]
        for (i in 0 until frames) {
            g0 += opens[0]
            g1 += opens[1]
            m0 += mores[0]
            m1 += mores[1]
            var x = sound[i]
            // Two filters of the kind that can be moved while they sound (after Zavalishin): what passes below, then what passes above.
            val high0 = (x - (g0 + RING) * a - b) / (1 + g0 * (g0 + RING))
            val band0 = g0 * high0 + a
            val low0 = g0 * band0 + b
            a = g0 * high0 + band0
            b = g0 * band0 + low0
            x += (low0 - x) * m0
            val high1 = (x - (g1 + RING) * c - d) / (1 + g1 * (g1 + RING))
            val band1 = g1 * high1 + c
            val low1 = g1 * band1 + d
            c = g1 * high1 + band1
            d = g1 * band1 + low1
            sound[i] = x + (high1 - x) * m1
        }
        state[at] = quiet(a)
        state[at + 1] = quiet(b)
        state[at + 2] = quiet(c)
        state[at + 3] = quiet(d)
    }

    /** Numbers near nothing are slow to reckon with. */
    private fun quiet(value: Float) = if (abs(value) < 1e-15f) 0f else value

    private companion object {
        const val STATE = 8

        /** So close to the middle it fades in, and from there on it is all there. */
        const val FULL = .06f
        const val HIGHEST = 20_000f
        const val MUFFLED = 180f
        const val LOWEST = 20f
        const val THIN = 4_500f

        /** Its ring where it cuts: 1.41 would be none at all. */
        const val RING = .9f
    }
}
