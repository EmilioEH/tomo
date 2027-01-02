package com.emilioeh.tomo

import com.emilioeh.tomo.audio.fx.FxKnob
import com.emilioeh.tomo.audio.fx.FxPreset
import com.emilioeh.tomo.audio.tape.LoopState
import com.emilioeh.tomo.tape.PerformanceFiles
import com.emilioeh.tomo.contracts.GroovePart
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
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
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
    fun a_track_stays_left_or_right_with_its_song_and_goes_along_with_its_copy() = test {
        val tomo = tomo()
        val sound = tomo.model.sound
        fun place(track: Int) = sound.state.value.trackFx(track, FxKnob.PAN)
        tomo.recordLoop(0)
        sound.setTrackFx(0, FxKnob.PAN, 0f) // all the way is 0, and that is not nothing
        sound.setTrackFx(3, FxKnob.PAN, .8f)
        tomo.model.copyTrack(GroovePart.LEAD)
        assertEquals(.8f, place(5))
        tomo.model.removeTrack(GroovePart.entries[5])
        assertEquals(.5f, place(5), "the next track there begins in the middle")
        tomo.model.jams.save("Wide")
        tomo.model.jams.startNew()
        assertEquals(List(8) { .5f }, List(8) { place(it) })
        tomo.phone.posted.clear()
        tomo.model.jams.open(tomo.sessions.sessions.first().single().id)
        assertEquals(listOf(0f, .5f, .5f, .8f, .5f, .5f, .5f, .5f), List(8) { place(it) })
        val told = tomo.phone.posted.filterIsInstance<com.emilioeh.tomo.audio.fx.SetTrackFx>().filter { it.knob == FxKnob.PAN }.associate { it.track to it.value }
        assertEquals(List(8) { place(it) }, List(8) { told[it] })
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
        val tomo = tomo()
        tomo.recordLoop(0)
        tomo.model.jams.save("Kitchen")
        tomo.model.jams.mix(2)
        val made = assertNotNull(tomo.justMade())
        assertTrue(made.size / 2 >= tomo.model.jams.secondsOf(2) * 48_000, "${made.size / 2} frames, ${tomo.model.jams.secondsOf(2)} seconds")
        assertTrue(made.maxOf { abs(it.toInt()) } > 300)
        assertNull(tomo.model.jams.state.value.mixing)
        val kept = tomo.model.performances.state.value.kept.single()
        assertEquals(tomo.model.jams.state.value.open!!.id, kept.about.songId)
        assertEquals(false, kept.about.live)
        assertEquals("Kitchen", tomo.model.performances.nameOf(kept))
    }

    @Test
    fun cancel_leaves_no_file() = test {
        val folder = java.nio.file.Files.createTempDirectory("mix").toFile()
        val tomo = Rig(backgroundScope, UnconfinedTestDispatcher(testScheduler), recordings = PerformanceFiles(folder))
        lateinit var making: Job
        val mix = object : PcmSource {
            override val channels = 2
            override val frames = 480_000
            override fun read(startFrame: Int, dest: ShortBuffer, frameCount: Int): Int {
                if (startFrame > 100_000) { assertEquals(1, folder.list()!!.size); making.cancel() }
                repeat(frameCount * 2) { dest.put(900) }
                return frameCount
            }
        }
        making = backgroundScope.launch(start = CoroutineStart.LAZY) { tomo.model.performances.keepMix(mix) }
        making.start()
        making.join()
        assertTrue(making.isCancelled)
        assertNull(tomo.justMade())
        assertEquals(emptyList(), folder.list()!!.toList())
        folder.deleteRecursively()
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
