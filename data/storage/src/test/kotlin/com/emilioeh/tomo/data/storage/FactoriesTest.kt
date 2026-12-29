package com.emilioeh.tomo.data.storage

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.emilioeh.tomo.contracts.SessionDoc
import com.emilioeh.tomo.contracts.TomoSettings
import com.emilioeh.tomo.fakes.TonePcmSource
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34, 36])
class FactoriesTest {
    @Test
    fun create_storage_wires_settings_and_stub_results() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val storage = createStorage(context)

        assertEquals(TomoSettings(), storage.settings.settings.first())
        assertEquals(emptyList(), storage.sessions.sessions.first())

        val doc = SessionDoc(
            id = "s1",
            name = "Test",
            savedAtEpochMs = 1L,
            bpm = 120.0,
            loopBars = 4,
            tracks = emptyList(),
            samples = emptyList(),
            fx = emptyMap(),
        )
        val tone = TonePcmSource(hz = 440.0, channels = 2, frames = 480)

        assertTrue(storage.sessions.save(doc, emptyMap()).isFailure)
        assertTrue(storage.sessions.load("s1").isFailure)
        assertTrue(storage.sessions.delete("s1").isFailure)
        assertTrue(storage.exporter.export("mix", tone).isFailure)
    }
}
