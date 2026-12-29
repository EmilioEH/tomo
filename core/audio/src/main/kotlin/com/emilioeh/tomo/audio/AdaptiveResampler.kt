package com.emilioeh.tomo.audio

/**
 * Finds the speed at which to read a buffer so that it stays half full, although the clock that fills it runs a
 * little fast or slow. It goes by the average level of several seconds, because USB sound arrives in lumps.
 */
internal class AdaptiveResampler {
    private var average = 0.0
    private var learned = 0.0
    private var usual = 0.0
    private var watched = 0.0

    /** How much faster than planned to read. 0.001 is 0.1%. */
    var bend = 0.0
        private set

    fun reset() {
        average = 0.0
        learned = 0.0
        usual = 0.0
        watched = 0.0
        bend = 0.0
    }

    /** [level] is the seconds of sound in the buffer, [elapsed] the seconds since the last call. */
    fun follow(level: Double, elapsed: Double) {
        if (watched < FIRST_SECONDS) { // what is usual depends on how the lumps fall
            usual += level * elapsed
            watched += elapsed
            if (watched >= FIRST_SECONDS) usual /= watched
            return
        }
        val tooMuch = level - usual
        average += (tooMuch - average) * (elapsed / SETTLE_SECONDS).coerceAtMost(1.0)
        learned = (learned + average * SPRING * elapsed).coerceIn(-MOST, MOST)
        bend = (learned + average * PUSH).coerceIn(-MOST, MOST)
    }

    private companion object {
        const val FIRST_SECONDS = 1.0
        const val SETTLE_SECONDS = 2.0
        const val PUSH = 0.1
        const val SPRING = 0.0025

        /** Just under 3 cents. The widest clock we expect is 0.0015 off. */
        const val MOST = 0.0017
    }
}

/** A smooth curve through four samples; [t] runs from [b] to [c]. */
internal fun curve(a: Float, b: Float, c: Float, d: Float, t: Float): Float {
    val c1 = 0.5f * (c - a)
    val c2 = a - 2.5f * b + 2f * c - 0.5f * d
    val c3 = 0.5f * (d - a) + 1.5f * (b - c)
    return ((c3 * t + c2) * t + c1) * t + b
}
