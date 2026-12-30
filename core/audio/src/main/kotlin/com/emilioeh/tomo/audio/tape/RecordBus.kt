package com.emilioeh.tomo.audio.tape

/**
 * Lines up everything that can be recorded. Each source is a known number of frames behind the beat it belongs to,
 * so the quicker ones wait here for the slowest. What comes out is [delay] frames old, all of it alike.
 */
internal class RecordBus {
    private val left = FloatArray(SIZE)
    private val right = FloatArray(SIZE)
    private var now = 0
    var delay = 0
        private set

    /** Only while nothing is being recorded, because what waits here is lost. */
    fun setDelay(frames: Int) {
        if (frames == delay) return
        delay = frames.coerceIn(0, MOST_DELAY)
        left.fill(0f)
        right.fill(0f)
    }

    /** [behind] is how late this sound is against the beat. */
    fun add(fromLeft: FloatArray, fromRight: FloatArray, frames: Int, behind: Int) {
        val wait = (delay - behind).coerceIn(0, MOST_DELAY)
        for (i in 0 until frames) {
            val at = (now + wait + i) and MASK
            left[at] += fromLeft[i]
            right[at] += fromRight[i]
        }
    }

    /** Takes the next [frames] out into both, starting at [at]. */
    fun take(toLeft: FloatArray, toRight: FloatArray, at: Int, frames: Int) {
        for (i in 0 until frames) {
            val from = (now + i) and MASK
            toLeft[at + i] = left[from]
            toRight[at + i] = right[from]
            left[from] = 0f
            right[from] = 0f
        }
        now = (now + frames) and MASK
    }

    companion object {
        private const val SIZE = 1 shl 16
        private const val MASK = SIZE - 1
        const val MOST_DELAY = 48_000
    }
}
