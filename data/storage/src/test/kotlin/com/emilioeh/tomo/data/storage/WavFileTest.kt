package com.emilioeh.tomo.data.storage

import com.emilioeh.tomo.contracts.PcmSource
import com.emilioeh.tomo.fakes.TonePcmSource
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.ShortBuffer
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class WavFileTest {
    private lateinit var tempDir: File

    @BeforeTest
    fun setUp() {
        tempDir = Files.createTempDirectory("tomo-wav-test").toFile()
    }

    @AfterTest
    fun tearDown() {
        tempDir.deleteRecursively()
    }

    @Test
    fun header_and_round_trip_stereo_and_mono() {
        val stereo = TonePcmSource(hz = 440.0, channels = 2, frames = 5_000)
        val stereoFile = File(tempDir, "stereo.wav")
        FileOutputStream(stereoFile).use { WavFile.write(stereo, it, blockFrames = 256) }

        assertEquals(44L + 5_000L * 2 * 2, stereoFile.length())
        val header = ByteBuffer.wrap(stereoFile.readBytes().copyOf(44)).order(ByteOrder.LITTLE_ENDIAN)
        assertEquals("RIFF", String(header.array(), 0, 4))
        assertEquals(36 + 5_000 * 4, header.getInt(4))
        assertEquals("WAVE", String(header.array(), 8, 4))
        assertEquals(1, header.getShort(20).toInt())
        assertEquals(2, header.getShort(22).toInt())
        assertEquals(48_000, header.getInt(24))
        assertEquals(16, header.getShort(34).toInt())

        val loadedStereo = WavFile.readToDirectBuffer(stereoFile)
        assertTrue(loadedStereo.isDirect)
        assertEquals(2, loadedStereo.channels)
        assertEquals(5_000, loadedStereo.frames)
        assertContentEquals(readAll(stereo, blockFrames = 333), readAll(loadedStereo, blockFrames = 333))

        val mono = TonePcmSource(hz = 330.0, channels = 1, frames = 1_234)
        val monoFile = File(tempDir, "mono.wav")
        FileOutputStream(monoFile).use { WavFile.write(mono, it, blockFrames = 128) }

        assertEquals(44L + 1_234L * 2, monoFile.length())
        val loadedMono = WavFile.readToDirectBuffer(monoFile)
        assertTrue(loadedMono.isDirect)
        assertEquals(1, loadedMono.channels)
        assertEquals(1_234, loadedMono.frames)
        assertContentEquals(readAll(mono), readAll(loadedMono))
    }

    @Test
    fun partial_destination_buffer_returns_whole_frames_only() {
        val stereo = TonePcmSource(hz = 220.0, channels = 2, frames = 10)
        val file = File(tempDir, "partial.wav")
        FileOutputStream(file).use { WavFile.write(stereo, it) }
        val loaded = WavFile.readToDirectBuffer(file)

        // Room for 5 shorts = 2 whole stereo frames (1 short left unused).
        val dest = ShortBuffer.allocate(5)
        val got = loaded.read(startFrame = 3, dest = dest, frameCount = 10)
        assertEquals(2, got)
        assertEquals(4, dest.position())
        assertEquals(0, loaded.read(startFrame = 10, dest = ShortBuffer.allocate(10), frameCount = 4))
    }

    @Test
    fun truncated_wav_throws_format_exception() {
        val source = TonePcmSource(hz = 440.0, channels = 2, frames = 100)
        val baos = ByteArrayOutputStream()
        WavFile.write(source, baos)
        val bytes = baos.toByteArray()
        val file = File(tempDir, "short.wav")
        file.writeBytes(bytes.copyOf(bytes.size - 10))

        assertFailsWith<WavFormatException> {
            WavFile.readToDirectBuffer(file)
        }
    }

    private fun readAll(source: PcmSource, blockFrames: Int = 256): ShortArray {
        val dest = ShortBuffer.allocate(source.frames * source.channels)
        var at = 0
        while (at < source.frames) {
            val got = source.read(at, dest, minOf(blockFrames, source.frames - at))
            check(got > 0) { "stopped early at $at of ${source.frames}" }
            at += got
        }
        return dest.array()
    }
}
