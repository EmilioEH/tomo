package com.emilioeh.tomo

import kotlin.math.roundToInt

const val SLOWEST_BPM = 60
const val FASTEST_BPM = 200

/** Finds the tempo from taps. */
class TapTempo {
    private val taps = ArrayDeque<Long>()

    /** Beats a minute, or null while there is only one tap to go by. */
    fun tap(nanos: Long): Int? {
        if (taps.isNotEmpty() && nanos - taps.last() > START_OVER_NANOS) taps.clear()
        taps += nanos
        if (taps.size > KEEP) taps.removeFirst()
        if (taps.size < 2) return null
        val beat = (taps.last() - taps.first()).toDouble() / (taps.size - 1)
        return (60e9 / beat).coerceIn(SLOWEST_BPM.toDouble(), FASTEST_BPM.toDouble()).roundToInt()
    }

    private companion object {
        const val START_OVER_NANOS = 2_000_000_000L
        const val KEEP = 5
    }
}
