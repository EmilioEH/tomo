package com.emilioeh.tomo.audio.check

/**
 * How fast an audio clock really runs, against the phone's own clock.
 *
 * Feed it running totals: "[frames][add] so far, at this moment". It draws the best straight line through all of
 * them, so late blocks even out. It allocates nothing, so an audio thread may call it. One thread at a time.
 */
class DriftMeter(private val nominalRate: Int) {
    private var firstFrames = 0L
    private var firstNanos = 0L
    private var lastFrames = 0L
    private var lastNanos = 0L
    private var count = 0L
    private var meanTime = 0.0
    private var meanFrames = 0.0
    private var timeSpread = 0.0
    private var together = 0.0

    /** Parts per million: +1000 means 0.1% fast. Null until there are 10 seconds in a row to go on. */
    val ppm: Double? get() = ppmOrNaN.takeIf { !it.isNaN() }

    /** The same without a null, which would cost an allocation on the audio thread. */
    val ppmOrNaN: Double
        get() {
            if (lastNanos - firstNanos < SHORTEST_NANOS || timeSpread == 0.0) return Double.NaN
            return (together / timeSpread / nominalRate - 1) * 1e6
        }

    fun add(frames: Long, nanos: Long) {
        if (count == 0L || isBreak(frames, nanos)) restart(frames, nanos)
        lastFrames = frames
        lastNanos = nanos

        val time = (nanos - firstNanos) / 1e9
        val done = (frames - firstFrames).toDouble()
        count++
        val timeStep = time - meanTime
        meanTime += timeStep / count
        meanFrames += (done - meanFrames) / count
        timeSpread += timeStep * (time - meanTime)
        together += timeStep * (done - meanFrames)
    }

    /** The sound paused or went back, so time before and after cannot share one line. */
    private fun isBreak(frames: Long, nanos: Long): Boolean {
        if (nanos < lastNanos || frames < lastFrames) return true
        val expected = (nanos - lastNanos) / 1e9 * nominalRate
        return expected - (frames - lastFrames) > nominalRate / 2
    }

    private fun restart(frames: Long, nanos: Long) {
        firstFrames = frames
        firstNanos = nanos
        count = 0
        meanTime = 0.0
        meanFrames = 0.0
        timeSpread = 0.0
        together = 0.0
    }

    private companion object {
        const val SHORTEST_NANOS = 10_000_000_000L
    }
}

/** How much faster one clock runs than another, when both were measured against the phone's. */
fun ppmBetween(fast: Double, slow: Double): Double = ((1 + fast / 1e6) / (1 + slow / 1e6) - 1) * 1e6
