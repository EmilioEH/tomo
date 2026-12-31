package com.emilioeh.tomo.data.storage

import com.emilioeh.tomo.contracts.PcmSource
import java.io.File
import java.io.IOException
import java.io.OutputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.ShortBuffer

/** Thrown when a WAV file is malformed, truncated, or uses an unsupported format. */
class WavFormatException(message: String) : IOException(message)

/**
 * Off-heap [PcmSource] backed by a direct little-endian 16-bit PCM [ByteBuffer].
 *
 * Immutable after creation so readers can safely slice from any thread.
 */
class DirectPcmSource internal constructor(
    override val channels: Int,
    override val frames: Int,
    private val rawBytes: ByteBuffer,
) : PcmSource {
    val isDirect: Boolean
        get() = rawBytes.isDirect

    override fun read(startFrame: Int, dest: ShortBuffer, frameCount: Int): Int {
        require(startFrame >= 0) { "startFrame is $startFrame" }
        if (frameCount <= 0 || startFrame >= frames) return 0
        val count = minOf(frameCount, frames - startFrame, dest.remaining() / channels).coerceAtLeast(0)
        if (count == 0) return 0
        // duplicate() resets byte order to BIG_ENDIAN, so restore LITTLE_ENDIAN explicitly.
        val src = rawBytes.duplicate().order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
        src.position(startFrame * channels)
        src.limit((startFrame + count) * channels)
        dest.put(src)
        return count
    }
}

/**
 * Block-streaming 16-bit 48 kHz RIFF/WAVE reader and writer.
 */
object WavFile {
    const val SAMPLE_RATE: Int = 48_000
    const val BITS_PER_SAMPLE: Int = 16
    const val HEADER_BYTES: Int = 44
    const val DEFAULT_BLOCK_FRAMES: Int = 4096

    fun write(
        source: PcmSource,
        out: OutputStream,
        blockFrames: Int = DEFAULT_BLOCK_FRAMES,
        /** Whole chunks to go after the sound. */
        tags: ByteArray = ByteArray(0),
    ) {
        val channels = source.channels
        val frames = source.frames
        require(channels in 1..2) { "Unsupported channel count: $channels" }
        require(frames >= 0) { "Negative frame count: $frames" }
        require(blockFrames > 0) { "blockFrames must be positive: $blockFrames" }

        val dataBytesLong = frames.toLong() * channels * BYTES_PER_SAMPLE
        require(dataBytesLong <= Int.MAX_VALUE - (HEADER_BYTES - 8) - tags.size) {
            "WAV data too large: $dataBytesLong bytes"
        }
        val dataBytes = dataBytesLong.toInt()

        val header = ByteBuffer.allocate(HEADER_BYTES).order(ByteOrder.LITTLE_ENDIAN)
        header.put(RIFF_TAG)
        header.putInt(36 + dataBytes + tags.size)
        header.put(WAVE_TAG)
        header.put(FMT_TAG)
        header.putInt(16) // PCM fmt chunk size
        header.putShort(1) // PCM format tag
        header.putShort(channels.toShort())
        header.putInt(SAMPLE_RATE)
        header.putInt(SAMPLE_RATE * channels * BYTES_PER_SAMPLE)
        header.putShort((channels * BYTES_PER_SAMPLE).toShort())
        header.putShort(BITS_PER_SAMPLE.toShort())
        header.put(DATA_TAG)
        header.putInt(dataBytes)
        out.write(header.array())

        val bytesPerFrame = channels * BYTES_PER_SAMPLE
        val byteBuf = ByteBuffer.allocate(blockFrames * bytesPerFrame).order(ByteOrder.LITTLE_ENDIAN)
        val shortView = byteBuf.asShortBuffer()
        val array = byteBuf.array()

        var frame = 0
        while (frame < frames) {
            val toRead = minOf(blockFrames, frames - frame)
            shortView.clear()
            shortView.limit(toRead * channels)
            val got = source.read(frame, shortView, toRead)
            if (got <= 0) {
                throw IOException("PCM source stopped early at frame $frame of $frames.")
            }
            out.write(array, 0, got * bytesPerFrame)
            frame += got
        }
        out.write(tags)
        out.flush()
    }

