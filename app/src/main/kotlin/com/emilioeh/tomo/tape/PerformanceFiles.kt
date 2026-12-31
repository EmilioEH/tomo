package com.emilioeh.tomo.tape

import com.emilioeh.tomo.contracts.PcmSource
import com.emilioeh.tomo.contracts.RecordingDoc
import com.emilioeh.tomo.data.storage.RecordingDocs
import java.io.Closeable
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.ShortBuffer
import kotlin.math.abs

/** One that is kept. [id] says when it began, and [about] whose it is. */
data class Performance(val id: String, val beganAtEpochMs: Long, val seconds: Int, val bytes: Long, val about: RecordingDoc = RecordingDoc())

/**
 * Performances on the phone's own storage, each a plain 16-bit WAV. One that is still being written has another ending. Its header
 * is only right at the end, so when Tomo or the phone went away in between, [repair] puts it right from how long the file is.
 */
class PerformanceFiles(
    private val folder: File,
    /** Bytes that are free. */
    val space: () -> Long = { folder.apply { mkdirs() }.usableSpace },
    /** So that a test can let it fail. */
    private val beforeWrite: () -> Unit = {},
) {
    private val words = RecordingDocs(folder)

    fun all(): List<Performance> = folder.listFiles().orEmpty().mapNotNull(::read).sortedByDescending { it.beganAtEpochMs }

    private fun read(file: File): Performance? {
        val id = NAME.matchEntire(file.name)?.groupValues?.get(1) ?: return null
        return Performance(id, id.toLong(), (framesIn(file) / RATE).toInt(), file.length(), words.read(id) ?: RecordingDoc())
    }

    /** With [trims], the silence before the first sound and most of it after the last one is left out. */
    fun begin(beganAtEpochMs: Long, about: RecordingDoc = RecordingDoc(), trims: Boolean = true): Writing {
        if (!folder.isDirectory && !folder.mkdirs()) throw IOException("no folder")
        val id = generateSequence(beganAtEpochMs) { it + 1 }.first { !file("$it").exists() && !File(folder, "$it$HALF").exists() }.toString()
        return Writing(File(folder, id + if (trims) HALF else PART), file(id), id, about, trims)
    }

    /** Other words for one. Its sound stays as it is. */
    fun describe(id: String, about: RecordingDoc) = words.write(id, about)

    fun delete(id: String) {
        file(id).delete()
        words.delete(id)
    }
    fun open(id: String): Reading = Reading(file(id))
    private fun file(id: String) = File(folder, "$id.wav")

    /** Keeps what there is of those that were never finished. Shorter than a second is nothing, and a mix can be made again. */
    fun repair() {
        folder.listFiles().orEmpty().filter { it.name.endsWith(PART) }.forEach(File::delete)
        for (half in folder.listFiles().orEmpty().filter { it.name.endsWith(HALF) }) try {
            if (framesIn(half) < RATE) half.delete() else finish(half, File(folder, half.name.removeSuffix(HALF) + ".wav"), framesIn(half))
        } catch (_: IOException) {
            // It waits for the next start.
        }
    }

    /** Not on the main thread. */
    inner class Writing internal constructor(private val half: File, private val whole: File, private val id: String, private val about: RecordingDoc, private val trims: Boolean) : Closeable {
        private val out = RandomAccessFile(half, "rw").apply { setLength(0); write(ByteArray(HEADER)) }
        private val bytes = ByteBuffer.allocate(MOST * 4).order(ByteOrder.LITTLE_ENDIAN)
        var frames = 0L
            private set
        private var lastSound = 0L

        fun write(sound: ShortArray, count: Int) {
            var from = 0
            while (from < count) {
                val some = minOf(MOST, count - from)
                val loud = (from * 2 until (from + some) * 2).any { abs(sound[it].toInt()) > SILENCE }
                if (loud || frames > 0 || !trims) {
                    beforeWrite()
                    bytes.clear()
                    for (i in from * 2 until (from + some) * 2) bytes.putShort(sound[i])
                    out.write(bytes.array(), 0, some * 4)
                    frames += some
                    if (loud) lastSound = frames
                }
                from += some
            }
        }

        /** Null when there was nothing to hear. */
        fun finish(): Performance? {
            out.close()
            if (frames == 0L) {
                half.delete()
                return null
            }
            finish(half, whole, if (trims) minOf(frames, lastSound + RATE / 2) else frames)
            try { words.write(id, about) } catch (_: IOException) { } // the sound is what counts
            return read(whole)
        }

        /** Nothing of it stays. */
        fun drop() {
            out.close()
            half.delete()
        }

        /** What is written stays, for [repair]. */
        override fun close() = out.close()
    }

    private fun finish(half: File, whole: File, frames: Long) {
        RandomAccessFile(half, "rw").use {
            it.setLength(HEADER + frames * 4)
            it.seek(0)
            it.write(header(frames))
            it.fd.sync()
        }
        if (!half.renameTo(whole)) throw IOException("could not rename")
    }

    /** For sending and for hearing it. */
    class Reading internal constructor(file: File) : PcmSource, Closeable {
        private val from = RandomAccessFile(file, "r")
        private var bytes = ByteArray(0)
        override val channels = 2
        override val frames = framesIn(file).toInt()

        override fun read(startFrame: Int, dest: ShortBuffer, frameCount: Int): Int {
            val count = minOf(frameCount, frames - startFrame, dest.remaining() / 2).coerceAtLeast(0)
            if (count == 0) return 0
            if (bytes.size < count * 4) bytes = ByteArray(count * 4)
            from.seek(HEADER + startFrame * 4L)
            from.readFully(bytes, 0, count * 4)
            dest.put(ByteBuffer.wrap(bytes, 0, count * 4).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer())
            return count
        }

        override fun close() = from.close()
    }

    private companion object {
        const val RATE = 48_000
        const val HEADER = 44
        const val HALF = ".half"
        const val PART = ".part"

        /** Frames at a time. */
        const val MOST = 512
        const val SILENCE = 8
        val NAME = Regex("(\\d{1,18})\\.wav")

        fun framesIn(file: File) = ((file.length() - HEADER) / 4).coerceAtLeast(0)

        fun header(frames: Long): ByteArray = ByteBuffer.allocate(HEADER).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray()); putInt((36 + frames * 4).toInt()); put("WAVE".toByteArray())
            put("fmt ".toByteArray()); putInt(16); putShort(1); putShort(2); putInt(RATE); putInt(RATE * 4); putShort(4); putShort(16)
            put("data".toByteArray()); putInt((frames * 4).toInt())
        }.array()
    }
}
