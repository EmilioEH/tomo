package com.emilioeh.tomo.data.audio

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import com.emilioeh.tomo.audio.sampler.LONGEST_SOUND_SECONDS
import com.emilioeh.tomo.audio.sampler.Sound
import com.emilioeh.tomo.audio.sampler.SoundRecorder
import java.io.IOException
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

sealed interface FileDecodeResult {
    data class Ready(val sound: Sound, val truncatedFromSeconds: Float?) : FileDecodeResult
    data class Failed(val plainReason: String) : FileDecodeResult
    data object Cancelled : FileDecodeResult
}

internal fun interface MediaAudioDecoder {
    /**
     * Streams decoded 16-bit interleaved PCM blocks into [onPcm].
     * [onPcm] returns `false` once the recorder has reached its 30-second cap.
     * Return `true` if decoding succeeded (even when stopped early by the cap).
     */
    fun decode(uri: Uri, onPcm: (samples: ShortArray, frames: Int, channels: Int, sampleRate: Int) -> Boolean): Boolean
}

/**
 * Decodes WAV, MP3, M4A, OGG, and other Android-supported files into 48 kHz [Sound] (C16).
 *
 * Uses a pure-Kotlin 16-bit PCM WAV reader first so WAV works identically on devices and tests,
 * and falls back to Android's `MediaExtractor` + `MediaCodec` for compressed formats.
 */
class FileSampleDecoder internal constructor(
    private val openStream: (Uri) -> InputStream?,
    private val fallbackDecoder: MediaAudioDecoder,
) {
    constructor(context: Context) : this(
        openStream = { uri -> context.applicationContext.contentResolver.openInputStream(uri) },
        fallbackDecoder = AndroidMediaCodecDecoder(context.applicationContext),
    )

    fun decode(uri: Uri?): FileDecodeResult {
        if (uri == null) return FileDecodeResult.Cancelled

        var recorder: SoundRecorder? = null
        var totalSeconds = 0.0
        var sawMoreAfterFull = false

        val consume: (ShortArray, Int, Int, Int) -> Boolean = { samples, frames, channels, sampleRate ->
            if (frames > 0 && sampleRate > 0 && channels > 0) {
                val targetChannels = if (channels <= 1) 1 else 2
                val rec = recorder ?: SoundRecorder(channels = targetChannels).also { recorder = it }
                totalSeconds += frames.toDouble() / sampleRate.toDouble()
                val roomLeft = rec.write(samples, frames, channels, sampleRate)
                if (!roomLeft) {
                    sawMoreAfterFull = true
                    false
                } else {
                    true
                }
            } else {
                true
            }
        }

        val ok = try {
            val wavHandled = tryDecodeWav(uri, consume) { extra ->
                sawMoreAfterFull = true
                totalSeconds += extra
            }
            if (wavHandled) true else fallbackDecoder.decode(uri, consume)
        } catch (_: Exception) {
            return FileDecodeResult.Failed("Could not read that audio file.")
        }

        if (!ok) {
            return FileDecodeResult.Failed("Could not read that audio file.")
        }
        val sound = recorder?.finish()
            ?: return FileDecodeResult.Failed("Could not read that audio file.")
        if (sound.frames == 0) {
            return FileDecodeResult.Failed("Could not read that audio file.")
        }
        if (sound.peak < SILENT_PEAK) {
            return FileDecodeResult.Failed("That file sounds completely silent.")
        }
        val truncatedFrom = if (sawMoreAfterFull && totalSeconds > LONGEST_SOUND_SECONDS + 0.01) {
            totalSeconds.toFloat()
        } else {
            null
        }
        return FileDecodeResult.Ready(sound, truncatedFromSeconds = truncatedFrom)
    }

    private fun tryDecodeWav(
        uri: Uri,
        onPcm: (ShortArray, Int, Int, Int) -> Boolean,
        onTruncated: (Double) -> Unit,
    ): Boolean {
        val stream = openStream(uri) ?: return false
        return stream.use { input ->
            val header = ByteArray(12)
            if (!readExact(input, header, 12)) return@use false
            if (!asciiEquals(header, 0, "RIFF") || !asciiEquals(header, 8, "WAVE")) return@use false

            var channels = 0
            var sampleRate = 0
            var bitsPerSample = 0
            var audioFormat = 0
            var foundFmt = false

            val chunkHdr = ByteArray(8)
            while (readExact(input, chunkHdr, 8)) {
                val hdrBuf = ByteBuffer.wrap(chunkHdr).order(ByteOrder.LITTLE_ENDIAN)
                val size = hdrBuf.getInt(4).toLong() and 0xFFFF_FFFFL
                when {
                    asciiEquals(chunkHdr, 0, "fmt ") -> {
                        if (size < 16L) return@use false
                        val fmt = ByteArray(16)
                        if (!readExact(input, fmt, 16)) return@use false
                        val fb = ByteBuffer.wrap(fmt).order(ByteOrder.LITTLE_ENDIAN)
                        audioFormat = fb.getShort(0).toInt() and 0xFFFF
                        channels = fb.getShort(2).toInt() and 0xFFFF
                        sampleRate = fb.getInt(4)
                        bitsPerSample = fb.getShort(14).toInt() and 0xFFFF
                        if (size > 16L) skipBytes(input, size - 16L)
                        if ((size and 1L) != 0L) skipBytes(input, 1L)
                        foundFmt = true
                    }

                    asciiEquals(chunkHdr, 0, "data") -> {
                        if (!foundFmt || audioFormat != 1 || bitsPerSample != 16 || channels !in 1..2 || sampleRate <= 0) {
                            return@use false
                        }
                        val bytesPerFrame = channels * 2
                        var remaining = size
                        val raw = ByteArray(CHUNK_FRAMES * bytesPerFrame)
                        val shorts = ShortArray(CHUNK_FRAMES * channels)
                        var hitCap = false
                        while (remaining >= bytesPerFrame) {
                            val toRead = minOf(raw.size.toLong(), remaining).toInt()
                            val aligned = (toRead / bytesPerFrame) * bytesPerFrame
                            val got = input.read(raw, 0, aligned)
                            if (got <= 0) break
                            val usable = (got / bytesPerFrame) * bytesPerFrame
                            if (usable == 0) break
                            val frames = usable / bytesPerFrame
                            ByteBuffer.wrap(raw, 0, usable).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(shorts, 0, frames * channels)
                            remaining -= usable
                            if (!onPcm(shorts, frames, channels, sampleRate)) {
                                hitCap = true
                                break
                            }
                        }
                        if (hitCap && remaining >= bytesPerFrame) {
                            val extraSeconds = (remaining / bytesPerFrame).toDouble() / sampleRate.toDouble()
                            onTruncated(extraSeconds)
                        }
                        return@use true
                    }

                    else -> {
                        skipBytes(input, size + (size and 1L))
                    }
                }
            }
            false
        }
    }

    private fun readExact(input: InputStream, dest: ByteArray, length: Int): Boolean {
        var offset = 0
        while (offset < length) {
            val got = input.read(dest, offset, length - offset)
            if (got <= 0) return false
            offset += got
        }
        return true
    }

    private fun skipBytes(input: InputStream, count: Long) {
        var left = count
        while (left > 0L) {
            val skipped = input.skip(left)
            if (skipped > 0L) {
                left -= skipped
            } else {
                if (input.read() < 0) return
                left--
            }
        }
    }

    private fun asciiEquals(bytes: ByteArray, offset: Int, text: String): Boolean {
        for (i in text.indices) {
            if (bytes[offset + i] != text[i].code.toByte()) return false
        }
        return true
    }

    private companion object {
        const val CHUNK_FRAMES = 2048
        const val SILENT_PEAK = 0.0005f
    }
}

