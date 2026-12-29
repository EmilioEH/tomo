package com.emilioeh.tomo.audio.check

import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

private const val RATE = 48_000

/** Short 3 kHz clicks at known moments, for the phone to play and hear back. Stereo, 48 kHz. */
class ClickTrain(private val count: Int = 20, private val firstFrame: Int = RATE, private val gapFrames: Int = RATE / 2) {
    /** The frame where each click starts. */
    val starts: List<Int> = List(count) { firstFrame + it * gapFrames }

    /** Long enough for the last click to come back. */
    val totalFrames: Int = firstFrame + count * gapFrames

    private val click = FloatArray(RATE / 200) { i -> // 5 ms
        (0.8 * exp(-i / (0.0015 * RATE)) * sin(2 * PI * 3_000 * i / RATE)).toFloat()
    }

    /** Fills [output] with the [frames] that start at [atFrame]. Allocates nothing. */
    fun render(output: FloatArray, frames: Int, atFrame: Long) {
        for (i in 0 until frames) {
            val sinceFirst = atFrame + i - firstFrame
            val inClick = if (sinceFirst < 0 || sinceFirst / gapFrames >= count) click.size else (sinceFirst % gapFrames).toInt()
            val sample = if (inClick < click.size) click[inClick] else 0f
            output[i * 2] = sample
            output[i * 2 + 1] = sample
        }
    }
}

/** The quiet, steady tone of the 10-minute run. It fades in over 50 ms. Stereo, 48 kHz. Allocates nothing. */
fun renderTone(output: FloatArray, frames: Int, atFrame: Long) {
    for (i in 0 until frames) {
        val frame = atFrame + i
        val fade = minOf(1.0, frame / (0.05 * RATE))
        val wave = sin(2 * PI * ((frame * TONE_HZ) % RATE) / RATE)
        val sample = (TONE_LEVEL * fade * wave).toFloat()
        output[i * 2] = sample
        output[i * 2 + 1] = sample
    }
}

private const val TONE_HZ = 440
private const val TONE_LEVEL = 0.2
