package com.emilioeh.tomo.data.audio

import android.media.AudioAttributes
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PlaybackCaptureBridgeTest {
    private class FakeProjectionOps : ProjectionOps {
        val order = mutableListOf<String>()
        var stopCallback: (() -> Unit)? = null
        var stopped = false

        override fun startProjectionService(): Boolean {
            order += "start_service"
            return true
        }

        override fun stopProjectionService() {
            order += "stop_service"
        }

        override fun acquireProjection(token: Any): ProjectionSession {
            order += "get_projection"
            return object : ProjectionSession {
                override fun registerStopCallback(onStop: () -> Unit) {
                    order += "register_callback"
                    stopCallback = onStop
                }

                override fun openInputPort(config: AppCaptureConfig): InputPort {
                    order += "open_input"
                    return FakeInput("App playback", sampleRate = 48_000, channels = 2)
                }

                override fun stop() {
                    stopped = true
                    order += "stop_projection"
                }
            }
        }
    }

    @Test
    fun asks_every_time() {
        val ops = FakeProjectionOps()
        val backend = FakeBackend()
        val host = AndroidAudioHost(backend, FakeControl(), FakeThreads())
        val controller = PlaybackCaptureController(ops, host, myUid = 1042)

        assertTrue(controller.requestConsent())
        assertTrue(controller.onConsentResult(granted = true, token = "tok-1"))
        assertEquals(
            listOf("start_service", "get_projection", "register_callback", "open_input"),
            ops.order,
        )
        controller.stop()

        // Second session requires fresh consent again.
        assertTrue(controller.requestConsent())
        assertEquals(2, controller.consentRequestCount)
        assertFalse(controller.onConsentResult(granted = true, token = null))
    }

    @Test
    fun saying_no_returns_to_the_page() {
        val ops = FakeProjectionOps()
        val backend = FakeBackend()
        val host = AndroidAudioHost(backend, FakeControl(), FakeThreads())
        val controller = PlaybackCaptureController(ops, host, myUid = 1042)

        assertFalse(controller.onConsentResult(granted = false, token = null))
        assertFalse(controller.state.value.active)
        assertNull(controller.state.value.notice)
        assertTrue(ops.order.isEmpty())
    }

    @Test
    fun screen_lock_keeps_what_was_recorded_and_returns_to_usb() {
        val ops = FakeProjectionOps()
        val backend = FakeBackend()
        val control = FakeControl()
        val threads = FakeThreads()
        val host = AndroidAudioHost(backend, control, threads)

        val fm1In = FakeInput("Melodee FM-1", sampleRate = 44_100, channels = 2)
        backend.inputs[CaptureOwner.USB_FM1] = OpenInput.Opened(fm1In, null)
        host.setCapture(CaptureOwner.USB_FM1)
        assertEquals(CaptureOwner.USB_FM1, host.status.value.capture.owner)

        var finishedSoundCount = 0
        var wasSystemStop = false
        val controller = PlaybackCaptureController(ops, host, myUid = 1042) { sound, bySystem ->
            finishedSoundCount = sound?.frames ?: 0
            wasSystemStop = bySystem
        }

        assertTrue(controller.onConsentResult(granted = true, token = "tok-1"))
        assertEquals(CaptureOwner.APP_PLAYBACK, host.status.value.capture.owner)

        val tone = ShortArray(480 * 2) { 1000 }
        controller.feedPcm(tone, frames = 480, channels = 2, sampleRate = 48_000)

        // Screen lock fires MediaProjection.Callback.onStop().
        ops.stopCallback?.invoke()

        assertTrue(wasSystemStop)
        assertEquals(480, finishedSoundCount)
        assertNotNull(controller.state.value.lastSound)
        assertTrue(ops.stopped)
        assertEquals(CaptureOwner.USB_FM1, host.status.value.capture.owner)
    }

    @Test
    fun three_seconds_of_silence_says() {
        val ops = FakeProjectionOps()
        val host = AndroidAudioHost(FakeBackend(), FakeControl(), FakeThreads())
        val controller = PlaybackCaptureController(ops, host, myUid = 1042)

        assertTrue(controller.onConsentResult(granted = true, token = "tok-1"))
        val silence = ShortArray(4800 * 2) // 100 ms per chunk
        repeat(29) { controller.feedPcm(silence, frames = 4800, channels = 2, sampleRate = 48_000) }
        assertNull(controller.state.value.notice)

        controller.feedPcm(silence, frames = 4800, channels = 2, sampleRate = 48_000)
        assertEquals("This app doesn't allow recording", controller.state.value.notice)
        controller.stop()
    }

    @Test
    fun tomo_never_records_itself() {
        val ops = FakeProjectionOps()
        val host = AndroidAudioHost(FakeBackend(), FakeControl(), FakeThreads())
        val controller = PlaybackCaptureController(ops, host, myUid = 7777)

        assertTrue(controller.onConsentResult(granted = true, token = "tok-1"))
        val config = assertNotNull(controller.lastConfig)
        assertEquals(listOf(AudioAttributes.USAGE_MEDIA, AudioAttributes.USAGE_GAME), config.matchUsages)
        assertEquals(7777, config.excludedUid)
        controller.stop()
    }
}
