package com.emilioeh.tomo.data.audio

import android.Manifest
import android.app.Application
import android.content.Intent
import android.content.pm.ServiceInfo
import androidx.test.core.app.ApplicationProvider
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Runs Tomo's Android code against a make-believe Android. It proves the calls are legal, not that sound comes out. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34, 36])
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
    fun service_adds_the_microphone_only_after_permission() {
        service.startCommand(0, 1)
        assertTrue(TomoForegroundService.running.value)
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
        service.startCommand(0, 1)
        service.get().onTaskRemoved(null)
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
