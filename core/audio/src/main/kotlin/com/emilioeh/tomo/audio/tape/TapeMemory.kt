package com.emilioeh.tomo.audio.tape

import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.ShortBuffer
import java.util.concurrent.atomic.AtomicInteger

/** A stretch of blank or recorded tape, off the Java heap. Left and right take turns. */
internal class Reel(val pcm: ShortBuffer, val frames: Int) {
    /** Who still needs it: the track it belongs to, and everyone who is saving it. Zero means it can be used again. */
    val users = AtomicInteger(1)
}

/** Hands out reels and takes them back. Never called from the audio thread, except for giving back by [Reel.users]. */
internal class TapeMemory(private val mostBytes: Long = MOST_BYTES, private val allocate: (Int) -> ByteBuffer = ByteBuffer::allocateDirect) {
    private val reels = ArrayList<Reel>()

    val usedBytes: Long get() = synchronized(this) { reels.sumOf { it.bytes } }

    /** Blank tape for at least [frames], or null when there is no room. */
    fun take(frames: Int): Reel? = synchronized(this) {
        // Used tape that fits well comes first.
        reels.filter { it.frames >= frames && it.frames <= frames * 3L / 2 }.sortedBy { it.frames }
            .firstOrNull { it.users.compareAndSet(0, 1) }
            ?.let { reel ->
                for (i in 0 until reel.frames * 2) reel.pcm.put(i, 0)
                return reel
            }
        val room = (frames + 4_095) / 4_096 * 4_096
        val bytes = room * 4L
        if (reels.sumOf { it.bytes } + bytes > mostBytes) reels.removeAll { it.users.compareAndSet(0, GONE) }
        if (reels.sumOf { it.bytes } + bytes > mostBytes) return null
        val memory = try {
            allocate(bytes.toInt())
        } catch (_: OutOfMemoryError) {
            return null
        }
        return Reel(memory.order(ByteOrder.nativeOrder()).asShortBuffer(), room).also { reels += it }
    }

    private val Reel.bytes get() = frames * 4L

    companion object {
        /** Four loops of 64 seconds, each with one to go back to, are 98.3 MB. */
        const val MOST_BYTES = 100_000_000L
        private const val GONE = -1_000_000
    }
}
