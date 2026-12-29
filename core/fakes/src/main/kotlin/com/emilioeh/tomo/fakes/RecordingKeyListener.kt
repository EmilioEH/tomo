package com.emilioeh.tomo.fakes

import com.emilioeh.tomo.contracts.Fm1KeyListener
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger

/** Keeps everything the link reported. */
class RecordingKeyListener : Fm1KeyListener {
    data class Note(val channel: Int, val note: Int, val velocity: Int, val nanos: Long)
    data class Key(val channel: Int, val note: Int)

    private val heard = CopyOnWriteArrayList<Note>()
    private val down = ConcurrentHashMap.newKeySet<Key>()
    private val releases = AtomicInteger()

    val notes: List<Note> get() = heard.toList()

    /** Keys that were pressed and not let go. */
    val held: Set<Key> get() = down.toSet()
    val releaseAllCount: Int get() = releases.get()

    override fun onNote(channel: Int, note: Int, velocity: Int, nanos: Long) {
        heard += Note(channel, note, velocity, nanos)
        if (velocity > 0) down += Key(channel, note) else down -= Key(channel, note)
    }

    override fun onReleaseAll() {
        releases.incrementAndGet()
        down.clear()
    }
}