private class AndroidMediaCodecDecoder(private val context: Context) : MediaAudioDecoder {
    override fun decode(
        uri: Uri,
        onPcm: (samples: ShortArray, frames: Int, channels: Int, sampleRate: Int) -> Boolean,
    ): Boolean {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        return try {
            val afd = context.contentResolver.openAssetFileDescriptor(uri, "r") ?: return false
            afd.use { descriptor ->
                extractor.setDataSource(descriptor.fileDescriptor, descriptor.startOffset, descriptor.length)
            }
            val trackIndex = (0 until extractor.trackCount).firstOrNull { idx ->
                extractor.getTrackFormat(idx).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
            } ?: return false
            extractor.selectTrack(trackIndex)
            val format = extractor.getTrackFormat(trackIndex)
            val mime = format.getString(MediaFormat.KEY_MIME) ?: return false
            var channels = if (format.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) format.getInteger(MediaFormat.KEY_CHANNEL_COUNT) else 1
            var sampleRate = if (format.containsKey(MediaFormat.KEY_SAMPLE_RATE)) format.getInteger(MediaFormat.KEY_SAMPLE_RATE) else 48_000

            codec = MediaCodec.createDecoderByType(mime)
            codec.configure(format, null, null, 0)
            codec.start()

            val info = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false
            var scratch = ShortArray(4096)
            var keepGoing = true

            while (!outputDone && keepGoing) {
                if (!inputDone) {
                    val inIndex = codec.dequeueInputBuffer(TIMEOUT_US)
                    if (inIndex >= 0) {
                        val inBuf = codec.getInputBuffer(inIndex) ?: continue
                        val sampleSize = extractor.readSampleData(inBuf, 0)
                        if (sampleSize < 0) {
                            codec.queueInputBuffer(inIndex, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            codec.queueInputBuffer(inIndex, 0, sampleSize, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }
                val outIndex = codec.dequeueOutputBuffer(info, TIMEOUT_US)
                when {
                    outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val outFmt = codec.outputFormat
                        if (outFmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                            channels = outFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                        }
                        if (outFmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                            sampleRate = outFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                        }
                    }
                    outIndex >= 0 -> {
                        val outBuf = codec.getOutputBuffer(outIndex)
                        if (outBuf != null && info.size > 0 && channels > 0) {
                            outBuf.position(info.offset)
                            outBuf.limit(info.offset + info.size)
                            val shortBuf = outBuf.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                            val totalShorts = shortBuf.remaining()
                            if (scratch.size < totalShorts) scratch = ShortArray(totalShorts)
                            shortBuf.get(scratch, 0, totalShorts)
                            val frames = totalShorts / channels
                            if (frames > 0) {
                                keepGoing = onPcm(scratch, frames, channels, sampleRate)
                            }
                        }
                        codec.releaseOutputBuffer(outIndex, false)
                        if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            outputDone = true
                        }
                    }
                }
            }
            true
        } catch (_: IOException) {
            false
        } catch (_: Exception) {
            false
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { extractor.release() }
        }
    }

    private companion object {
        const val TIMEOUT_US = 10_000L
    }
}
