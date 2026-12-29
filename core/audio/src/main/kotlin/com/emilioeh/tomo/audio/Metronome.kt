package com.emilioeh.tomo.audio

import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/** A small wooden tick, higher on the first beat of the bar. */
internal class Metronome {
    private val first = tick(hz = 1_760.0, level = 0.42)
    private val other = tick(hz = 1_318.5, level = 0.26)
    private var sound = other
    private var at = other.size

    /** Starts a tick [offset] frames into the next block. */
    fun tick(offset: Int, firstOfBar: Boolean) {
        sound = if (firstOfBar) first else other
        at = -offset
    }

    fun render(left: FloatArray, right: FloatArray, frames: Int) {
        for (i in 0 until frames) {
            if (at >= sound.size) return
            if (at >= 0) {
                left[i] += sound[at]
                right[i] += sound[at]
            }
            at++
        }
    }

    private fun tick(hz: Double, level: Double) = FloatArray(SAMPLE_RATE / 20) { i ->
        val t = (i + 0.5) / SAMPLE_RATE // half a frame in, so the very first frame is heard
        val wood = sin(2 * PI * hz * t) * exp(-t / 0.009) + 0.45 * sin(2 * PI * hz * 2.76 * t) * exp(-t / 0.003)
        (level * wood * (1 - i / (SAMPLE_RATE / 20.0))).toFloat()
    }
}
