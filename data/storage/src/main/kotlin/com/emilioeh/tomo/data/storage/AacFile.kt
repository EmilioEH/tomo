package com.emilioeh.tomo.data.storage

import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import com.emilioeh.tomo.contracts.PcmSource
import java.io.File
import java.io.IOException
import java.nio.ByteOrder

/** Makes a small M4A of a mix, with the phone's own AAC encoder. */
internal object AacFile {
    private const val RATE = WavFile.SAMPLE_RATE
    /** Good enough that hardly anyone hears a difference, and about a sixth of a WAV. */
    private const val BITS_PER_SECOND = 256_000
    private const val WAIT_US = 10_000L

    fun write(source: PcmSource, to: File) {
        val format = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, RATE, source.channels).apply {
            setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
            setInteger(MediaFormat.KEY_BIT_RATE, BITS_PER_SECOND)
            setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16_384)
        }
        val codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
        val muxer = MediaMuxer(to.path, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        var track = -1
        try {
            codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            codec.start()
            val info = MediaCodec.BufferInfo()
            var frame = 0
            var allIn = false
            while (true) {
                if (!allIn) {
                    val place = codec.dequeueInputBuffer(WAIT_US)
                    if (place >= 0) {
                        val into = codec.getInputBuffer(place)!!.order(ByteOrder.nativeOrder()).asShortBuffer()
                        val got = if (frame < source.frames) source.read(frame, into, minOf(into.remaining() / source.channels, source.frames - frame)) else 0
                        if (got <= 0 && frame < source.frames) throw IOException("PCM source stopped early at frame $frame of ${source.frames}.")
                        allIn = got <= 0
                        codec.queueInputBuffer(place, 0, got.coerceAtLeast(0) * source.channels * 2, frame * 1_000_000L / RATE, if (allIn) MediaCodec.BUFFER_FLAG_END_OF_STREAM else 0)
                        frame += got.coerceAtLeast(0)
                    }
                }
                val place = codec.dequeueOutputBuffer(info, if (allIn) WAIT_US else 0)
                if (place == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    track = muxer.addTrack(codec.outputFormat)
                    muxer.start()
                } else if (place >= 0) {
                    val isSetup = info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0 // the track has it already
                    if (info.size > 0 && !isSetup) muxer.writeSampleData(track, codec.getOutputBuffer(place)!!, info)
                    codec.releaseOutputBuffer(place, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) break
                }
            }
            muxer.stop()
        } catch (e: IllegalStateException) {
            throw IOException("The encoder stopped.", e)
        } finally {
            runCatching { codec.stop() }
            codec.release()
            runCatching { muxer.release() }
        }
    }
}
