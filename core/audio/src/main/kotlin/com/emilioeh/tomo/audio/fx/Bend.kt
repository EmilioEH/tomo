package com.emilioeh.tomo.audio.fx

import com.emilioeh.tomo.audio.PIECE
import com.emilioeh.tomo.audio.curve
import kotlin.math.ceil
import kotlin.math.pow

internal fun interface Source {
    /** Writes its next frames into both, over what is there. */
    fun make(left: FloatArray, right: FloatArray, frames: Int)
}

/**
 * Bends the pitch of something that is made on the spot, like the wheel of a keyboard: it has more or fewer frames made and
 * plays them faster or slower. At rest it gives on every frame as it comes, and it gets there and back without a jump. Audio
 * thread only.
 */
internal class Bend(private val source: Source) {
    /** In half steps, up or down. */
    val much = Glide(0f, .025)

    // What was made and not heard yet. The first of them was the last one heard, for the curve.
    private val left = FloatArray(ROOM)
    private val right = FloatArray(ROOM)
    private val madeLeft = FloatArray(PIECE)
    private val madeRight = FloatArray(PIECE)
    private var have = 0
    private var at = 0.0
    private var on = false
    private var lastLeft = 0f
    private var lastRight = 0f

    fun make(toLeft: FloatArray, toRight: FloatArray, frames: Int) {
        if (!on && much.now == 0f && much.target == 0f) {
            source.make(toLeft, toRight, frames)
            lastLeft = toLeft[frames - 1]
            lastRight = toRight[frames - 1]
            return
        }
        if (!on) {
            on = true
            left[0] = lastLeft
            right[0] = lastRight
            have = 1
            at = 1.0
        }
        val from = ratio(much.now)
        for (i in 0 until frames) much.next()
        val to = ratio(much.now)
        var step = from
        var faster = (to - from) / frames
        if (from == 1.0 && to == 1.0) {
            // Back at its own pitch it may stand between two frames. So it goes a hair faster until it stands on one.
            val off = ceil(at - 1e-9) - at
            if (off < 1e-7) return giveRest(toLeft, toRight, frames)
            step = 1 + minOf(off / frames, HAIR)
            faster = 0.0
        }
        val end = at + step * (frames - 1) + faster * (frames - 1) * (frames - 2) / 2
        fill(maxOf(at, end).toInt() + 4)
        for (i in 0 until frames) {
            val whole = at.toInt()
            val t = (at - whole).toFloat()
            toLeft[i] = curve(left[whole - 1], left[whole], left[whole + 1], left[whole + 2], t)
            toRight[i] = curve(right[whole - 1], right[whole], right[whole + 1], right[whole + 2], t)
            at += step
            step += faster
        }
        keepFrom(at.toInt() - 1)
    }

    private fun giveRest(toLeft: FloatArray, toRight: FloatArray, frames: Int) {
        val first = (at + .5).toInt()
        val waits = minOf(have - first, frames)
        left.copyInto(toLeft, 0, first, first + waits)
        right.copyInto(toRight, 0, first, first + waits)
        if (first + waits < have) {
            at = (first + waits).toDouble()
            return keepFrom(first + waits - 1)
        }
        on = false
        if (waits < frames) {
            source.make(madeLeft, madeRight, frames - waits)
            madeLeft.copyInto(toLeft, waits, 0, frames - waits)
            madeRight.copyInto(toRight, waits, 0, frames - waits)
        }
        lastLeft = toLeft[frames - 1]
        lastRight = toRight[frames - 1]
    }

    private fun fill(wanted: Int) {
        while (have < wanted) {
            val count = minOf(PIECE, wanted - have)
            source.make(madeLeft, madeRight, count)
            madeLeft.copyInto(left, have, 0, count)
            madeRight.copyInto(right, have, 0, count)
            have += count
        }
    }

    private fun keepFrom(first: Int) {
        if (first <= 0) return
        left.copyInto(left, 0, first, have)
        right.copyInto(right, 0, first, have)
        have -= first
        at -= first
    }

    companion object {
        /** A whole octave is the most that there is room for. */
        const val MOST = 12f
        private const val ROOM = PIECE * 2 + 16
        private const val HAIR = .004

        fun ratio(halfSteps: Float): Double = if (halfSteps == 0f) 1.0 else 2.0.pow(halfSteps / 12.0)
    }
}
