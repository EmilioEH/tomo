package com.emilioeh.tomo.data.audio

import com.emilioeh.tomo.contracts.OutputRoute
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AndroidAudioHostTest {
    private val phone = FakeBackend()
    private val control = FakeControl()
    private val threads = FakeThreads()
    private val host = AndroidAudioHost(phone, control, threads)
    private val status get() = host.status.value
    private val ones = RenderCall { output, _, _ -> output.fill(1f) }
    private val loud = FloatArray(8) { 1f }
    private val silent = FloatArray(8)

    @Test
    fun speaker_wanted_but_fm1_got_it_mutes() {
        host.start(ones)
        threads.go()
        assertContentEquals(loud, phone.output.last)
        assertNull(status.mutedReason)

        phone.route = OutputRoute.FM1_RETURN
        phone.onChanged()
        threads.go()
        assertTrue(phone.output.last[0] in 0.5f..0.99f, "fades, so it does not click")
        threads.go()
        assertContentEquals(silent, phone.output.last)
        assertTrue(status.running)
        assertContains(assertNotNull(status.mutedReason), "FM-1")

        phone.route = OutputRoute.SPEAKER
        control.tick() // no message from Android needed
        threads.go(2)
        assertContentEquals(loud, phone.output.last)
        assertNull(status.mutedReason)
    }

    @Test
    fun a_wrong_route_at_the_start_is_silent_from_the_second_block() {
        phone.route = OutputRoute.FM1_RETURN
        host.start(ones)
        threads.go(2)
        assertContentEquals(silent, phone.output.last)
    }

    @Test
    fun each_block_is_told_when_it_is_heard() {
        val times = mutableListOf<Long>()
        host.start { _, frames, heardAt -> assertEquals(4, frames); times += heardAt }
        threads.go(3)
        assertEquals(listOf(1_000L, 1_004L, 1_008L), times)
    }

    @Test
    fun losing_the_sound_to_a_call_stops_and_waits_for_a_tap() {
        host.start(ones)
        phone.someoneCalls()

        assertFalse(status.running)
        assertContains(assertNotNull(status.stoppedReason), "Tap")
        assertEquals(emptyList(), threads.running)
        assertTrue(phone.output.released)

        phone.onChanged()
        control.tick(20)
        assertFalse(status.running, "never starts again by itself")

        host.start(ones)
        assertTrue(status.running)
        assertNull(status.stoppedReason)
    }

    @Test
    fun starting_during_a_call_says_why_it_stays_quiet() {
        phone.focusFree = false
        host.start(ones)
        assertFalse(status.running)
        assertNotNull(status.stoppedReason)
    }

    @Test
    fun render_callback_error_goes_silent_and_reports() {
        var broken = false
        host.start { output, _, _ -> if (broken) error("boom") else output.fill(1f) }
        threads.go()
        broken = true
        threads.go()

        assertFalse(status.running)
        assertNotNull(status.stoppedReason)
        assertEquals(emptyList(), threads.running)

        broken = false
        host.start(ones)
        assertTrue(status.running)
    }

    @Test
    fun a_lost_output_opens_again_but_not_forever() {
        host.start(ones)
        phone.output.dropouts = 2
        phone.output.gone = true
        threads.go()
        assertTrue(status.running)
        assertEquals(2, phone.outputs.size)
        assertEquals(2, status.outputDropouts, "earlier dropouts still count")

        repeat(5) {
            phone.output.gone = true
            threads.go()
        }
        assertFalse(status.running)
        assertNotNull(status.stoppedReason)
        assertEquals(4, phone.outputs.size)
    }

    @Test
    fun no_output_at_all_says_so() {
        phone.outputWorks = false
        host.start(ones)
        assertFalse(status.running)
        assertNotNull(status.stoppedReason)
    }

    @Test
    fun no_microphone_permission() {
        phone.permission = false
        phone.plugIn(FakeInput())
        val heard = Heard()
        host.start(ones)
        host.setCapture(CaptureOwner.USB_FM1, heard)
        threads.go()

        assertTrue(status.running, "the sound still plays")
        assertContentEquals(loud, phone.output.last)
        assertFalse(status.capture.listening)
        assertContains(assertNotNull(status.capture.missing), "microphone permission")

        phone.permission = true
        host.permissionChanged()
        threads.go()
        assertTrue(status.capture.listening)
        assertNull(status.capture.missing)
        assertEquals(1, heard.blocks)
    }

    @Test
    fun stop_ends_everything() {
        val usb = FakeInput()
        phone.plugIn(usb)
        host.start(ones)
        host.setCapture(CaptureOwner.USB_FM1, Heard())
        host.stop()

        assertEquals(HostStatus(), status)
        assertEquals(emptyList(), threads.running)
        assertTrue(usb.released && phone.output.released)
    }
}
