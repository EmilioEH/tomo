package com.emilioeh.tomo.fakes

import com.emilioeh.tomo.contracts.OutputRoute
import com.emilioeh.tomo.contracts.PcmSource
import com.emilioeh.tomo.contracts.SessionDoc
import com.emilioeh.tomo.contracts.TomoSettings
import com.emilioeh.tomo.contracts.TrackDoc
import java.nio.ShortBuffer
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext

class InMemoryStoresTest {
    private fun doc(id: String, savedAt: Long, name: String = id) = SessionDoc(
        id = id,
        name = name,
        savedAtEpochMs = savedAt,
        bpm = 120.0,
        loopBars = 4,
        tracks = listOf(TrackDoc(0, "t0", 4, 120.0, 1f, false)),
        samples = emptyList(),
        fx = emptyMap(),
    )

    @Test
    fun in_memory_store_round_trip() = runTest {
        val store = InMemorySessionStore()
        val tone = TonePcmSource(440.0, channels = 2, frames = 1_000)

        assertTrue(store.save(doc("a", savedAt = 1), mapOf("t0" to tone)).isSuccess)
        val loaded = store.load("a").getOrThrow()

        assertEquals(doc("a", savedAt = 1), loaded.doc)
        assertEquals(2, loaded.pcm.getValue("t0").channels)
        assertContentEquals(tone.all(), loaded.pcm.getValue("t0").all())
    }

    @Test
    fun a_saved_jam_does_not_change_when_the_source_does() = runTest {
        val live = object : PcmSource {
            var value: Short = 1
            override val channels = 1
            override val frames = 1
            override fun read(startFrame: Int, dest: ShortBuffer, frameCount: Int): Int {
                if (startFrame > 0 || frameCount < 1) return 0
                dest.put(value)
                return 1
            }
        }
        val store = InMemorySessionStore()
        store.save(doc("a", 1), mapOf("t0" to live))
        live.value = 2

        assertContentEquals(shortArrayOf(1), store.load("a").getOrThrow().pcm.getValue("t0").all())
    }

    @Test
    fun list_is_newest_first_and_hides_the_last_jam() = runTest {
        val store = InMemorySessionStore()
        store.save(doc("old", 1), emptyMap())
        store.save(doc("new", 3), emptyMap())
        store.save(doc("last-jam", 9), emptyMap())

        assertEquals(listOf("new", "old"), store.sessions.first().map { it.id })
        assertTrue(store.load("last-jam").isSuccess)
    }

    @Test
    fun saving_again_replaces_and_deleting_removes() = runTest {
        val store = InMemorySessionStore()
        store.save(doc("a", 1), emptyMap())
        store.save(doc("a", 2, name = "Better name"), emptyMap())
        assertEquals(listOf("Better name"), store.sessions.first().map { it.name })

        assertTrue(store.delete("a").isSuccess)
        assertEquals(emptyList(), store.sessions.first())
        assertTrue(store.load("a").isFailure)
    }

    @Test
    fun settings_start_at_defaults_and_two_updates_at_once_both_land() = runTest {
        val store = InMemorySettingsStore()
        assertEquals(TomoSettings(), store.settings.first())

        withContext(Dispatchers.Default) {
            repeat(200) {
                launch { store.update { it.copy(firmwareByUsbName = it.firmwareByUsbName + ("n${it.firmwareByUsbName.size}" to "SLOOP")) } }
            }
        }

        assertEquals(200, store.settings.first().firmwareByUsbName.size)
    }

    @Test
    fun settings_clamp_the_delay_trim() = runTest {
        val store = InMemorySettingsStore()
        store.update { it.copy(delayTrimMs = mapOf(OutputRoute.SPEAKER to 200, OutputRoute.OTHER to -81)) }

        assertEquals(mapOf(OutputRoute.SPEAKER to 80, OutputRoute.OTHER to -80), store.settings.first().delayTrimMs)
    }
}

internal fun PcmSource.all(blockFrames: Int = 256): ShortArray {
    val dest = ShortBuffer.allocate(frames * channels)
    var at = 0
    while (at < frames) {
        val got = read(at, dest, minOf(blockFrames, frames - at))
        check(got > 0) { "stopped early at $at of $frames" }
        at += got
    }
    return dest.array()
}
