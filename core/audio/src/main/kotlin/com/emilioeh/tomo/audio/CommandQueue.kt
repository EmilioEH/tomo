package com.emilioeh.tomo.audio

import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReferenceArray

/** From any thread to the audio thread, in order. Nobody waits for anybody, and taking out allocates nothing. */
internal class CommandQueue<T : Any>(private val capacity: Int) {
    private val slots = AtomicReferenceArray<T?>(capacity)

    // They count up for ever and wrap around together, so only their difference matters.
    private val taken = AtomicInteger()
    private val claimed = AtomicInteger()

    init {
        require(Integer.bitCount(capacity) == 1) { "a power of two, so that wrapping around works" }
    }

    /** Any thread. False when full. */
    fun offer(item: T): Boolean {
        while (true) {
            val place = claimed.get()
            if (place - taken.get() >= capacity) return false
            if (claimed.compareAndSet(place, place + 1)) {
                slots.set(place and (capacity - 1), item)
                return true
            }
        }
    }

    /** One thread only. Null when there is nothing, or when the next one is still being put in. */
    fun poll(): T? {
        val place = taken.get()
        val item = slots.get(place and (capacity - 1)) ?: return null
        slots.set(place and (capacity - 1), null)
        taken.set(place + 1)
        return item
    }
}