    fun readToDirectBuffer(file: File): DirectPcmSource {
        RandomAccessFile(file, "r").use { raf ->
            raf.channel.use { channel ->
                val fileSize = channel.size()
                if (fileSize < 12L) {
                    throw WavFormatException("WAV file ${file.name} is too short.")
                }

                val riffHeader = ByteBuffer.allocate(12).order(ByteOrder.LITTLE_ENDIAN)
                readFully(channel, riffHeader, 0L, file.name)
                riffHeader.flip()
                if (!matchesTag(riffHeader, 0, RIFF_TAG) || !matchesTag(riffHeader, 8, WAVE_TAG)) {
                    throw WavFormatException("WAV file ${file.name} has an invalid RIFF/WAVE header.")
                }

                var foundFmt = false
                var channels = 0
                var foundData = false
                var dataOffset = 0L
                var dataSize = 0L

                val chunkHeader = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN)
                var pos = 12L
                while (pos + 8L <= fileSize) {
                    chunkHeader.clear()
                    readFully(channel, chunkHeader, pos, file.name)
                    chunkHeader.flip()
                    val chunkSize = chunkHeader.getInt(4).toLong() and 0xFFFF_FFFFL
                    val bodyStart = pos + 8L
                    if (chunkSize > fileSize - bodyStart) {
                        throw WavFormatException("WAV file ${file.name} is truncated.")
                    }

                    when {
                        matchesTag(chunkHeader, 0, FMT_TAG) -> {
                            if (chunkSize < 16L) {
                                throw WavFormatException("WAV file ${file.name} has an invalid fmt chunk.")
                            }
                            val fmt = ByteBuffer.allocate(16).order(ByteOrder.LITTLE_ENDIAN)
                            readFully(channel, fmt, bodyStart, file.name)
                            fmt.flip()
                            val audioFormat = fmt.getShort(0).toInt() and 0xFFFF
                            val ch = fmt.getShort(2).toInt() and 0xFFFF
                            val sampleRate = fmt.getInt(4)
                            val blockAlign = fmt.getShort(12).toInt() and 0xFFFF
                            val bits = fmt.getShort(14).toInt() and 0xFFFF

                            if (audioFormat != 1 || ch !in 1..2 || sampleRate != SAMPLE_RATE || bits != BITS_PER_SAMPLE) {
                                throw WavFormatException(
                                    "WAV file ${file.name} must be 16-bit 48 kHz mono or stereo PCM.",
                                )
                            }
                            if (blockAlign != ch * BYTES_PER_SAMPLE) {
                                throw WavFormatException("WAV file ${file.name} has invalid block alignment.")
                            }
                            channels = ch
                            foundFmt = true
                        }

                        matchesTag(chunkHeader, 0, DATA_TAG) -> {
                            dataOffset = bodyStart
                            dataSize = chunkSize
                            foundData = true
                        }
                    }

                    val paddedSize = chunkSize + (chunkSize and 1L)
                    if (paddedSize > fileSize - bodyStart) {
                        // Tolerate a missing trailing pad byte only on the final chunk when already parsed.
                        pos = fileSize
                    } else {
                        pos = bodyStart + paddedSize
                    }
                }

                if (!foundFmt || !foundData) {
                    throw WavFormatException("WAV file ${file.name} is missing fmt or data chunks.")
                }
                val bytesPerFrame = channels * BYTES_PER_SAMPLE
                if (dataSize % bytesPerFrame != 0L) {
                    throw WavFormatException("WAV file ${file.name} has incomplete sample frames.")
                }
                if (dataSize > Int.MAX_VALUE.toLong()) {
                    throw WavFormatException("WAV file ${file.name} is too large to load.")
                }

                val direct = ByteBuffer.allocateDirect(dataSize.toInt()).order(ByteOrder.LITTLE_ENDIAN)
                readFully(channel, direct, dataOffset, file.name)
                direct.flip()
                return DirectPcmSource(
                    channels = channels,
                    frames = (dataSize / bytesPerFrame).toInt(),
                    rawBytes = direct,
                )
            }
        }
    }

    private fun readFully(
        channel: java.nio.channels.FileChannel,
        dest: ByteBuffer,
        startPos: Long,
        fileName: String,
    ) {
        var pos = startPos
        while (dest.hasRemaining()) {
            val got = channel.read(dest, pos)
            if (got <= 0) {
                throw WavFormatException("WAV file $fileName ended unexpectedly.")
            }
            pos += got
        }
    }

    private fun matchesTag(buf: ByteBuffer, offset: Int, tag: ByteArray): Boolean {
        for (i in tag.indices) {
            if (buf.get(offset + i) != tag[i]) return false
        }
        return true
    }

    private const val BYTES_PER_SAMPLE: Int = 2
    private val RIFF_TAG = "RIFF".encodeToByteArray()
    private val WAVE_TAG = "WAVE".encodeToByteArray()
    private val FMT_TAG = "fmt ".encodeToByteArray()
    private val DATA_TAG = "data".encodeToByteArray()
}
