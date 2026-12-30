package com.emilioeh.tomo.data.audio

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import com.emilioeh.tomo.audio.recorded.Pack
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.ShortBuffer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/** Gets an instrument's recordings into memory. */
fun interface Instruments {
    /** False when that did not work. Then the sound's spare goes on playing. */
    suspend fun fetch(pack: Pack): Boolean
}

/** The recordings that come with the app: an index and one or more OGG files for each instrument, in assets/instruments. */
class InstrumentShelf(private val context: Context) : Instruments {
    override suspend fun fetch(pack: Pack): Boolean = withContext(Dispatchers.IO) {
        if (pack.ready) return@withContext true
        if (pack.made) return@withContext withContext(Dispatchers.Default) {
            pack.make { pieces -> coroutineScope { pieces.map { async { ensureActive(); it() } }.awaitAll() } }
        }
        try {
            val index = context.assets.open("instruments/${pack.file}.txt").use { it.readBytes().decodeToString() }
            val pcm = decode(pack.file, index)
            pcm != null && pack.fill(index, pcm)
        } catch (_: java.io.IOException) {
            false
        } catch (_: IllegalStateException) { // MediaCodec's own errors too
            false
        } catch (_: IllegalArgumentException) {
            false
        } catch (_: OutOfMemoryError) {
            false
        }
    }

    /** All files of the instrument at the same time, each into its own stretch of one piece of memory. */
    private suspend fun decode(file: String, index: String): ShortBuffer? = coroutineScope {
        val (channels, frames) = Pack.shape(index) ?: return@coroutineScope null
        val pcm = ByteBuffer.allocateDirect((frames + SPARE) * channels * 2).order(ByteOrder.nativeOrder()).asShortBuffer()
        val starts = Pack.parts(index)
        val whole = starts.mapIndexed { i, from ->
            val end = starts.getOrNull(i + 1)
            val room = (pcm.duplicate().position(from * channels).limit((end ?: (frames + SPARE)) * channels) as ShortBuffer).slice()
            async { decode(if (i == 0) file else "$file-${i + 1}", channels, room) { ensureActive() } && room.position() >= ((end ?: frames) - from - SPARE) * channels }
        }.awaitAll().all { it }
        // Cut short, it would play silence where notes should be.
        pcm.takeIf { whole }
    }

    private fun decode(file: String, channels: Int, pcm: ShortBuffer, stillWanted: () -> Unit): Boolean {
        val extractor = MediaExtractor()
        try {
            context.assets.openFd("instruments/$file.ogg").use { extractor.setDataSource(it.fileDescriptor, it.startOffset, it.length) }
            if (extractor.trackCount == 0) return false
            val format = extractor.getTrackFormat(0)
            if (format.getInteger(MediaFormat.KEY_CHANNEL_COUNT) != channels) return false
            extractor.selectTrack(0)
            val codec = MediaCodec.createDecoderByType(format.getString(MediaFormat.KEY_MIME) ?: return false)
            try {
                codec.configure(format, null, null, 0)
                codec.start()
                val info = MediaCodec.BufferInfo()
                var allIn = false
                var idle = 0
                var float = false
                while (true) {
                    stillWanted()
                    while (!allIn) {
                        val slot = codec.dequeueInputBuffer(0)
                        if (slot < 0) break
                        val size = extractor.readSampleData(codec.getInputBuffer(slot)!!, 0)
                        allIn = size < 0
                        codec.queueInputBuffer(slot, 0, maxOf(0, size), maxOf(0, extractor.sampleTime), if (allIn) MediaCodec.BUFFER_FLAG_END_OF_STREAM else 0)
                        extractor.advance()
                    }
                    val slot = codec.dequeueOutputBuffer(info, WAIT_US)
                    if (slot == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) float = isFloat(codec.outputFormat)
                    if (slot < 0) {
                        check(++idle < 500) { "the decoder gives nothing" }
                        continue
                    }
                    idle = 0
                    val samples = samplesOf(codec.getOutputBuffer(slot)!!, info, float)
                    codec.releaseOutputBuffer(slot, false)
                    pcm.put(samples, 0, minOf(samples.size, pcm.remaining()))
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) break
                }
            } finally {
                codec.release()
            }
        } finally {
            extractor.release()
        }
        return true
    }

    private companion object {
        const val WAIT_US = 5_000L

        /** Decoders may add a little at the start or leave some out. */
        const val SPARE = 2_400
    }
}
