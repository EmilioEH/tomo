package com.emilioeh.tomo.data.audio

import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CaptureManagerTest {
    private val phone = FakeBackend()
    private val control = FakeControl()
    private val threads = FakeThreads()
    private val host = AndroidAudioHost(phone, control, threads)
    private val capture get() = host.status.value.capture

    @Test
    fun only_one_capture_owner() {
        val usb = FakeInput()
        val usbAgain = FakeInput()
        val mic = FakeInput("Phone mic", 48_000, 1)
        val fromFm1 = Heard()
        val fromMic = Heard()
        phone.plugIn(usb)
        phone.inputs[CaptureOwner.FOLD_MIC] = OpenInput.Opened(mic, null)

        host.setCapture(CaptureOwner.USB_FM1, fromFm1)
        threads.go()
        assertEquals(1, fromFm1.blocks)

        host.setCapture(CaptureOwner.FOLD_MIC, fromMic)
        assertTrue(usb.released, "the FM-1 is let go before the mic listens")
        phone.inputs[CaptureOwner.USB_FM1] = OpenInput.Opened(usbAgain, null)
        threads.go(2)
        assertEquals(CaptureOwner.FOLD_MIC, capture.owner)
        assertEquals(listOf(1, 2), listOf(fromFm1.blocks, fromMic.blocks))
        assertEquals(48_000, fromMic.sampleRate)

        host.setCapture(CaptureOwner.IDLE)
        threads.go()
        assertTrue(mic.released)
        assertEquals(CaptureOwner.USB_FM1, capture.owner)
        assertEquals(listOf(2, 2), listOf(fromFm1.blocks, fromMic.blocks))

        host.setCapture(CaptureOwner.IDLE)
        assertEquals(CaptureStatus(), capture)
        assertEquals(emptyList(), threads.running)
    }

    @Test
    fun usb_audio_arriving_after_midi_and_before_it_both_work() {
        val heard = Heard()
        host.setCapture(CaptureOwner.USB_FM1, heard) // asked for first, sound shows up later
        assertFalse(capture.listening)
        assertNotNull(capture.missing)

        val late = FakeInput()
        phone.plugIn(late)
        threads.go()
        assertTrue(capture.listening)
        assertEquals(1, heard.blocks)

        host.stop()
        phone.plugIn(FakeInput()) // sound is there first, asked for later
        host.setCapture(CaptureOwner.USB_FM1, heard)
        threads.go()
        assertEquals(2, heard.blocks)
    }

    @Test
    fun cable_out_and_in_again_listens_again() {
        val heard = Heard()
        val first = FakeInput()
        phone.plugIn(first)
        host.setCapture(CaptureOwner.USB_FM1, heard)
        threads.go()

        phone.unplug(first)
        threads.go()
        assertFalse(capture.listening)
        assertTrue(first.released)

        phone.plugIn(FakeInput())
        threads.go()
        assertTrue(capture.listening)
        assertEquals(2, heard.blocks)
    }

    @Test
    fun a_failed_open_is_tried_again_every_two_seconds() {
        host.setCapture(CaptureOwner.USB_FM1, Heard())
        phone.inputs[CaptureOwner.USB_FM1] = OpenInput.Failed("Busy.")
        phone.onChanged()
        assertEquals("Busy.", capture.missing)

        phone.inputs[CaptureOwner.USB_FM1] = OpenInput.Opened(FakeInput(), null)
        control.tick(7)
        assertFalse(capture.listening)
        control.tick(2)
        assertTrue(capture.listening)
    }

    @Test
    fun the_phones_mic_is_never_taken_for_the_fm1() {
        val heard = Heard()
        val usb = FakeInput().apply { fromRightDevice = false }
        phone.plugIn(usb)
        host.setCapture(CaptureOwner.USB_FM1, heard)
        threads.go(2)
        assertEquals(0, heard.blocks)
        assertFalse(capture.listening)
        assertNotNull(capture.missing)

        usb.fromRightDevice = true
        control.tick()
        threads.go()
        assertEquals(listOf(5_006L), heard.times, "the time counts the blocks that were thrown away")
    }

    @Test
    fun a_broken_listener_stops_listening_but_not_the_sound() {
        phone.plugIn(FakeInput())
        host.start { _, _, _ -> }
        host.setCapture(CaptureOwner.USB_FM1) { _, _, _, _, _ -> error("boom") }
        threads.go(2)

        assertFalse(capture.listening)
        assertNotNull(capture.missing)
        assertTrue(host.status.value.running)
    }

    @Test
    fun more_than_two_channels_warns() {
        fun plan(vararg counts: Int) = planFm1Capture(InputInfo("FM-1", listOf(44_100), counts.toList()))

        assertNull(plan(2).warning)
        assertNull(plan().warning)
        assertContains(assertNotNull(plan(4).warning), "Melodee")
        assertContains(assertNotNull(plan(10).warning), "LOOM-8")
        assertEquals(4, plan(4).channels)
        assertEquals(2, plan(2, 10).channels)
        assertNotNull(plan(2, 10).warning)

        phone.plugIn(FakeInput(channels = 4), plan(4).warning)
        host.setCapture(CaptureOwner.USB_FM1, Heard())
        assertTrue(capture.listening)
        assertEquals(4, capture.channels)
        assertNotNull(capture.warning)
    }

    @Test
    fun the_fm1_is_recorded_at_its_own_rate() {
        fun rate(vararg rates: Int) = planFm1Capture(InputInfo("FM-1", rates.toList(), listOf(2))).sampleRate

        assertEquals(44_100, rate(48_000, 44_100))
        assertEquals(48_000, rate(48_000))
        assertEquals(44_100, rate())
    }
}
