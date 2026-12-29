package com.emilioeh.tomo

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Turns Tomo's sound and its FM-1 link on when he opens Tomo, and off a minute after he left it. Folding looks like
 * leaving and coming back, so the wait is also what keeps folding silent. Main thread only.
 */
class Awake(
    private val scope: CoroutineScope,
    /** True while something is meant to go on without him looking, like a beat. */
    private val busy: () -> Boolean,
    private val turnOn: () -> Unit,
    private val turnOff: () -> Unit,
) {
    private var on = false
    private var leaving: Job? = null

    fun shown() {
        leaving?.cancel()
        leaving = null
        if (on) return
        on = true
        turnOn()
    }

    fun hidden() {
        leaving?.cancel()
        leaving = scope.launch {
            do delay(WAIT_MS) while (busy())
            end()
        }
    }

    fun end() {
        if (!on) return
        on = false
        turnOff()
    }

    private companion object {
        const val WAIT_MS = 60_000L
    }
}
