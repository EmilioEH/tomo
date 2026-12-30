package com.emilioeh.tomo.audio.groove

import com.emilioeh.tomo.audio.sampler.Sound
import com.emilioeh.tomo.audio.tape.ON_TAPE
import kotlin.math.abs
import kotlin.math.round

/**
 * Remembers how the parts sounded lately, so that notes can go backwards and fast under his finger just like recorded
 * loops. What lies ahead is taken from the round before. Audio thread only.
 */
internal class HeardTape {
    private val pcm = Sound.blank(SIZE * 2)
    private var written = 0L
    private var pulled = 0f // how much of it is heard, against the parts as they come

    /** What the parts play just now. */
    fun remember(left: FloatArray, right: FloatArray, frames: Int) {
        val pcm = pcm ?: return
        for (i in 0 until frames) {
            val at = ((written + i) and MASK).toInt() * 2
            pcm.put(at, toTape(left[i]))
            pcm.put(at + 1, toTape(right[i]))
        }
        written += frames
    }

    /**
     * Puts the tape under his finger in place of the parts, or lets them come back. Call right after [remember].
     * [behind] is how many frames the tape is behind the beat at the first frame, [speed] is its speed there, and that
     * changes by [faster] with each frame. A round of the jam has [round] frames.
     */
    fun process(toLeft: FloatArray, toRight: FloatArray, frames: Int, pulls: Boolean, behind: Double, speed: Double, faster: Double, round: Double) {
        if (pcm == null || !pulls && pulled == 0f) return
        val now = written - frames
        var back = behind.mod(round)
        for (i in 0 until frames) {
            pulled = if (pulls) minOf(1f, pulled + 1f / FADE) else maxOf(0f, pulled - 1f / FADE)
            val pace = speed + faster * i
            val at = now + i - back
            // Right at the beat there is nothing newer to read, so there the round before takes over.
            val fresh = ((back - 2) / FADE).coerceIn(0.0, 1.0).toFloat()
            val loud = pulled * minOf(1.0, abs(pace) * SOFTER_WHEN_SLOW).toFloat()
            for (side in 0..1) {
                val to = if (side == 0) toLeft else toRight
                var tape = 0f
                if (fresh > 0) tape += fresh * between(at, side)
                if (fresh < 1) tape += (1 - fresh) * between(at - round, side)
                to[i] = to[i] * (1 - pulled) + tape * loud
            }
            back += 1 - pace
            if (back >= round) back -= round else if (back < 0) back += round
        }
    }

    private fun between(at: Double, side: Int): Float {
        val whole = kotlin.math.floor(at).toLong()
        if (whole < 0 || whole < written - SIZE || whole + 1 >= written) return 0f
        val part = (at - whole).toFloat()
        val a = one(whole, side)
        return a + (one(whole + 1, side) - a) * part
    }

    private fun one(frame: Long, side: Int) = pcm!!.get((frame and MASK).toInt() * 2 + side) / (32_767f * ON_TAPE)

    private fun toTape(value: Float) = round(value * ON_TAPE * 32_767f).toInt().coerceIn(-32_768, 32_767).toShort()

    private companion object {
        const val SIZE = 1 shl 21 // 43 seconds
        const val MASK = SIZE - 1L
        const val FADE = 240
        const val SOFTER_WHEN_SLOW = 4.0
    }
}
