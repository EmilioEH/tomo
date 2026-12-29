package com.emilioeh.tomo.data.audio

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.provider.OpenableColumns
import com.emilioeh.tomo.audio.sampler.Sound
import com.emilioeh.tomo.audio.sampler.SoundRecorder
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

sealed interface FileSound {
    /** [longer] when the file goes on after the 30 seconds that Tomo took. */
    class Ready(val sound: Sound, val name: String, val longer: Boolean) : FileSound

    /** In words for the screen. */
    data class Problem(val words: String) : FileSound
}

fun interface SoundFiles { suspend fun open(uri: Uri): FileSound }

/** Reads WAV, MP3, M4A, OGG and whatever else this phone can play. */
class FileSampleDecoder(private val context: Context) : SoundFiles {
    override suspend fun open(uri: Uri): FileSound = withContext(Dispatchers.IO) {
        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(context, uri, null)
            val recorder = decode(extractor) { ensureActive() } ?: return@withContext NOT_SOUND
            judge(recorder.finish(), nameOf(uri), longer = recorder.full)
        } catch (_: java.io.IOException) {
            NOT_SOUND
        } catch (_: SecurityException) {
            NOT_SOUND
        } catch (_: IllegalStateException) { // broken files end here, MediaCodec's own errors too
            NOT_SOUND
        } catch (_: IllegalArgumentException) {
            NOT_SOUND
        } finally {
            extractor.release()
        }
    }

    private fun decode(extractor: MediaExtractor, stillWanted: () -> Unit): SoundRecorder? {
        val track = (0 until extractor.trackCount).firstOrNull { extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true } ?: return null
        val format = extractor.getTrackFormat(track)
        extractor.selectTrack(track)
        val codec = MediaCodec.createDecoderByType(format.getString(MediaFormat.KEY_MIME)!!)
        try {
            codec.configure(format, null, null, 0)
            codec.start()
            var out = codec.outputFormat
            var recorder: SoundRecorder? = null
            val info = MediaCodec.BufferInfo()
            var allIn = false
            var idle = 0
            while (true) {
                stillWanted()
                if (!allIn) {
                    val slot = codec.dequeueInputBuffer(WAIT_US)
                    if (slot >= 0) {
                        val size = extractor.readSampleData(codec.getInputBuffer(slot)!!, 0)
                        allIn = size < 0
                        codec.queueInputBuffer(slot, 0, maxOf(0, size), maxOf(0, extractor.sampleTime), if (allIn) MediaCodec.BUFFER_FLAG_END_OF_STREAM else 0)
                        extractor.advance()
                    }
                }
                val slot = codec.dequeueOutputBuffer(info, WAIT_US)
                if (slot == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) out = codec.outputFormat
                if (slot < 0) {
                    check(++idle < 500) { "the decoder gives nothing" }
                    continue
                }
                idle = 0
                val wide = out.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                val samples = samplesOf(codec.getOutputBuffer(slot)!!, info, isFloat(out))
                codec.releaseOutputBuffer(slot, false)
                val taker = recorder ?: SoundRecorder(minOf(2, wide)).also { recorder = it }
                val goOn = samples.isEmpty() || taker.write(samples, samples.size / wide, wide, out.getInteger(MediaFormat.KEY_SAMPLE_RATE))
                if (!goOn || info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) return taker
            }
        } finally {
            codec.release()
        }
    }

    private fun isFloat(format: MediaFormat) =
        format.containsKey(MediaFormat.KEY_PCM_ENCODING) && format.getInteger(MediaFormat.KEY_PCM_ENCODING) == AudioFormat.ENCODING_PCM_FLOAT

    private fun nameOf(uri: Uri): String {
        val name = context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null }
        return soundName(name ?: uri.lastPathSegment)
    }

    private companion object {
        const val WAIT_US = 5_000L
    }
}

internal val NOT_SOUND = FileSound.Problem("Tomo can't read this file. WAV, MP3, M4A and OGG files work.")
internal val SILENT = FileSound.Problem("This file is silent, so there is nothing to play.")

internal fun judge(sound: Sound?, name: String, longer: Boolean): FileSound = when {
    sound == null -> NOT_SOUND
    sound.peak < .003f -> SILENT
    else -> FileSound.Ready(sound, name, longer)
}

/** Without the ending, and short enough for a pad. */
internal fun soundName(fileName: String?): String =
    fileName.orEmpty().substringAfterLast('/').substringBeforeLast('.').replace('_', ' ').trim().take(24).trim().ifEmpty { "Sound" }

internal fun samplesOf(bytes: ByteBuffer, info: MediaCodec.BufferInfo, float: Boolean): ShortArray {
    val part = bytes.duplicate().order(ByteOrder.nativeOrder())
    part.position(info.offset).limit(info.offset + info.size)
    if (!float) return ShortArray(info.size / 2).also { part.asShortBuffer().get(it) }
    val floats = part.asFloatBuffer()
    return ShortArray(info.size / 4) { (floats.get(it).coerceIn(-1f, 1f) * 32_767).toInt().toShort() }
}
