package com.emilioeh.tomo.midi

import com.emilioeh.tomo.contracts.Fm1KeyListener

/**
 * Passes the FM-1's own keys on to whoever plays samples with them, from one MIDI channel only:
 * chords, bass and drums from other channels never get through.
 *
 * A key that went down always comes up again: on release, unplug, a new channel, or when the listener changes.
 * The listener is called on the thread that brings the news and must not block or call back into the link.
 */
class KeyEvents {
    private val lock = Any()
    private val down = BooleanArray(128)
    private var downCount = 0

    var channel: Int = 1
        set(value) {
            synchronized(lock) {
                if (value == field) return
                field = value
                releaseIfHeld()
            }
        }

    var listener: Fm1KeyListener? = null
        set(value) {
            synchronized(lock) {
                if (value === field) return
                releaseIfHeld()
                field = value
            }
        }

    /** [velocity] 0 lets go. */
    fun onNote(fromChannel: Int, note: Int, velocity: Int, nanos: Long) {
        synchronized(lock) {
            if (fromChannel != channel || note !in 0..127) return
            if (velocity > 0) {
                if (!down[note]) downCount++
                down[note] = true
            } else {
                if (!down[note]) return
                downCount--
                down[note] = false
            }
            listener?.onNote(fromChannel, note, velocity, nanos)
        }
    }

    /** The cable came out, or messages were lost: tells the listener whether or not a key is down. */
    fun releaseAll() {
        synchronized(lock) {
            forget()
            listener?.onReleaseAll()
        }
    }

    private fun releaseIfHeld() {
        if (downCount == 0) return
        forget()
        listener?.onReleaseAll()
    }

    private fun forget() {
        down.fill(false)
        downCount = 0
    }
}
