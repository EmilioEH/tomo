package com.emilioeh.tomo.midi

import java.util.concurrent.atomic.AtomicLong

/**
 * Remembers when the last message is due to reach the FM-1. Android throws away what is still queued when a port
 * closes, also messages planned for a little later, and a lost note-off is a note that never ends. So wait here first.
 */
class SendTail(
    private val clock: () -> Long = System::nanoTime,
    private val sleep: (ms: Long) -> Unit = Thread::sleep,
) {
    private val lastDue = AtomicLong(NEVER)

    /** Call for every message. [atNanos] is 0 for now, as in [MidiTransport.send]. */
    fun sent(atNanos: Long) {
        val due = maxOf(atNanos, clock())
        lastDue.accumulateAndGet(due) { a, b -> if (a == NEVER) b else maxOf(a, b) }
    }

    fun forget() = lastDue.set(NEVER)

    /** Blocks until everything had time to leave, and never longer than [LONGEST_WAIT_MS]. */
    fun waitUntilOut() {
        val due = lastDue.get()
        if (due == NEVER) return
        val wait = (due - clock()) / 1_000_000 + TIME_TO_LEAVE_MS
        if (wait > 0) sleep(minOf(wait, LONGEST_WAIT_MS))
    }

    companion object {
        /** From Android taking a message to the USB cable carrying it, with plenty of room. */
        const val TIME_TO_LEAVE_MS = 80L
        const val LONGEST_WAIT_MS = 500L
        private const val NEVER = Long.MIN_VALUE
    }
}
