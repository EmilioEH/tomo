package com.emilioeh.tomo

import com.emilioeh.tomo.audio.fx.FxKnob
import com.emilioeh.tomo.audio.fx.FxPreset
import com.emilioeh.tomo.audio.tape.LoopState
import com.emilioeh.tomo.contracts.ExportedWav
import com.emilioeh.tomo.contracts.LoadedSession
import com.emilioeh.tomo.contracts.PcmSource
import com.emilioeh.tomo.contracts.SampleMode
import com.emilioeh.tomo.contracts.SessionDoc
import com.emilioeh.tomo.contracts.SessionStore
import com.emilioeh.tomo.contracts.SessionSummary
import com.emilioeh.tomo.contracts.WavExporter
import com.emilioeh.tomo.fakes.InMemorySessionStore
import java.io.IOException
import java.nio.ShortBuffer
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest

/** Saving, coming back and sharing, with the real loops. */
@OptIn(ExperimentalCoroutinesApi::class)
class JamTest {
    private fun test(body: suspend TestScope.() -> Unit) = runTest(UnconfinedTestDispatcher()) { body() }
    private fun TestScope.tomo(sessions: SessionStore = InMemorySessionStore(), exporter: WavExporter = NoExporter) =
        Rig(backgroundScope, UnconfinedTestDispatcher(testScheduler), sessions, exporter = exporter)

    private fun TestScope.wait() = testScheduler.advanceTimeBy(5_000)

    @Test
    fun last_jam() = test {
        val store = InMemorySessionStore()
        val first = tomo(store)
        first.recordLoop(0)
        wait()
        assertTrue(store.load("last-jam").isSuccess, "kept by itself")

        // Tomo was closed. The next start offers it, and it sounds as before.
        val next = tomo(store)
        assertNotNull(next.model.jams.state.value.lastJam)
        assertEquals(LoopState.EMPTY, next.tape.loops[0].state)
        next.model.jams.takeLastJam()
        next.run(.2)
        assertTrue(next.tape.loops[0].state in setOf(LoopState.PLAYING, LoopState.MUTED), "${next.tape.loops[0].state}")
        assertEquals("Chords", next.model.tape.state.value.nameOf(0))
        assertNull(next.model.jams.state.value.lastJam)

        // Saving it under a name clears the offer.
        next.model.jams.save("Kitchen")
        wait()
        assertEquals(listOf("Kitchen"), store.sessions.first().map { it.name })
        assertNull(tomo(store).model.jams.state.value.lastJam)
    }

    @Test
    fun an_unanswered_last_jam_is_never_lost() = test {
        val store = InMemorySessionStore()
        tomo(store).recordLoop(0)
        wait()
        val next = tomo(store)
        next.recordLoop(1) // he just starts something new
        wait()
        val kept = store.sessions.first().single()
        assertTrue(kept.name.startsWith("Song from "), kept.name)
        assertEquals(listOf(0), store.load(kept.id).getOrThrow().doc.tracks.map { it.index })
    }

    @Test
    fun save_failure_says_the_old_jam_is_safe() = test {
        val store = object : SessionStore {
            val real = InMemorySessionStore()
            var full = false
            override val sessions get() = real.sessions
            override suspend fun save(doc: SessionDoc, pcm: Map<String, PcmSource>): Result<Unit> =
                if (full) Result.failure(IOException("Could not save the song because storage is full. Your older saved song is still safe.")) else real.save(doc, pcm)
            override suspend fun load(id: String) = real.load(id)
            override suspend fun delete(id: String) = real.delete(id)
        }
        val tomo = tomo(store)
        tomo.recordLoop(0)
        tomo.model.jams.save("Kitchen")
        wait()
        store.full = true
        tomo.model.jams.save("Kitchen")
        assertEquals("Could not save the song because storage is full. Your older saved song is still safe.", tomo.model.jams.state.value.message)
        assertEquals("Kitchen", store.sessions.first().single().name)
    }

    @Test
    fun samples_and_effects_come_back_with_a_saved_jam() = test {
        val tomo = tomo()
        tomo.recordSound()
        val sound = tomo.model.sound
        sound.rename("Bell")
        sound.setMode(SampleMode.LOOP)
        sound.setBackwards(true)
        sound.setLouder(true)
        sound.trim(.25f, .75f)
        sound.setFx(FxKnob.WARMTH, .7f)
        sound.setFx(FxKnob.SPACE, .5f)
        val before = assertNotNull(sound.state.value.sound).edits
        tomo.model.setBpm(111)
        tomo.model.jams.save("Full")

        tomo.model.jams.startNew()
        sound.erase()
        sound.setVibe(FxPreset.CLEAN)
        tomo.model.setBpm(80)

        tomo.model.jams.open(tomo.sessions.sessions.first().single().id)
        val back = assertNotNull(sound.state.value.sounds[0])
        assertEquals("Bell", back.name)
        assertEquals(SampleMode.LOOP, back.edits.mode)
        assertTrue(back.edits.reversed && back.edits.normalized)
        assertEquals(before.start to before.end, back.edits.start to back.edits.end)
        assertEquals(.7f, sound.state.value.fx.getValue(FxKnob.WARMTH))
        assertEquals(.5f, sound.state.value.fx.getValue(FxKnob.SPACE))
        assertEquals(111, tomo.model.ui.value.bpm)
    }

