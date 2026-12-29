package com.emilioeh.tomo.audio.check

import kotlin.math.max
import kotlin.math.min

data class GapResult(
    val gaps: Int,
    val lostMs: Double,
    /** How fast the sound's clock runs, with the gaps taken out. +1000 means 0.1% fast. */
    val ppm: Double,
    /** How far the sound's own times stray from a straight line once the gaps are out. Above 3, do not trust [gaps]. */
    val unsteadyMs: Double,
    /** The shortest and longest time between a sound and Tomo having it. */
    val waitLowMs: Double,
    val waitHighMs: Double,
    /** The shortest wait at the end minus the one at the start. Sound that is lost inside the phone can show up here. */
    val waitGrewMs: Double,
)

/**
 * Finds sound that went missing, from the moments Android says it was recorded.
 *
 * When sound arrives says little: Android passes it on in lumps, and lumps that do not fit Tomo's blocks make arrivals
 * swing by a whole lump every few seconds. When it was recorded does not swing. It only steps when something is lost.
 * Gaps under about 5 ms are not counted; many of them would make the clock look slower than it is.
 * [add] allocates nothing, so an audio thread may call it. [result] may be called from another thread.
 */
class GapMeter(private val sampleRate: Int, seconds: Int) {
    // One value for each second: how late the sound is against a perfect clock, and how long it waited.
    private val late = DoubleArray(seconds)
    private val waitLow = DoubleArray(seconds)
    private val waitHigh = DoubleArray(seconds)

    /** Written last, so whoever reads it first sees everything before it. */
    @Volatile
    private var full = 0

    private var started = false
    private var firstNanos = 0L
    private var frames = 0L
    private var second = 0L
    private var sum = 0.0
    private var count = 0
    private var low = Double.MAX_VALUE
    private var high = -Double.MAX_VALUE

    fun add(blockFrames: Int, soundedNanos: Long, arrivedNanos: Long) {
        if (!started) {
            started = true
            firstNanos = soundedNanos
        }
        if (frames >= (second + 1) * sampleRate) closeSecond()
        sum += (soundedNanos - firstNanos) / 1e6 - frames * 1e3 / sampleRate
        count++
        val wait = (arrivedNanos - soundedNanos) / 1e6 - blockFrames * 1e3 / sampleRate
        low = min(low, wait)
        high = max(high, wait)
        frames += blockFrames
    }

    private fun closeSecond() {
        val at = full
        if (at < late.size) {
            late[at] = sum / count
            waitLow[at] = low
            waitHigh[at] = high
            full = at + 1
        }
        second++
        sum = 0.0
        count = 0
        low = Double.MAX_VALUE
        high = -Double.MAX_VALUE
    }

    /** Null until there are 10 seconds to go on. The first two are left out, because Android's times settle then. */
    fun result(): GapResult? {
        val n = full - SETTLE
        if (n < SHORTEST) return null
        val late = late.copyOfRange(SETTLE, SETTLE + n)
        // A gap makes the seconds around it change more, so the clock alone shows in the calmer ones.
        val perSecond = DoubleArray(n - 1) { late[it + 1] - late[it] }.apply { sort() }.let { it[it.size / 3] }

        var gaps = 0
        var lost = 0.0
        val straight = late.copyOf()
        fun rise(i: Int) = late[i + 2] - late[i] - 2 * perSecond
        var i = 0
        while (i + 2 < n) {
            if (rise(i) <= SMALLEST_GAP_MS) {
                i++
                continue
            }
            var top = i
            while (top + 3 < n && top < i + 2 && rise(top + 1) > rise(top)) top++
            val from = max(0, top - 1)
            val to = min(n - 1, top + 3)
            val size = late[to] - late[from] - (to - from) * perSecond
            for (j in top + 1 until n) straight[j] -= size
            gaps++
            lost += size
            i = top + 3
        }

        val slope = slopeOf(straight)
        val middle = straight.average() - slope * (n - 1) / 2
        // The second of a gap is half before and half after it, so leave out the few that stray most.
        val strays = DoubleArray(n) { straight[it] - middle - slope * it }.apply { sort() }
        val edge = min(gaps * 2, n / 4)
        val end = SETTLE + n
        val each = min(10, n / 2)
        return GapResult(
            gaps = gaps,
            lostMs = lost,
            ppm = -slope * 1_000,
            unsteadyMs = strays[n - 1 - edge] - strays[edge],
            waitLowMs = lowest(waitLow, SETTLE, end),
            waitHighMs = (SETTLE until end).maxOf { waitHigh[it] },
            waitGrewMs = lowest(waitLow, end - each, end) - lowest(waitLow, SETTLE, SETTLE + each),
        )
    }

    private fun lowest(of: DoubleArray, from: Int, until: Int) = (from until until).minOf { of[it] }

    private fun slopeOf(values: DoubleArray): Double {
        val middle = (values.size - 1) / 2.0
        val mean = values.average()
        var together = 0.0
        var spread = 0.0
        for (i in values.indices) {
            together += (i - middle) * (values[i] - mean)
            spread += (i - middle) * (i - middle)
        }
        return together / spread
    }

    private companion object {
        const val SETTLE = 2
        const val SHORTEST = 10
        const val SMALLEST_GAP_MS = 4.0
    }
}
