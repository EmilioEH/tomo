package com.emilioeh.tomo.data.storage

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.emilioeh.tomo.contracts.PcmSource
import com.emilioeh.tomo.contracts.SessionDoc
import com.emilioeh.tomo.contracts.TomoSettings
import com.emilioeh.tomo.contracts.TrackDoc
import com.emilioeh.tomo.fakes.TonePcmSource
import java.nio.ShortBuffer
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertIs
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
    fun create_storage_wires_settings_sessions_and_exporter() = runBlocking<Unit> {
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
            tracks = listOf(TrackDoc(0, "t0", 4, 120.0, 1f, false)),
            samples = emptyList(),
            fx = emptyMap(),
        )
        val tone = TonePcmSource(hz = 440.0, channels = 2, frames = 480)

        assertTrue(storage.sessions.save(doc, mapOf("t0" to tone)).isSuccess)
        assertEquals(listOf("s1"), storage.sessions.sessions.first().map { it.id })

        val loaded = storage.sessions.load("s1").getOrThrow()
        assertEquals(doc, loaded.doc)
        assertContentEquals(readAll(tone), readAll(loaded.pcm.getValue("t0")))

        assertTrue(storage.sessions.delete("s1").isSuccess)
        assertEquals(emptyList(), storage.sessions.sessions.first())

        // What it writes is in RealWavExporterTest and MediaStoreShelfTest.
        assertIs<RealWavExporter>(storage.exporter)
    }

    private fun readAll(source: PcmSource): ShortArray {
        val dest = ShortBuffer.allocate(source.frames * source.channels)
        var at = 0
        while (at < source.frames) {
            val got = source.read(at, dest, source.frames - at)
            check(got > 0) { "stopped early at $at of ${source.frames}" }
            at += got
        }
        return dest.array()
    }
}
