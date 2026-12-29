package com.emilioeh.tomo.kidlock

/**
 * The way out of Kid Lock: one finger, and only one on the whole screen, stays on the lock for 2 seconds.
 * Anything else ends the try, and it takes a new touch to start again.
 */
class HoldToLeave {
    private var finger: Long? = null
    private var since: Long? = null
    private var spoiled = false

    val holding: Boolean get() = finger != null

    /** How much of the 2 seconds is done, 0 to 1. */
    var progress = 0f
        private set

    /** Tell it every finger on the screen, and whether that finger is on the lock, each time something changes. */
    fun fingers(onLock: Map<Long, Boolean>) {
        val only = onLock.entries.singleOrNull()
        when {
            onLock.isEmpty() -> {
                end()
                spoiled = false
            }
            only == null || !only.value || (finger != null && finger != only.key) -> {
                end()
                spoiled = true
            }
            !spoiled && finger == null -> finger = only.key
        }
    }

    /** Call for every frame while [holding]. The time starts at the first one. True when he may leave. */
    fun frame(nanos: Long): Boolean {
        if (!holding) return false
        val held = nanos - (since ?: nanos.also { since = it })
        progress = (held.toFloat() / HOLD_NANOS).coerceIn(0f, 1f)
        return held >= HOLD_NANOS
    }

    private fun end() {
        finger = null
        since = null
        progress = 0f
    }

    private companion object {
        const val HOLD_NANOS = 2_000_000_000L
    }
}
