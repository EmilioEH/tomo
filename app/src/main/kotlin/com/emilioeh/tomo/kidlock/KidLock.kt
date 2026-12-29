package com.emilioeh.tomo.kidlock

/**
 * The way out of Kid Lock: one finger, and only one on the whole screen, stays on the lock for 2 seconds.
 * Anything else ends the try, and it takes a new touch to start again.
 */
class HoldToLeave {
    private var finger: Long? = null
    private var since = 0L
    private var spoiled = false

    /** How much of the 2 seconds is done, 0 to 1. */
    var progress = 0f
        private set

    /** Tell it every finger on the screen, and whether that finger is on the lock. True when he may leave. */
    fun fingers(nanos: Long, onLock: Map<Long, Boolean>): Boolean {
        if (onLock.isEmpty()) {
            finger = null
            spoiled = false
        }
        val only = onLock.entries.singleOrNull()
        when {
            only == null || !only.value || (finger != null && finger != only.key) -> {
                if (onLock.isNotEmpty()) spoiled = true
                finger = null
            }
            !spoiled && finger == null -> {
                finger = only.key
                since = nanos
            }
        }
        progress = if (finger == null) 0f else ((nanos - since).toFloat() / HOLD_NANOS).coerceIn(0f, 1f)
        return finger != null && nanos - since >= HOLD_NANOS
    }

    private companion object {
        const val HOLD_NANOS = 2_000_000_000L
    }
}
