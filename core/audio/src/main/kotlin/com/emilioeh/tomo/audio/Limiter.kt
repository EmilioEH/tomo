package com.emilioeh.tomo.audio

import kotlin.math.abs
import kotlin.math.exp

/**
 * Nothing gets past -1 dBFS. It sees a loud moment 2 ms before it is heard and turns down smoothly in time, so it
 * does not crackle. Sound below the limit comes out as it went in, only later. Left and right move together.
 */
internal class Limiter {
    /** How much later the sound comes out. */
    val delayFrames = LOOK_AHEAD

    private val waitingLeft = FloatArray(LOOK_AHEAD)
    private val waitingRight = FloatArray(LOOK_AHEAD)
    private var waitingAt = 0

    // The lowest gain any frame in the window asks for. Only frames that can still become the lowest stay in line.
    private val lineGain = DoubleArray(WINDOW)
    private val lineFrame = LongArray(WINDOW)
    private var lineStart = 0
    private var lineSize = 0
    private var frame = 0L

    // The mean over the same window turns a step down into a ramp that is finished exactly when the loud frame leaves.
    private val recent = DoubleArray(WINDOW) { 1.0 }
    private var recentAt = 0
    private var recentSum = WINDOW.toDouble()
    private var gain = 1.0

    fun process(left: FloatArray, right: FloatArray, frames: Int) {
        for (i in 0 until frames) {
            val loudest = maxOf(abs(left[i]), abs(right[i]))
            val lowest = lowestWith(if (loudest > CEILING) CEILING / loudest.toDouble() else 1.0)
            gain = if (lowest <= gain) lowest else gain + (lowest - gain) * RECOVER
            if (gain > 0.99999) gain = 1.0
            recentSum += gain - recent[recentAt]
            recent[recentAt] = gain
            if (++recentAt == WINDOW) recentAt = 0
            val now = (recentSum / WINDOW).toFloat()

            val l = waitingLeft[waitingAt]
            val r = waitingRight[waitingAt]
            waitingLeft[waitingAt] = left[i]
            waitingRight[waitingAt] = right[i]
            if (++waitingAt == LOOK_AHEAD) waitingAt = 0
            // The clamp only catches rounding.
            left[i] = (l * now).coerceIn(-CEILING, CEILING)
            right[i] = (r * now).coerceIn(-CEILING, CEILING)
        }
    }

    private fun lowestWith(wanted: Double): Double {
        while (lineSize > 0 && lineGain[(lineStart + lineSize - 1) % WINDOW] >= wanted) lineSize--
        val end = (lineStart + lineSize) % WINDOW
        lineGain[end] = wanted
        lineFrame[end] = frame
        lineSize++
        if (lineFrame[lineStart] <= frame - WINDOW) {
            lineStart = (lineStart + 1) % WINDOW
            lineSize--
        }
        frame++
        return lineGain[lineStart]
    }

    private companion object {
        const val LOOK_AHEAD = 96
        const val WINDOW = LOOK_AHEAD + 1
        const val CEILING = 0.891f // -1 dBFS
        val RECOVER = 1 - exp(-1 / (0.15 * SAMPLE_RATE))
    }
}
