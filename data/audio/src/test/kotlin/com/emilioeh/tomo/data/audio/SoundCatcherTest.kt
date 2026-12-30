package com.emilioeh.tomo.data.audio

import com.emilioeh.tomo.audio.PcmInput
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SoundCatcherTest {
    private val phone = FakeBackend()
    private val control = FakeControl()
    private val threads = FakeThreads()
    private val host = AndroidAudioHost(phone, control, threads)
    private val catcher = SoundCatcher(host)
    private val fm1 = FakeInput()
    private val fm1Heard = Heard()

    init {
        phone.plugIn(fm1)
        host.setCapture(CaptureOwner.USB_FM1, fm1Heard)
        threads.go()
    }

    @Test
    fun mic_is_mono_waits_for_the_first_sound_and_pauses_fm1_capture() {
        val mic = QuietThenLoud(channels = 1, quiet = 30)
        phone.inputs[CaptureOwner.FOLD_MIC] = OpenInput.Opened(mic, null)
        assertTrue(catcher.start(CaptureOwner.FOLD_MIC, waits = true))
        val before = fm1Heard.blocks
        assertTrue(fm1.released, "one listens at a time")
        threads.go(3)
        val recorder = assertNotNull(catcher.recorder)
        assertTrue(recorder.waiting && recorder.frames == 0, "a quiet room is nothing to record")
        mic.loud = true
        threads.go(2)
        assertTrue(!recorder.waiting)
        assertEquals(before, fm1Heard.blocks)
        phone.inputs[CaptureOwner.USB_FM1] = OpenInput.Opened(FakeInput(), null)
        val sound = assertNotNull(catcher.stop())
        assertEquals(1, sound.channels)
        assertEquals(96_000 + BEFORE, sound.frames)
        threads.go()
        assertEquals(before + 1, fm1Heard.blocks, "and the FM-1 is back")
        assertNull(catcher.stop())
    }

    @Test
    fun without_waiting_the_mic_takes_it_all() {
        phone.inputs[CaptureOwner.FOLD_MIC] = OpenInput.Opened(QuietThenLoud(channels = 1, quiet = 30), null)
        assertTrue(catcher.start(CaptureOwner.FOLD_MIC))
        threads.go(2)
        assertEquals(96_000, catcher.recorder?.frames)
    }

    @Test
    fun another_app_counts_from_its_first_sound() {
        val app = QuietThenLoud()
        phone.inputs[CaptureOwner.APP_PLAYBACK] = OpenInput.Opened(app, null)
        catcher.start(CaptureOwner.APP_PLAYBACK)
        threads.go(3)
        val recorder = assertNotNull(catcher.recorder)
        assertEquals(0, recorder.frames)
        assertTrue(recorder.silentSeconds > 2.9f)
        app.loud = true
        threads.go()
        assertEquals(48_000 + BEFORE, recorder.frames)
        assertEquals(0f, recorder.silentSeconds)
    }

    @Test
    fun screen_lock_keeps_what_was_recorded_and_returns_to_usb() {
        val app = QuietThenLoud().apply { loud = true }
        phone.inputs[CaptureOwner.APP_PLAYBACK] = OpenInput.Opened(app, null)
        catcher.start(CaptureOwner.APP_PLAYBACK)
        threads.go(2)
        app.gone = true
        phone.inputs.remove(CaptureOwner.APP_PLAYBACK) // Android ended it
        threads.go()
        phone.inputs[CaptureOwner.USB_FM1] = OpenInput.Opened(FakeInput(), null)
        assertEquals(96_000, assertNotNull(catcher.stop()).frames)
        assertEquals(CaptureOwner.USB_FM1, host.status.value.capture.owner)
        assertTrue(host.status.value.capture.listening)
    }

    private class QuietThenLoud(override val channels: Int = 2, private val quiet: Int = 0) : InputPort {
        var loud = false
        var gone = false
        override val name = "Another app"
        override val sampleRate = 48_000
        override val blockFrames = 48_000
        override val delayMs = null
        override val fromRightDevice = true
        override fun record() = Unit
        override fun soundedAtNanos(frame: Long) = frame
        override fun read(block: ShortArray): Int { block.fill((if (loud) 900 else quiet).toShort()); return if (gone) -1 else blockFrames }
        override fun halt() = Unit
        override fun release() = Unit
    }

    // --- The FM-1's own way in ---

    private class Input : PcmInput {
        val log = mutableListOf<String>()
        override fun open(sampleRate: Int, channels: Int) { log += "open $sampleRate $channels" }
        override fun write(samples: ShortArray, frames: Int, soundedAtNanos: Long): Int { log += "write $frames"; return frames }
        override fun close() { log += "close" }
    }

    @Test
    fun fm1_sound_goes_to_the_engine() {
        val engine = Input()
        val listener = Fm1Listener(engine)
        val block = ShortArray(8)
        listener.onAudio(block, 4, 2, 44_100, 1)
        listener.onAudio(block, 4, 2, 44_100, 2)
        listener.gone(); listener.gone()
        listener.onAudio(block, 2, 4, 48_000, 3)
        assertEquals(listOf("open 44100 2", "write 4", "write 4", "close", "open 48000 4", "write 2"), engine.log)
    }

    @Test
    fun gaps_are_counted_while_he_plays() {
        var nanos = 0L
        val listener = Fm1Listener(Input()) { nanos }
        val block = ShortArray(882)
        repeat(3_000) { i ->
            nanos += 10_000_000L + if (i == 1_500) 60_000_000L else 0
            listener.onAudio(block, 441, 2, 44_100, nanos - 20_000_000)
        }
        assertEquals(1, listener.gaps)
        listener.gone()
        listener.onAudio(block, 441, 2, 44_100, nanos)
        assertEquals(1, listener.gaps, "still counted after unplugging")
    }

    private companion object {
        /** What the recorder keeps from just before the first sound. */
        const val BEFORE = 1_920
    }
}
