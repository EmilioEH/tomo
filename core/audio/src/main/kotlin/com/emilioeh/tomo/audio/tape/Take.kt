package com.emilioeh.tomo.audio.tape

import com.emilioeh.tomo.audio.SAMPLE_RATE
import com.emilioeh.tomo.audio.curve
import kotlin.math.abs
import kotlin.math.round

/** How many bars a loop's little sound wave has. */
const val PEAKS = 32

/** Sound goes on tape at half its level, so that layers have room. */
internal const val ON_TAPE = 0.5f

/** One recording. Once it is finished, nothing changes it any more. */
internal class Take(val reel: Reel, val framesPerBeat: Int, bars: Int) {
    var bars = bars
        private set
    var frames = bars * 4 * framesPerBeat
        private set

    /** The loudest moment in each part of it, 0 to 1. For the picture only. */
    val peaks = FloatArray(PEAKS)
    /** False while its last moments are still on their way to tape. */
    @Volatile var finished = false
    @Volatile var hasPhone = false
    @Volatile var hasFm1 = false

    /** For a recording that ended early. */
    fun shorten(bars: Int) {
        val before = frames
        this.bars = bars
        frames = bars * 4 * framesPerBeat
        // The picture was drawn for the whole length. From the end, so that nothing is overwritten before it was read.
        for (i in PEAKS - 1 downTo 0) peaks[i] = peaks[(i.toLong() * frames / before).toInt()]
    }

    fun add(frame: Int, left: Float, right: Float) {
        val pcm = reel.pcm
        val at = frame * 2
        pcm.put(at, (pcm.get(at) + round(left * TO_TAPE).toInt()).coerceIn(-32_768, 32_767).toShort())
        pcm.put(at + 1, (pcm.get(at + 1) + round(right * TO_TAPE).toInt()).coerceIn(-32_768, 32_767).toShort())
        val part = (frame.toLong() * PEAKS / frames).toInt()
        val loud = maxOf(abs(left), abs(right))
        if (loud > peaks[part]) peaks[part] = loud
    }

    /** A soft end where the recording broke off. */
    fun fadeBefore(frame: Int) {
        for (i in 1..minOf(FADE, frame)) for (side in 0..1) {
            val at = (frame - i) * 2 + side
            reel.pcm.put(at, (reel.pcm.get(at) * i / FADE).toShort())
        }
    }

    fun findPeaks() {
        for (part in 0 until PEAKS) {
            var most = 0
            for (frame in (part.toLong() * frames / PEAKS).toInt() until ((part + 1L) * frames / PEAKS).toInt()) {
                most = maxOf(most, abs(reel.pcm.get(frame * 2).toInt()), abs(reel.pcm.get(frame * 2 + 1).toInt()))
            }
            peaks[part] = most / TO_TAPE
        }
    }

    fun at(frame: Int, side: Int): Float = reel.pcm.get(frame * 2 + side) * FROM_TAPE

    /** Between frames, around the seam too. */
    fun between(position: Double, side: Int): Float {
        val whole = position.toInt()
        val t = (position - whole).toFloat()
        if (t == 0f) return at(whole, side)
        val before = if (whole == 0) frames - 1 else whole - 1
        val next = if (whole + 1 >= frames) 0 else whole + 1
        val after = if (next + 1 >= frames) 0 else next + 1
        return curve(at(before, side), at(whole, side), at(next, side), at(after, side), t)
    }

    companion object {
        private const val TO_TAPE = ON_TAPE * 32_767f
        private const val FROM_TAPE = 1 / TO_TAPE
        const val FADE = SAMPLE_RATE / 100 // 10 ms
    }
}
