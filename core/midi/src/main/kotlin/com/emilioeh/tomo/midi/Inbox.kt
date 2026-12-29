package com.emilioeh.tomo.midi

import java.util.concurrent.TimeUnit
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock

/**
 * Bounded single-producer/single-consumer inbox for incoming MIDI chunks.
 * On overflow, exactly one [Entry.Lost] discontinuity sentinel is inserted in a reserved slot
 * so downstream parsing calls [MidiParser.reset] and never splices a cut SysEx frame.
 */
class Inbox(private val capacityMessages: Int = 1024) {
    sealed interface Entry {
        class Data(val bytes: ByteArray, val nanos: Long) : Entry
        data class Lost(val nanos: Long) : Entry
    }

    init {
        require(capacityMessages >= 1) { "capacityMessages must be at least 1" }
    }

    private val ringCapacity = capacityMessages + 1
    private val buffer = arrayOfNulls<Entry>(ringCapacity)
    private val lock = ReentrantLock()
    private val notEmpty = lock.newCondition()

    private var head = 0
    private var tail = 0
    private var size = 0
    private var lastWasLost = false

    fun offer(bytes: ByteArray, offset: Int = 0, count: Int = bytes.size, nanos: Long): Boolean {
        require(offset >= 0 && count >= 0 && offset <= bytes.size - count) {
            "Invalid slice: size=${bytes.size}, offset=$offset, count=$count"
        }
        val copy = bytes.copyOfRange(offset, offset + count)
        lock.withLock {
            if (size < capacityMessages) {
                enqueueLocked(Entry.Data(copy, nanos))
                lastWasLost = false
                notEmpty.signal()
                return true
            }
            if (!lastWasLost && size < ringCapacity) {
                enqueueLocked(Entry.Lost(nanos))
                lastWasLost = true
                notEmpty.signal()
            }
            return false
        }
    }

    fun poll(): Entry? = lock.withLock { dequeueLocked() }

    fun pollWait(timeoutMs: Long): Entry? {
        require(timeoutMs >= 0) { "timeoutMs must be non-negative" }
        var remainingNanos = TimeUnit.MILLISECONDS.toNanos(timeoutMs)
        lock.withLock {
            while (size == 0) {
                if (remainingNanos <= 0L) return null
                remainingNanos = notEmpty.awaitNanos(remainingNanos)
            }
            return dequeueLocked()
        }
    }

    fun wakeUp() {
        lock.withLock { notEmpty.signalAll() }
    }

    fun clear() {
        lock.withLock {
            buffer.fill(null)
            head = 0
            tail = 0
            size = 0
            lastWasLost = false
        }
    }

    /** Drains all currently queued entries into [parser], resetting on [Entry.Lost] before notifying [sink]. */
    fun drainTo(parser: MidiParser, sink: MidiSink): Int {
        var count = 0
        while (true) {
            val entry = poll() ?: return count
            count++
            when (entry) {
                is Entry.Data -> parser.feed(entry.bytes, 0, entry.bytes.size, entry.nanos)
                is Entry.Lost -> {
                    parser.reset()
                    sink.onLost(entry.nanos)
                }
            }
        }
    }

    private fun enqueueLocked(entry: Entry) {
        buffer[tail] = entry
        tail = (tail + 1) % ringCapacity
        size++
    }

    private fun dequeueLocked(): Entry? {
        if (size == 0) return null
        val entry = buffer[head]
        buffer[head] = null
        head = (head + 1) % ringCapacity
        size--
        return entry
    }
}
