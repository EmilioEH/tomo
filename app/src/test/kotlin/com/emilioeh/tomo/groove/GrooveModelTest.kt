package com.emilioeh.tomo.groove

import com.emilioeh.tomo.NoExporter
import com.emilioeh.tomo.Rig
import com.emilioeh.tomo.audio.groove.PartSound
import com.emilioeh.tomo.audio.tape.LoopState
import com.emilioeh.tomo.contracts.ExportedWav
import com.emilioeh.tomo.contracts.Feel
import com.emilioeh.tomo.contracts.GroovePart
import com.emilioeh.tomo.contracts.PcmSource
import com.emilioeh.tomo.contracts.SessionStore
import com.emilioeh.tomo.contracts.WavExporter
import com.emilioeh.tomo.fakes.InMemorySessionStore
import com.emilioeh.tomo.play.Key
import com.emilioeh.tomo.play.Scale
import com.emilioeh.tomo.ui.Page
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest

/** The Groove page's four parts with the phone's real sound. */
@OptIn(ExperimentalCoroutinesApi::class)
class GrooveModelTest {
    private fun test(body: suspend TestScope.() -> Unit) = runTest(UnconfinedTestDispatcher()) { body() }
    private fun TestScope.tomo(sessions: SessionStore = InMemorySessionStore(), exporter: WavExporter = NoExporter) =
        Rig(backgroundScope, UnconfinedTestDispatcher(testScheduler), sessions, exporter = exporter).also { it.model.openPage(Page.GROOVE) }

    private val Rig.groove get() = model.groove
    private val Rig.beat get() = 60.0 / model.ui.value.bpm
    private fun Rig.now(part: GroovePart) = groove.state.value.of(part)
    private fun Rig.beats(part: GroovePart) = now(part).timing.notes.map { it.beat }.sorted()
    private fun Rig.loudest() = phone.heard.maxOf { abs(it) }

    /** Where the jam is when it reaches his ears. */
    private val Rig.hears get() = phone.clock.let { (phone.nanos - it.barOneNanos - 22_000_000L) * it.bpm / 60e9 - tape.zeroBeat }

    /** Waits until he hears [beat], and plays [pad] for a short while. */
    private fun Rig.playAt(beat: Double, pad: Int, beats: Double = .3) {
        while (hears < beat) phone.run(.002)
        groove.padDown(9, pad, phone.nanos)
        run(beats * this.beat)
        groove.padUp(9, phone.nanos)
    }

    @Test
    fun steps_sound_and_come_out_again() = test {
        val tomo = tomo()
        tomo.groove.tapPart(GroovePart.DRUMS)
        assertEquals(PartPage.STEPS, tomo.groove.state.value.page)
        tomo.groove.tapSquare(0, 0.0, .25)
        tomo.groove.tapSquare(1, 1.0, .25)
        assertEquals(listOf(0.0, 1.0), tomo.beats(GroovePart.DRUMS))
        tomo.run(1.0)
        tomo.groove.playOrPause()
        tomo.run(.2)
        assertTrue(tomo.tape.playing)
        assertTrue(tomo.loudest() > .05, "the kick is heard: ${tomo.loudest()}")
        tomo.groove.remove(tomo.now(GroovePart.DRUMS).timing.notes.first { it.beat == 0.0 }.at)
        assertEquals(listOf(1.0), tomo.beats(GroovePart.DRUMS))
        tomo.groove.undo()
        assertEquals(listOf(0.0, 1.0), tomo.beats(GroovePart.DRUMS))
        tomo.groove.playOrPause()
        tomo.run(.2)
        assertFalse(tomo.tape.playing)
    }

