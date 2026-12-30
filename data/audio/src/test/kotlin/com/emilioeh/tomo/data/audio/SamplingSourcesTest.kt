package com.emilioeh.tomo.data.audio

import android.net.Uri
import com.emilioeh.tomo.contracts.OutputRoute
import java.io.ByteArrayInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34, 36])
class SamplingSourcesTest {
    @Test
    fun mic_is_mono_and_pauses_fm1_capture() {
        val backend = FakeBackend()
        val control = FakeControl()
        val threads = FakeThreads()
        val host = AndroidAudioHost(backend, control, threads)

        val fm1In = FakeInput("Melodee FM-1", sampleRate = 44_100, channels = 2)
        val micIn = FakeInput("Phone mic", sampleRate = 48_000, channels = 1)
        backend.inputs[CaptureOwner.USB_FM1] = OpenInput.Opened(fm1In, null)
        backend.inputs[CaptureOwner.FOLD_MIC] = OpenInput.Opened(micIn, null)

        host.setCapture(CaptureOwner.USB_FM1)
        assertEquals(CaptureOwner.USB_FM1, host.status.value.capture.owner)

        val sampler = MicSampler(host)
        val muteOnSpeaker = sampler.start(OutputRoute.SPEAKER)
        assertTrue(muteOnSpeaker, "Speaker monitor must mute during mic sampling")
        assertEquals(CaptureOwner.FOLD_MIC, host.status.value.capture.owner)

        // Feed a couple of mono blocks via the host capture loop.
        threads.go(3)
        val recorded = sampler.stop()
        assertNotNull(recorded)
        assertEquals(1, recorded.channels)
        assertTrue(recorded.frames > 0)

        // Stopping mic capture restores FM-1 USB capture automatically.
        assertEquals(CaptureOwner.USB_FM1, host.status.value.capture.owner)

        // With headphones (OTHER), monitor is allowed to stay on.
        val muteOnHeadphones = sampler.start(OutputRoute.OTHER)
        assertFalse(muteOnHeadphones)
        sampler.stop()
    }

    @Test
    fun file_formats() {
        val wav44 = makeWav(sampleRate = 44_100, channels = 2, frames = 4410)
        val wav48 = makeWav(sampleRate = 48_000, channels = 1, frames = 4800)

        val wavDecoder = FileSampleDecoder(
            openStream = { uri ->
                when (uri.lastPathSegment) {
                    "a.wav" -> ByteArrayInputStream(wav44)
                    "b.wav" -> ByteArrayInputStream(wav48)
                    else -> null
                }
            },
            fallbackDecoder = { uri, onPcm ->
                val ext = uri.lastPathSegment?.substringAfterLast('.')
                if (ext in setOf("mp3", "m4a", "ogg")) {
                    val buf = ShortArray(4410 * 2) { (8000 * sin(2 * PI * 440 * (it / 2) / 44_100)).toInt().toShort() }
                    onPcm(buf, 4410, 2, 44_100)
                } else {
                    false
                }
            },
        )

        val rWav44 = assertIs<FileDecodeResult.Ready>(wavDecoder.decode(Uri.parse("content://tomo/a.wav")))
        assertNull(rWav44.truncatedFromSeconds)
        assertEquals(2, rWav44.sound.channels)
        assertTrue(rWav44.sound.frames in 4790..4810, "44.1 kHz should resample to ~4800 frames, got ${rWav44.sound.frames}")

        val rWav48 = assertIs<FileDecodeResult.Ready>(wavDecoder.decode(Uri.parse("content://tomo/b.wav")))
        assertEquals(1, rWav48.sound.channels)
        assertEquals(4800, rWav48.sound.frames)

        for (ext in listOf("mp3", "m4a", "ogg")) {
            val res = assertIs<FileDecodeResult.Ready>(wavDecoder.decode(Uri.parse("content://tomo/clip.$ext")))
            assertTrue(res.sound.frames in 4790..4810, "$ext should decode to 48 kHz")
        }
    }

    @Test
    fun long_file_offers_the_first_30_seconds() {
        val longWav = makeWav(sampleRate = 48_000, channels = 1, frames = 32 * 48_000)
        val decoder = FileSampleDecoder(
            openStream = { ByteArrayInputStream(longWav) },
            fallbackDecoder = { _, _ -> false },
        )
        val res = assertIs<FileDecodeResult.Ready>(decoder.decode(Uri.parse("content://tomo/long.wav")))
        assertEquals(30 * 48_000, res.sound.frames)
        val fromSec = assertNotNull(res.truncatedFromSeconds)
        assertTrue(fromSec > 31f, "Expected original length > 31 s, got $fromSec")
    }

    @Test
    fun broken_or_silent_file_says_so() {
        val silentWav = makeWav(sampleRate = 48_000, channels = 1, frames = 4800, amplitude = 0.0)
        val decoder = FileSampleDecoder(
            openStream = { uri ->
                when (uri.lastPathSegment) {
                    "silent.wav" -> ByteArrayInputStream(silentWav)
                    "broken.wav" -> ByteArrayInputStream("not a wav".encodeToByteArray())
                    else -> null
                }
            },
            fallbackDecoder = { _, _ -> false },
        )

        val silent = assertIs<FileDecodeResult.Failed>(decoder.decode(Uri.parse("content://tomo/silent.wav")))
        assertTrue(silent.plainReason.contains("silent", ignoreCase = true))

        val broken = assertIs<FileDecodeResult.Failed>(decoder.decode(Uri.parse("content://tomo/broken.wav")))
        assertTrue(broken.plainReason.contains("Could not read", ignoreCase = true))
    }

    @Test
    fun picking_nothing_changes_nothing() {
        val decoder = FileSampleDecoder(
            openStream = { error("Should not open stream when cancelled") },
            fallbackDecoder = { _, _ -> error("Should not decode when cancelled") },
        )
        assertEquals(FileDecodeResult.Cancelled, decoder.decode(null))
    }

    private fun makeWav(
        sampleRate: Int,
        channels: Int,
        frames: Int,
        amplitude: Double = 10_000.0,
    ): ByteArray {
        val dataBytes = frames * channels * 2
        val buf = ByteBuffer.allocate(44 + dataBytes).order(ByteOrder.LITTLE_ENDIAN)
        buf.put("RIFF".encodeToByteArray())
        buf.putInt(36 + dataBytes)
        buf.put("WAVE".encodeToByteArray())
        buf.put("fmt ".encodeToByteArray())
        buf.putInt(16)
        buf.putShort(1)
        buf.putShort(channels.toShort())
        buf.putInt(sampleRate)
        buf.putInt(sampleRate * channels * 2)
        buf.putShort((channels * 2).toShort())
        buf.putShort(16)
        buf.put("data".encodeToByteArray())
        buf.putInt(dataBytes)
        for (i in 0 until frames) {
            val s = (amplitude * sin(2.0 * PI * 440.0 * i / sampleRate)).toInt().toShort()
            repeat(channels) { buf.putShort(s) }
        }
        return buf.array()
    }
}
