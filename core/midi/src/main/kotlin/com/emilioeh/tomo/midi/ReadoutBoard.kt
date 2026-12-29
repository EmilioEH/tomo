package com.emilioeh.tomo.midi

import com.emilioeh.tomo.contracts.Fm1Readout

/**
 * Collects what the FM-1 is doing into one [Fm1Readout], and passes it on at most 30 times a second,
 * the newest always last. Callers must serialize access.
 */
class ReadoutBoard(
    private val publish: (Fm1Readout) -> Unit,
    private val callMeIn: (delayMs: Long, action: () -> Unit) -> Unit,
) {
    private var newest = Fm1Readout()
    private var shown = Fm1Readout()
    private var shownAt: Long? = null
    private var booked = false

    fun change(nanos: Long, edit: (Fm1Readout) -> Fm1Readout) {
        newest = edit(newest)
        if (booked || newest == shown) return
        val wait = shownAt?.let { it + GAP_NANOS - nanos } ?: 0L
        if (wait <= 0L) {
            show(nanos)
        } else {
            booked = true
            callMeIn((wait + 999_999L) / 1_000_000L) {
                booked = false
                if (newest != shown) show(maxOf(nanos + wait, nanos))
            }
        }
    }

    private fun show(nanos: Long) {
        shown = newest
        shownAt = nanos
        publish(newest)
    }

    companion object {
        const val GAP_NANOS: Long = 34_000_000L
    }
}