    @Test
    fun a_take_loops_exactly_as_he_played_it() = test {
        val tomo = tomo()
        tomo.groove.open(GroovePart.DRUMS, PartPage.LIVE)
        tomo.groove.record(tomo.phone.nanos)
        tomo.run(.1)
        assertTrue(tomo.model.ui.value.metronome, "there is nothing else to play to")
        assertTrue(tomo.hears < 0, "a bar is counted in: ${tomo.hears}")
        val played = listOf(0.03, 1.05, 1.47, 2.02, 3.04, 3.55)
        played.forEach { tomo.playAt(it, 0, .1) }
        while (tomo.hears < 4.1) tomo.run(.05)
        tomo.groove.record(tomo.phone.nanos)
        assertFalse(tomo.model.ui.value.metronome, "the click is only for the first take")
        assertFalse(tomo.groove.state.value.recording)
        assertEquals(1, tomo.now(GroovePart.DRUMS).bars)
        val kept = tomo.beats(GroovePart.DRUMS)
        assertTrue(kept.zip(played).all { (a, b) -> abs(a - b) < .01 } && kept.size == played.size, "played $played, kept $kept")
        assertEquals(Feel.AS_PLAYED, tomo.groove.feel)
        assertTrue(tomo.tape.playing, "it goes on by itself")

        // Tight puts them on squares, and going back finds his own timing again.
        tomo.groove.setFeel(Feel.TIGHT)
        assertTrue(tomo.beats(GroovePart.DRUMS).all { abs(it * 12 - Math.round(it * 12)) < 1e-6 }, "${tomo.beats(GroovePart.DRUMS)}")
        tomo.groove.setFeel(Feel.AS_PLAYED)
        assertEquals(kept, tomo.beats(GroovePart.DRUMS))
    }

    @Test
    fun a_second_take_lies_on_top_and_undo_takes_only_that_one() = test {
        val tomo = tomo()
        tomo.groove.open(GroovePart.DRUMS, PartPage.STEPS)
        tomo.groove.tapSquare(0, 0.0, .25)
        tomo.groove.turnTo(PartPage.LIVE)
        tomo.groove.record(tomo.phone.nanos)
        tomo.playAt(1.3, 1, .1)
        assertEquals(1, tomo.now(GroovePart.DRUMS).count, "not final yet")
        assertEquals(2, tomo.groove.state.value.shown(GroovePart.DRUMS).count, "but there to see")
        tomo.groove.record(tomo.phone.nanos)
        assertEquals(2, tomo.now(GroovePart.DRUMS).count)
        tomo.groove.undo()
        assertEquals(listOf(0.0), tomo.beats(GroovePart.DRUMS))
    }

    @Test
    fun whatever_stops_the_jam_the_take_is_kept() = test {
        for ((i, stop) in listOf<(Rig) -> Unit>({ it.groove.playOrPause() }, { it.groove.close() }, { it.model.openPage(Page.PLAY) }, { it.model.lock() }, { it.model.allQuiet() }, { it.audio.lose() }).withIndex()) {
            val tomo = tomo()
            tomo.groove.open(GroovePart.BASS, PartPage.LIVE)
            tomo.groove.record(tomo.phone.nanos)
            tomo.playAt(.5, 2)
            tomo.groove.padDown(3, 1, tomo.phone.nanos)
            tomo.run(.1)
            stop(tomo)
            tomo.run(.2)
            assertFalse(tomo.groove.state.value.recording)
            assertEquals(2, tomo.now(GroovePart.BASS).count)
            assertEquals(if (i == 0) setOf(1) else emptySet(), tomo.groove.state.value.down) // while paused he can still play
            assertFalse(tomo.model.ui.value.metronome)
        }
    }

    @Test
    fun a_new_key_moves_every_note() = test {
        val tomo = tomo()
        tomo.groove.open(GroovePart.BASS, PartPage.STEPS)
        tomo.groove.tapSquare(0, 0.0, .5)
        tomo.groove.open(GroovePart.RHYTHM, PartPage.STEPS)
        tomo.groove.tapSquare(1, 0.0, .5)
        fun names(part: GroovePart) = tomo.now(part).timing.notes.map { nameOf(it.note, tomo.groove.state.value.key) }
        assertEquals(listOf("C") to listOf("C"), names(GroovePart.BASS) to names(GroovePart.RHYTHM))
        tomo.model.play.setKey(Key(2, Scale.MAJOR))
        assertEquals(listOf("D") to listOf("D"), names(GroovePart.BASS) to names(GroovePart.RHYTHM))
    }

    @Test
    fun a_recording_hides_the_notes_and_they_come_back() = test {
        val tomo = tomo()
        tomo.groove.open(GroovePart.DRUMS, PartPage.STEPS)
        tomo.groove.tapSquare(0, 0.0, .25)
        tomo.groove.close()
        tomo.recordLoop(0)
        assertEquals(LoopState.PLAYING, tomo.tape.loops[0].state)
        assertTrue(tomo.now(GroovePart.DRUMS).hasNotes)
        tomo.groove.open(GroovePart.DRUMS, PartPage.LIVE)
        tomo.groove.record(tomo.phone.nanos)
        assertFalse(tomo.groove.state.value.recording, "a recording has the part")
        tomo.model.tape.erase()
        tomo.run(.1)
        assertEquals(LoopState.EMPTY, tomo.tape.loops[0].state)
        assertEquals(listOf(0.0), tomo.beats(GroovePart.DRUMS))
    }

