package com.emilioeh.tomo

/** [gaps] are in what comes out of Tomo, [fm1Gaps] in what comes in from the FM-1. */
data class PlayedSoFar(val seconds: Int, val gaps: Int, val fm1Gaps: Int = 0)

/** Counts how long Tomo's sound ran and how many gaps it had, so nobody has to run a test for it. */
class PlayMeter(private val now: () -> Long = System::nanoTime) {
    private var runningSince: Long? = null
    private var nanosBefore = 0L
    private var gapsBefore = 0
    private var gapsNow = 0

    /** [gaps] counts from the last time the sound was started. */
    fun sound(running: Boolean, gaps: Int) {
        if (gaps < gapsNow) gapsBefore += gapsNow
        gapsNow = gaps
        val since = runningSince
        if (running && since == null) runningSince = now()
        if (!running && since != null) {
            nanosBefore += now() - since
            runningSince = null
        }
    }

    /** Something else than playing uses the sound now. */
    fun pause() = sound(running = false, gaps = gapsNow)

    fun soFar(): PlayedSoFar {
        val nanos = nanosBefore + (runningSince?.let { now() - it } ?: 0)
        return PlayedSoFar((nanos / 1_000_000_000).toInt(), gapsBefore + gapsNow)
    }
}