    @Test
    fun each_part_has_its_own_effects_and_they_come_back() = test {
        val tomo = tomo()
        val sound = tomo.model.sound
        tomo.recordLoop(0)
        sound.setTrackFx(2, FxKnob.SPACE, .4f)
        sound.setTrackFx(0, FxKnob.WARMTH, .6f)
        sound.setFx(FxKnob.SPACE, .1f)
        tomo.model.jams.save("Echoes")
        tomo.model.jams.startNew()
        sound.setTrackFx(2, FxKnob.SPACE, 0f)
        sound.setTrackFx(1, FxKnob.WARMTH, .9f)
        tomo.model.jams.open(tomo.sessions.sessions.first().single().id)
        assertEquals(.4f, sound.state.value.trackFx(2, FxKnob.SPACE))
        assertEquals(.6f, sound.state.value.trackFx(0, FxKnob.WARMTH))
        assertEquals(0f, sound.state.value.trackFx(1, FxKnob.WARMTH))
        assertEquals(.1f, sound.state.value.fx.getValue(FxKnob.SPACE))
    }

    @Test
    fun a_loop_comes_back_with_its_loudness_and_length() = test {
        val tomo = tomo()
        tomo.recordLoop(2)
        tomo.model.tape.choose(2)
        tomo.model.tape.setVolume(.3f)
        tomo.model.tape.setLength(2f)
        tomo.model.jams.save("Loud")
        tomo.model.jams.startNew()
        assertEquals(LoopState.EMPTY, tomo.tape.loops[2].state)
        tomo.model.jams.open(tomo.sessions.sessions.first().single().id)
        assertEquals(.3f, tomo.tape.loops[2].volume, .001f)
        assertEquals(2f, tomo.tape.loops[2].times)
    }

    @Test
    fun a_mix_has_the_loops_in_it() = test {
        var frames = 0
        var loudest = 0
        val exporter = object : WavExporter {
            override suspend fun export(title: String, mix: PcmSource): Result<ExportedWav> {
                val block = ShortBuffer.allocate(4_800 * 2)
                while (frames < mix.frames) {
                    block.clear()
                    frames += mix.read(frames, block, 4_800).also { check(it > 0) }
                    for (i in 0 until block.position()) loudest = maxOf(loudest, abs(block[i].toInt()))
                }
                return Result.success(ExportedWav("content://mix", "$title.wav"))
            }
        }
        val tomo = tomo(exporter = exporter)
        tomo.recordLoop(0)
        tomo.model.jams.mix(2)
        assertTrue(frames >= tomo.model.jams.secondsOf(2) * 48_000, "$frames frames, ${tomo.model.jams.secondsOf(2)} seconds")
        assertTrue(loudest > 300, "loudest $loudest")
        assertNotNull(tomo.model.jams.state.value.mixed)
        assertNull(tomo.model.jams.state.value.mixing)
    }

    @Test
    fun cancel_leaves_no_file() = test {
        var done = false
        var undone = false
        val exporter = object : WavExporter {
            override suspend fun export(title: String, mix: PcmSource): Result<ExportedWav> = try {
                CompletableDeferred<Unit>().await()
                done = true
                Result.success(ExportedWav("", ""))
            } finally {
                undone = !done
            }
        }
        val tomo = tomo(exporter = exporter)
        tomo.recordLoop(0)
        tomo.model.jams.mix(1)
        assertNotNull(tomo.model.jams.state.value.mixing)
        tomo.model.jams.cancelMix()
        assertNull(tomo.model.jams.state.value.mixing)
        assertNull(tomo.model.jams.state.value.mixed)
        assertTrue(undone)
    }

    @Test
    fun a_store_that_cannot_be_read_still_lets_him_play() = test {
        val broken = object : SessionStore {
            override val sessions: Flow<List<SessionSummary>> = flowOf(emptyList())
            override suspend fun save(doc: SessionDoc, pcm: Map<String, PcmSource>) = Result.failure<Unit>(IOException("No room"))
            override suspend fun load(id: String) = Result.failure<LoadedSession>(IOException("Broken"))
            override suspend fun delete(id: String) = Result.failure<Unit>(IOException("Broken"))
        }
        val tomo = tomo(broken)
        tomo.recordLoop(0)
        wait()
        assertEquals(LoopState.PLAYING, tomo.tape.loops[0].state)
    }
}