    @Test
    fun a_jam_of_notes_is_saved_and_opened() = test {
        val store = InMemorySessionStore()
        val tomo = tomo(store)
        tomo.model.play.setKey(Key(7, Scale.MINOR))
        tomo.groove.open(GroovePart.LEAD, PartPage.STEPS)
        tomo.groove.addBars()
        tomo.groove.tapSquare(3, 5.5, .5)
        tomo.groove.setSound(PartSound.THUMB_PIANO)
        tomo.model.tape.setVolume(.4f)
        tomo.groove.tapPart(GroovePart.LEAD) // muted
        tomo.run(.1)
        testScheduler.advanceTimeBy(5_000)
        val doc = store.load("last-jam").getOrThrow().doc
        assertEquals(listOf(3), doc.tracks.map { it.index })
        assertNull(doc.tracks.single().pcm)

        val next = tomo(store)
        assertNotNull(next.model.jams.state.value.lastJam)
        next.model.jams.takeLastJam()
        next.run(.2)
        assertEquals(Key(7, Scale.MINOR), next.model.play.state.value.key)
        assertEquals(tomo.now(GroovePart.LEAD).book.now, next.now(GroovePart.LEAD).book.now)
        assertEquals(tomo.now(GroovePart.LEAD).sound, next.now(GroovePart.LEAD).sound)
        assertEquals(.4f, next.tape.loops[3].volume, .01f)
        assertTrue(next.tape.loops[3].muted)

        next.model.jams.startNew()
        next.run(.2)
        assertFalse(next.groove.state.value.hasNotes)
        assertFalse(next.tape.loops[3].muted)
    }

    @Test
    fun a_jam_of_recordings_is_saved_as_before() = test {
        val store = InMemorySessionStore()
        val tomo = tomo(store)
        tomo.recordLoop(0)
        testScheduler.advanceTimeBy(5_000)
        assertNull(store.load("last-jam").getOrThrow().doc.groove)
        assertEquals(1, store.load("last-jam").getOrThrow().doc.schemaVersion)
        assertTrue(store.sessions.first().isEmpty())
    }

    @Test
    fun a_mix_holds_the_notes() = test {
        var loudest = 0
        val exporter = object : WavExporter {
            override suspend fun export(title: String, mix: PcmSource): Result<ExportedWav> {
                val some = java.nio.ShortBuffer.allocate(48_000 * 2)
                mix.read(0, some, 48_000)
                loudest = some.array().maxOf { abs(it.toInt()) }
                return Result.success(ExportedWav("content://1", title))
            }
        }
        val tomo = tomo(exporter = exporter)
        tomo.groove.open(GroovePart.DRUMS, PartPage.STEPS)
        tomo.groove.tapSquare(0, 0.0, .25)
        tomo.model.jams.mix(1)
        testScheduler.advanceTimeBy(5_000)
        assertTrue(loudest > 2_000, "$loudest")
    }

    @Test
    fun a_faster_tempo_needs_no_question_when_there_are_only_notes() = test {
        val tomo = tomo()
        tomo.groove.open(GroovePart.DRUMS, PartPage.STEPS)
        tomo.groove.tapSquare(0, 0.0, .25)
        tomo.model.setBpm(120)
        assertEquals(120, tomo.model.ui.value.bpm)
    }

    @Test
    fun notes_can_be_changed_by_hand() = test {
        val tomo = tomo()
        tomo.groove.open(GroovePart.BASS, PartPage.STEPS)
        tomo.groove.drawNote(4, 1.0, .75)
        val at = tomo.now(GroovePart.BASS).timing.notes.single().at
        tomo.groove.pick(at)
        tomo.groove.louder(20)
        tomo.groove.longer(2.0)
        tomo.groove.move(at, 2.13)
        val note = tomo.now(GroovePart.BASS).timing.notes.single()
        assertEquals(listOf(2.13, 1.5, 120.0), listOf(note.beat, note.note.beats, note.note.velocity.toDouble()))
        repeat(3) { tomo.groove.undo() }
        assertEquals(1.0, tomo.now(GroovePart.BASS).timing.notes.single().beat)
        tomo.groove.undo()
        assertFalse(tomo.now(GroovePart.BASS).hasNotes)
    }
}
