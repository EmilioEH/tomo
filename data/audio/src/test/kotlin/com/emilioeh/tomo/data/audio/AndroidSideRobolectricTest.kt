package com.emilioeh.tomo.data.audio

import android.Manifest
import android.app.Application
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioTrack
import androidx.test.core.app.ApplicationProvider
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadows.ShadowAudioTrack

/** Runs Tomo's Android code against a make-believe Android. It proves the calls are legal, not that sound comes out. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34, 36], shadows = [FloatAudioTrack::class])
class AndroidSideRobolectricTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val service = Robolectric.buildService(TomoForegroundService::class.java, Intent()).create()
    private var host: AndroidAudioHost? = null

    @AfterTest
    fun tearDown() {
        host?.stop()
        service.destroy()
    }

    @Test
    fun ending_it_before_it_is_up_waits_until_it_is() {
        TomoForegroundService.start(app)
        TomoForegroundService.stop(app)
        assertNull(shadowOf(app).nextStoppedService, "Android would close Tomo for this")

        service.startCommand(0, 1)
        assertNotNull(shadowOf(service.get()).lastForegroundNotification)
        assertTrue(shadowOf(service.get()).isStoppedBySelf)
    }

    /** Android 14 and up close an app that asks for the other app's sound before its service says so. */
    @Test
    fun another_app_waits_until_the_service_says_so() {
        shadowOf(app).grantPermissions(Manifest.permission.RECORD_AUDIO)
        val bridge = AppSoundBridge(app)
        var answers = 0
        bridge.begin(android.app.Activity.RESULT_CANCELED, null, {}) { answers++; assertFalse(it, "he said no") }
        assertEquals(1, answers)

        bridge.begin(android.app.Activity.RESULT_OK, Intent(), {}) {
            answers++
            assertTrue(service.get().foregroundServiceType and ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION != 0)
        }
        assertEquals(1, answers, "not before the service is up")
        service.startCommand(0, 1)
        assertEquals(2, answers)

        bridge.end()
        service.startCommand(0, 2)
        assertEquals(0, service.get().foregroundServiceType and ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION, "back to being a music app")
    }

    @Test
    fun service_adds_the_microphone_only_after_permission() {
        TomoForegroundService.start(app)
        service.startCommand(0, 1)
        assertTrue(TomoForegroundService.running.value)
        assertFalse(shadowOf(service.get()).isStoppedBySelf)
        assertEquals(ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK, service.get().foregroundServiceType)
        assertNotNull(shadowOf(service.get()).lastForegroundNotification)

        shadowOf(app).grantPermissions(Manifest.permission.RECORD_AUDIO)
        service.startCommand(0, 2)
        assertEquals(
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK or ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE,
            service.get().foregroundServiceType,
        )
    }

    @Test
    fun service_ends_when_tomo_is_swiped_away() {
        var told = false
        TomoForegroundService.onSwipedAway = { told = true }
        TomoForegroundService.start(app)
        service.startCommand(0, 1)
        service.get().onTaskRemoved(null)
        TomoForegroundService.onSwipedAway = {}
        assertTrue(told)
        assertTrue(shadowOf(service.get()).isStoppedBySelf)
    }

    @Test
    fun the_real_host_starts_asks_for_blocks_and_stops() {
        val host = AndroidAudioHost(app).also { this.host = it }
        var blocks = 0
        host.start { output, frames, _ ->
            assertTrue(output.size == frames * 2)
            blocks++
        }
        waitFor("sound to run") { host.status.value.running && blocks > 3 }

        host.setCapture(CaptureOwner.USB_FM1)
        waitFor("the missing permission to show") { host.status.value.capture.missing != null }

        host.stop()
        waitFor("sound to stop") { !host.status.value.running }
        assertFalse(host.status.value.capture.listening)
    }

    private fun waitFor(what: String, done: () -> Boolean) {
        val end = System.nanoTime() + 5_000_000_000
        while (!done()) {
            check(System.nanoTime() < end) { "Waited 5 s for $what. Status: ${host?.status?.value}" }
            Thread.sleep(10)
        }
    }
}

/** Robolectric's own stand-in takes bytes but no floats, and would say 0 were written. */
@Implements(AudioTrack::class)
class FloatAudioTrack : ShadowAudioTrack() {
    @Suppress("FunctionName", "UNUSED_PARAMETER")
    @Implementation
    fun native_write_float(data: FloatArray, offset: Int, size: Int, format: Int, blocking: Boolean): Int {
        Thread.sleep(1)
        return size
    }
}
