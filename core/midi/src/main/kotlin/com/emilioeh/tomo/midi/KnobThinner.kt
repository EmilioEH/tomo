package com.emilioeh.tomo.midi

/**
 * A finger on a knob makes far more moves than the FM-1 needs. This sends the first one at once, then at
 * most one per [gapNanos] and controller, and always the last one. A value the FM-1 already has is left out.
 *
 * Callers must serialize access (for example under `Fm1LinkCore`'s state lock).
 */
class KnobThinner(
    private val send: (bytes: ByteArray) -> Unit,
    private val callMeIn: (delayMs: Long, action: () -> Unit) -> Unit,
    private val gapNanos: Long = DEFAULT_GAP_NANOS,
    private val forgetNanos: Long = DEFAULT_FORGET_NANOS,
) {
    private class Controller(var sentValue: Int, var sentAt: Long) {
        var waiting: ByteArray? = null
    }

    private val controllers = HashMap<Int, Controller>()

    /** [message] is one control change: status, number, value. */
    fun move(message: ByteArray, nanos: Long) {
        require(message.size == 3 && (message[0].toInt() and 0xF0) == 0xB0) { "Not one control change" }
        val key = ((message[0].toInt() and 0x0F) shl 7) or message[1].toInt()
        val value = message[2].toInt()
        val known = controllers[key]
        if (known == null) {
            controllers[key] = Controller(value, nanos)
            send(message)
            return
        }
        val sinceSent = nanos - known.sentAt
        if (known.waiting != null) {
            // Its turn is booked already: only the newest value matters by then.
            known.waiting = message
        } else if (value == known.sentValue && sinceSent < forgetNanos) {
            return
        } else if (sinceSent >= gapNanos) {
            known.sentValue = value
            known.sentAt = nanos
            send(message)
        } else {
            known.waiting = message
            callMeIn((gapNanos - sinceSent + 999_999L) / 1_000_000L) { flush(known) }
        }
    }

    private fun flush(controller: Controller) {
        val message = controller.waiting ?: return
        controller.waiting = null
        val value = message[2].toInt()
        if (value == controller.sentValue) return
        controller.sentValue = value
        controller.sentAt += gapNanos
        send(message)
    }

    companion object {
        /** 100 a second for each knob: smooth to the ear, and easy for a small synth. */
        const val DEFAULT_GAP_NANOS: Long = 10_000_000L

        /** He may have turned the real knob since, so an old value is sent again after this. */
        const val DEFAULT_FORGET_NANOS: Long = 1_000_000_000L
    }
}
