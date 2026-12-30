package com.emilioeh.tomo.midi

import com.emilioeh.tomo.contracts.Fm1KeyListener

/**
 * Multi-channel companion to [KeyEvents]: forwards incoming notes from any channel in [channels]
 * (for example Melodee's CH1-4 Groove tracks) to [listener], guaranteeing every pressed note
 * receives a release on unplug, lost messages, channel-set changes, or listener swaps.
 */
class PartKeyEvents {
    private val lock = Any()
    private val down = Array(CHANNELS) { BooleanArray(NOTES) }
    private var downCount = 0

    private var allowedChannels: Set<Int> = emptySet()

    var channels: Set<Int>
        get() = synchronized(lock) { allowedChannels }
        set(value) {
            synchronized(lock) {
                val filtered = value.filter { it in 1..CHANNELS }.toSet()
                if (filtered == allowedChannels) return
                allowedChannels = filtered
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
            if (fromChannel !in allowedChannels || note !in 0 until NOTES) return
            val channelDown = down[fromChannel - 1]
            if (velocity > 0) {
                if (!channelDown[note]) downCount++
                channelDown[note] = true
            } else {
                if (!channelDown[note]) return
                downCount--
                channelDown[note] = false
            }
            listener?.onNote(fromChannel, note, velocity, nanos)
        }
    }

    /** Clears configured channels and held state without invoking [listener]; callers notify [releaseAll] once outside locks. */
    fun clearChannelsSilently() {
        synchronized(lock) {
            allowedChannels = emptySet()
            forget()
        }
    }

    /** Unplug or lost messages: clears all tracked notes and notifies [listener]. */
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
        for (channelDown in down) channelDown.fill(false)
        downCount = 0
    }

    private companion object {
        const val CHANNELS = 16
        const val NOTES = 128
    }
}
