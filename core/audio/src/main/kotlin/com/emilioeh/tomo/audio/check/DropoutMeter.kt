package com.emilioeh.tomo.audio.check

/**
 * Counts gaps in recorded sound from when its blocks arrive. Android's lumps can fool it, so [GapMeter] decides;
 * this one is kept to compare with the first runs on a real phone.
 *
 * A late block catches up; a lost one never does, so from then on everything arrives later. The meter compares the
 * most punctual block of each second with the second before. Gaps within the same second count as one.
 * It allocates nothing, so an audio thread may call it. One thread at a time.
 */
class DropoutMeter(private val sampleRate: Int, private val smallestGapMs: Double = 4.0) {
    var dropouts = 0
        private set
    var lostMs = 0.0
        private set

    private var firstNanos = 0L
    private var started = false
    private var frames = 0L
    private var windowEnd = 0L
    private var earliest = Double.MAX_VALUE
    private var previousEarliest = Double.NaN

    fun onBlock(blockFrames: Int, arrivedNanos: Long) {
        if (!started) {
            started = true
            firstNanos = arrivedNanos
            windowEnd = arrivedNanos + WINDOW_NANOS
        }
        if (arrivedNanos >= windowEnd) {
            closeWindow()
            windowEnd = arrivedNanos + WINDOW_NANOS
        }
        frames += blockFrames
        earliest = minOf(earliest, (arrivedNanos - firstNanos) / 1e6 - frames * 1e3 / sampleRate)
    }

    /** Call once when recording ends, so the last second counts too. */
    fun finish() = closeWindow()

    private fun closeWindow() {
        if (earliest == Double.MAX_VALUE) return
        val step = earliest - previousEarliest // NaN the first time, which is never above anything
        if (step > smallestGapMs) {
            dropouts++
            lostMs += step
        }
        previousEarliest = earliest
        earliest = Double.MAX_VALUE
    }

    private companion object {
        const val WINDOW_NANOS = 1_000_000_000L
    }
}
