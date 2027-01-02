package com.emilioeh.tomo.groove

import com.emilioeh.tomo.ui.Page
import com.emilioeh.tomo.NoExporter
import com.emilioeh.tomo.Rig
import com.emilioeh.tomo.audio.groove.PartSound
import com.emilioeh.tomo.audio.tape.LoopState
import com.emilioeh.tomo.contracts.ExportedWav
import com.emilioeh.tomo.audio.groove.timing
import com.emilioeh.tomo.contracts.Feel
import com.emilioeh.tomo.contracts.PartDoc
import com.emilioeh.tomo.contracts.KeyPlace
import com.emilioeh.tomo.contracts.GrooveTake
import com.emilioeh.tomo.contracts.GroovePattern
import com.emilioeh.tomo.contracts.GrooveNote
import com.emilioeh.tomo.contracts.GrooveDoc
import com.emilioeh.tomo.contracts.Quantize
import com.emilioeh.tomo.contracts.QuantizeTo
import com.emilioeh.tomo.contracts.GroovePart
import com.emilioeh.tomo.contracts.PcmSource
import com.emilioeh.tomo.contracts.SessionStore
import com.emilioeh.tomo.contracts.WavExporter
import com.emilioeh.tomo.fakes.InMemorySessionStore
import com.emilioeh.tomo.play.Key
import com.emilioeh.tomo.play.Scale
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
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
        Rig(backgroundScope, UnconfinedTestDispatcher(testScheduler), sessions, exporter = exporter).also { it.model.openPage(Page.ARRANGE) }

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
        assertFalse(tomo.groove.tapPart(GroovePart.DRUMS), "there is nothing to mute yet")
        tomo.groove.openSteps(GroovePart.DRUMS)
        assertTrue(tomo.groove.state.value.steps)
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
        tomo.groove.choose(GroovePart.DRUMS)
        tomo.model.setMetronome(true) // he wants a click to play to
        tomo.groove.record(tomo.phone.nanos)
        tomo.run(.1)
        assertTrue(tomo.hears < 0, "a bar is counted in: ${tomo.hears}")
        val played = listOf(0.03, 1.05, 1.47, 2.02, 3.04, 3.55)
        played.forEach { tomo.playAt(it, 0, .1) }
        while (tomo.hears < 4.1) tomo.run(.05)
        tomo.groove.record(tomo.phone.nanos)
        assertTrue(tomo.model.ui.value.metronome, "it is his click")
        assertFalse(tomo.groove.state.value.recording)
        assertEquals(1, tomo.now(GroovePart.DRUMS).bars)
        val kept = tomo.beats(GroovePart.DRUMS)
        assertTrue(kept.zip(played).all { (a, b) -> abs(a - b) < .01 } && kept.size == played.size, "played $played, kept $kept")
        assertEquals(Quantize(), tomo.now(GroovePart.DRUMS).quantized)
        assertTrue(tomo.tape.playing, "it goes on by itself")

        // Quantize puts them on squares, and Off finds his own timing again.
        tomo.groove.setQuantize(GroovePart.DRUMS, Quantize(QuantizeTo.AUTO))
        assertTrue(tomo.beats(GroovePart.DRUMS).all { abs(it * 12 - Math.round(it * 12)) < 1e-6 }, "${tomo.beats(GroovePart.DRUMS)}")
        tomo.groove.setQuantize(GroovePart.DRUMS, Quantize(QuantizeTo.EIGHTH, triplets = true, strength = 70))
        assertNotEquals(kept, tomo.beats(GroovePart.DRUMS))
        tomo.groove.setQuantize(GroovePart.DRUMS, Quantize(QuantizeTo.OFF))
        assertEquals(kept, tomo.beats(GroovePart.DRUMS))
    }

    @Test
    fun a_second_take_lies_on_top_and_undo_takes_only_that_one() = test {
        val tomo = tomo()
        tomo.groove.openSteps(GroovePart.DRUMS)
        tomo.groove.tapSquare(0, 0.0, .25)
        tomo.groove.close()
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
        for (click in listOf(true, false)) for ((i, stop) in listOf<(Rig) -> Unit>({ it.groove.playOrPause() }, { it.groove.choose(GroovePart.LEAD) }, { it.model.lock() }, { it.model.allQuiet() }, { it.audio.lose() }).withIndex()) {
            val tomo = tomo()
            tomo.groove.choose(GroovePart.BASS)
            if (click) tomo.model.setMetronome(true)
            tomo.groove.record(tomo.phone.nanos)
            tomo.playAt(.5, 2)
            tomo.groove.padDown(3, 1, tomo.phone.nanos)
            tomo.run(.1)
            stop(tomo)
            tomo.run(.2)
            assertFalse(tomo.groove.state.value.recording)
            // Without the click two quick notes are less than a bar, so they go round more often in it.
            if (click) assertEquals(2, tomo.now(GroovePart.BASS).count) else assertTrue(tomo.now(GroovePart.BASS).count.let { it > 0 && it % 2 == 0 })
            assertEquals(if (i == 0) setOf(1) else emptySet(), tomo.groove.state.value.down) // while paused he can still play
        }
    }

    @Test
    fun a_new_key_moves_every_note() = test {
        val tomo = tomo()
        tomo.groove.openSteps(GroovePart.BASS)
        tomo.groove.tapSquare(0, 0.0, .5)
        tomo.groove.openSteps(GroovePart.RHYTHM)
        tomo.groove.tapSquare(1, 0.0, .5)
        fun names(part: GroovePart) = tomo.now(part).timing.notes.map { nameOf(it.note, tomo.groove.state.value.key) }
        assertEquals(listOf("C") to listOf("C"), names(GroovePart.BASS) to names(GroovePart.RHYTHM))
        tomo.model.play.setKey(Key(2, Scale.MAJOR))
        assertEquals(listOf("D") to listOf("D"), names(GroovePart.BASS) to names(GroovePart.RHYTHM))
    }

    @Test
    fun a_recording_hides_the_notes_and_they_come_back() = test {
        val tomo = tomo()
        tomo.groove.openSteps(GroovePart.DRUMS)
        tomo.groove.tapSquare(0, 0.0, .25)
        tomo.groove.close()
        tomo.recordLoop(0)
        assertEquals(LoopState.PLAYING, tomo.tape.loops[0].state)
        assertTrue(tomo.now(GroovePart.DRUMS).hasNotes)
        tomo.groove.choose(GroovePart.DRUMS)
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
        tomo.groove.openSteps(GroovePart.LEAD)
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
        val tomo = tomo()
        tomo.groove.openSteps(GroovePart.DRUMS)
        tomo.groove.tapSquare(0, 0.0, .25)
        tomo.model.jams.mix(1)
        testScheduler.advanceTimeBy(5_000)
        assertTrue(tomo.justMade()!!.maxOf { abs(it.toInt()) } > 2_000)
    }

    @Test
    fun a_faster_tempo_needs_no_question_when_there_are_only_notes() = test {
        val tomo = tomo()
        tomo.groove.openSteps(GroovePart.DRUMS)
        tomo.groove.tapSquare(0, 0.0, .25)
        tomo.model.setBpm(120)
        assertEquals(120, tomo.model.ui.value.bpm)
    }

    @Test
    fun notes_can_be_changed_by_hand() = test {
        val tomo = tomo()
        tomo.groove.openSteps(GroovePart.BASS)
        tomo.groove.drawNote(4, 1.0, .75)
        val at = tomo.now(GroovePart.BASS).timing.notes.single().at
        tomo.groove.pick(at)
        // All of one slide is one step back.
        for (volume in listOf(.5f, .7f, 120 / 127f)) tomo.groove.setPickedVolume(volume)
        tomo.groove.volumeIsSet()
        tomo.groove.longer(2.0)
        tomo.groove.move(at, 2.13)
        val note = tomo.now(GroovePart.BASS).timing.notes.single()
        assertEquals(listOf(2.13, 1.5, 120.0), listOf(note.beat, note.note.beats, note.note.velocity.toDouble()))
        repeat(2) { tomo.groove.undo() }
        assertEquals(1.0, tomo.now(GroovePart.BASS).timing.notes.single().beat)
        assertEquals(120, tomo.now(GroovePart.BASS).timing.notes.single().note.velocity)
        tomo.groove.undo()
        assertEquals(100, tomo.now(GroovePart.BASS).timing.notes.single().note.velocity)
        tomo.groove.undo()
        assertFalse(tomo.now(GroovePart.BASS).hasNotes)
    }

    /** What a build without Quantize saved is heard as it was, says so, and is saved as it was. */
    @Test
    fun a_song_from_before_quantize_sounds_the_same_and_stays_the_same() = test {
        val loose = listOf(.06, .56, 1.1, 2.3)
        fun song(feel: Feel, tapped: Boolean = false) = GrooveDoc(parts = GroovePart.entries.take(4).map { part ->
            if (part != GroovePart.BASS) PartDoc(part) else PartDoc(part, sound = PartSound.ROUND_BASS.name, patterns = List(4) { GroovePattern(takes = listOf(GrooveTake(loose.map { beat -> GrooveNote(beat, .3, place = KeyPlace(0)) }, feel, tapped))) })
        })
        val shown = mapOf(Feel.AS_PLAYED to Quantize(), Feel.A_LITTLE_TIGHTER to Quantize(QuantizeTo.AUTO, strength = 50), Feel.TIGHT to Quantize(QuantizeTo.AUTO), Feel.SWUNG to Quantize(QuantizeTo.AUTO))
        for ((feel, quantize) in shown) {
            val tomo = tomo()
            val doc = song(feel)
            tomo.groove.load(doc)
            val bass = tomo.now(GroovePart.BASS)
            assertEquals(doc.parts[1].patterns[0].timing().notes.map { it.beat }, bass.timing.notes.map { it.beat })
            assertEquals(quantize, bass.quantized, "$feel")
            assertNull(bass.quantize)
            assertTrue(tomo.groove.describe()!!.parts.all { it.quantize == null })
            assertEquals(doc.parts[1].patterns, tomo.groove.describe()!!.parts[1].patterns)
        }
    }

    @Test
    fun quantize_is_for_the_whole_track_and_is_saved_with_it() = test {
        val tomo = tomo()
        tomo.groove.openSteps(GroovePart.BASS)
        tomo.groove.drawNote(4, 1.25, .25)
        tomo.groove.chooseLetter(1)
        tomo.groove.drawNote(4, 2.75, .25)
        val quarters = Quantize(QuantizeTo.QUARTER)
        tomo.groove.setQuantize(GroovePart.BASS, quarters)
        fun heard() = tomo.now(GroovePart.BASS).timing.notes.map { it.beat }
        assertEquals(listOf(1.0, 3.0), heard(), "it began as a copy of A")
        tomo.groove.chooseLetter(0)
        assertEquals(listOf(1.0), heard())
        tomo.groove.drawNote(4, 3.25, .25)
        assertEquals(listOf(1.0, 3.0), heard())
        // A copy has it too, and the track that it is a copy of keeps its own from then on.
        val copy = tomo.groove.copyTrack(GroovePart.BASS)!!
        tomo.groove.setQuantize(copy, Quantize(QuantizeTo.OFF))
        assertEquals(listOf(1.25, 3.25), tomo.now(copy).timing.notes.map { it.beat })
        assertEquals(listOf(1.0, 3.0), heard())
        val doc = tomo.groove.describe()!!
        assertEquals(quarters, doc.parts.single { it.part == GroovePart.BASS }.quantize)
        tomo.groove.load(null)
        assertNull(tomo.now(GroovePart.BASS).quantize)
        tomo.groove.load(doc)
        assertEquals(listOf(1.0, 3.0), heard())
        // It is no step: undo takes the note.
        tomo.groove.choose(GroovePart.BASS)
        tomo.groove.setQuantize(GroovePart.BASS, Quantize(QuantizeTo.OFF))
        assertEquals(listOf(1.25, 3.25), heard())
    }

    /** Swing alone does not pull what he played onto the beat. */
    @Test
    fun swing_leaves_quantize_as_it_is() = test {
        val tomo = tomo()
        tomo.groove.load(GrooveDoc(parts = listOf(PartDoc(GroovePart.BASS, patterns = listOf(GroovePattern(takes = listOf(GrooveTake(listOf(GrooveNote(1.1, .3, place = KeyPlace(0)))))))))))
        tomo.groove.letSwing(GroovePart.BASS, true)
        assertEquals(Quantize(), tomo.now(GroovePart.BASS).quantized)
        assertEquals(1.12, tomo.now(GroovePart.BASS).timing.notes.single().beat, 1e-9)
        tomo.groove.letSwing(GroovePart.BASS, false)
        assertEquals(1.1, tomo.now(GroovePart.BASS).timing.notes.single().beat, 1e-9)
    }

    /** The letter he sees may have nothing that he played. Then one of the others says how the track sits on the beat. */
    @Test
    fun swing_asks_another_letter_when_this_one_has_nothing_played() = test {
        val note = GrooveNote(1.1, .3, place = KeyPlace(0))
        for (here in listOf(GroovePattern(), GroovePattern(takes = listOf(GrooveTake(listOf(note.copy(beat = 2.0)), tapped = true))))) {
            val tomo = tomo()
            tomo.groove.load(GrooveDoc(parts = listOf(PartDoc(GroovePart.BASS, patterns = listOf(here, GroovePattern(takes = listOf(GrooveTake(listOf(note), Feel.TIGHT))))))))
            tomo.groove.letSwing(GroovePart.BASS, true)
            tomo.groove.letSwing(GroovePart.BASS, false)
            assertEquals(Quantize(QuantizeTo.AUTO), tomo.now(GroovePart.BASS).quantize)
            tomo.groove.chooseLetter(1)
            assertEquals(1.0, tomo.now(GroovePart.BASS).timing.notes.single().beat, 1e-9)
        }
    }

    /** With a size, two squares can lead to the same place. One note is there then, never one that hides another. */
    @Test
    fun two_taps_near_the_same_quarter_are_one_note() = test {
        for (strength in listOf(100, 80)) {
            val tomo = tomo()
            fun notes(part: GroovePart) = tomo.now(part).timing.notes
            for (part in listOf(GroovePart.DRUMS, GroovePart.BASS, GroovePart.RHYTHM)) {
                tomo.groove.openSteps(part)
                tomo.groove.setQuantize(part, Quantize(QuantizeTo.QUARTER, strength = strength))
                for (beat in listOf(1.0, 1.25, .75, 3.0)) tomo.groove.tapSquare(0, beat, .25)
                assertEquals(listOf(.75, 3.0), notes(part).map { it.note.beat }, "$part: the last of the three")
                // One step back for a tap, whatever made way.
                tomo.groove.undo(); tomo.groove.undo()
                assertEquals(listOf(1.25), notes(part).map { it.note.beat })
                // Around the end of the bar too, and a note that he drags there takes the place.
                tomo.groove.tapSquare(0, 0.0, .25)
                tomo.groove.tapSquare(0, 3.75, .25)
                assertEquals(setOf(1.25, 3.75), notes(part).map { it.note.beat }.toSet())
                tomo.groove.move(notes(part).single { it.note.beat == 3.75 }.at, .9)
                assertEquals(listOf(.9), notes(part).map { it.note.beat })
            }
            // Two different drums stay together.
            tomo.groove.openSteps(GroovePart.DRUMS)
            tomo.groove.tapSquare(1, 1.25, .25)
            assertEquals(2, notes(GroovePart.DRUMS).size)
        }
    }

    /** Half the way leaves room for both, so both are there to see and to hear. */
    @Test
    fun what_quantize_leaves_apart_stays_two_notes() = test {
        for (quantize in listOf(Quantize(QuantizeTo.QUARTER, strength = 50), Quantize(QuantizeTo.OFF), Quantize(QuantizeTo.AUTO))) {
            val tomo = tomo()
            tomo.groove.openSteps(GroovePart.DRUMS)
            tomo.groove.setQuantize(GroovePart.DRUMS, quantize)
            tomo.groove.tapSquare(0, 1.0, .25)
            tomo.groove.tapSquare(0, 1.25, .25)
            assertEquals(2, tomo.now(GroovePart.DRUMS).count)
            tomo.groove.move(tomo.now(GroovePart.DRUMS).timing.notes.single { it.note.beat == 1.25 }.at, 2.4)
            val heard = tomo.beats(GroovePart.DRUMS)
            assertEquals(if (quantize.strength == 50) 2.2 else 2.4, heard.last(), 1e-9)
        }
    }

    @Test
    fun defaults_are_round_bass_and_whistle_lead() = test {
        val tomo = tomo()
        assertEquals(PartSound.ROUND_BASS, tomo.now(GroovePart.BASS).sound)
        assertEquals("Round bass", tomo.now(GroovePart.BASS).sound.title)
        assertEquals(PartSound.WHISTLE, tomo.now(GroovePart.LEAD).sound)
        assertEquals("Whistle", tomo.now(GroovePart.LEAD).sound.title)
    }

    @Test
    fun fm1_part_routes_to_melodee_falls_back_unplugged_and_stays_phone_on_fomni() = test {
        val tomo = tomo()
        tomo.link.plugIn(com.emilioeh.tomo.profiles.Profiles.of(com.emilioeh.tomo.contracts.FirmwareId.MELODEE))
        tomo.groove.openSteps(GroovePart.BASS)
        tomo.groove.tapSquare(0, 0.0, .5)
        tomo.groove.setPlayer(GroovePart.BASS, com.emilioeh.tomo.contracts.PartPlayer.FM1)
        assertTrue(tomo.groove.isOnFm1(GroovePart.BASS))
        tomo.groove.playOrPause()
        tomo.run(.2)
        assertTrue(tomo.link.partNotes.any { it.part == GroovePart.BASS && it.velocity > 0 }, "notes scheduled on Melodee Ch 2")
        assertTrue(tomo.link.partVolumes.any { it.first == GroovePart.BASS }, "CC 7 volume synced")
        assertTrue(tomo.loudest() < .02f, "phone bass stays muted while FM-1 plays it")

        val silencesBefore = tomo.link.partSilences
        tomo.groove.playOrPause()
        tomo.run(.1)
        assertTrue(tomo.link.partSilences > silencesBefore, "pause silences FM-1 parts")

        // Unplugging falls back to the phone immediately.
        tomo.link.unplug()
        assertFalse(tomo.groove.isOnFm1(GroovePart.BASS))
        tomo.groove.playOrPause()
        tomo.run(.25)
        assertTrue(tomo.loudest() > .02f, "phone bass takes over while unplugged: ${tomo.loudest()}")

        // FoMni-1 has no separate parts, so phone keeps playing it.
        tomo.link.plugIn(com.emilioeh.tomo.profiles.Profiles.of(com.emilioeh.tomo.contracts.FirmwareId.FOMNI))
        assertFalse(tomo.groove.isOnFm1(GroovePart.BASS))

        // Re-plugging Melodee hands Bass back to the FM-1.
        tomo.link.plugIn(com.emilioeh.tomo.profiles.Profiles.of(com.emilioeh.tomo.contracts.FirmwareId.MELODEE))
        assertTrue(tomo.groove.isOnFm1(GroovePart.BASS))
    }

    @Test
    fun a_note_that_still_sounds_ends_when_the_fm1_takes_over() = test {
        val tomo = tomo()
        tomo.link.plugIn(com.emilioeh.tomo.profiles.Profiles.of(com.emilioeh.tomo.contracts.FirmwareId.MELODEE))
        tomo.groove.choose(GroovePart.LEAD)
        tomo.groove.padDown(1, 0, tomo.phone.nanos)
        tomo.run(.3)
        assertTrue(tomo.loudest() > .02f, "the whistle sounds: ${tomo.loudest()}")
        tomo.groove.setPlayer(GroovePart.LEAD, com.emilioeh.tomo.contracts.PartPlayer.FM1)
        tomo.run(1.0)
        assertTrue(tomo.loudest() < .002f, "and stops: ${tomo.loudest()}")

        // The other way round, with a note he only tapped to hear it.
        tomo.groove.pickLane(2)
        tomo.groove.setPlayer(GroovePart.LEAD, com.emilioeh.tomo.contracts.PartPlayer.PHONE)
        val last = tomo.link.partNotes.last { it.part == GroovePart.LEAD }
        assertEquals(0, last.velocity, "no key stays down on the FM-1")
    }

    @Test
    fun melodee_four_channel_keys_record_live_including_off_scale_notes() = test {
        val tomo = tomo()
        tomo.link.plugIn(com.emilioeh.tomo.profiles.Profiles.of(com.emilioeh.tomo.contracts.FirmwareId.MELODEE))
        tomo.groove.choose(GroovePart.BASS)
        tomo.model.setMetronome(true)
        tomo.groove.record(tomo.phone.nanos)
        while (tomo.hears < 0.5) tomo.run(.02)
        // Channel 2 is Melodee Bass; MIDI 37 is C#2 (half-step above C2 in C major).
        tomo.link.pressKey(2, 37, 104, tomo.phone.nanos)
        tomo.run(.25)
        tomo.link.pressKey(2, 37, 0, tomo.phone.nanos)
        tomo.groove.record(tomo.phone.nanos)
        val note = tomo.now(GroovePart.BASS).timing.notes.single().note
        assertEquals(true, note.place?.halfUp, "off-scale key kept with halfUp = true")
        assertEquals(104, note.velocity)
        assertTrue(note.beat in 0.4..0.7, "captured beat=${note.beat}")
    }

    @Test
    fun try_an_idea_cycles_in_key_and_one_undo_restores() = test {
        val tomo = tomo()
        tomo.model.play.setKey(Key(9, Scale.MINOR))
        tomo.groove.openSteps(GroovePart.RHYTHM)
        tomo.groove.tryIdea()
        val first = tomo.now(GroovePart.RHYTHM).book.now
        assertTrue(first.takes.single().tapped)
        assertTrue(first.takes.single().notes.isNotEmpty())
        tomo.groove.tryIdea()
        val second = tomo.now(GroovePart.RHYTHM).book.now
        assertTrue(first != second, "second tap loads the next curated idea")
        tomo.groove.undo()
        assertFalse(tomo.now(GroovePart.RHYTHM).hasNotes, "single undo returns past cycled ideas")
    }

    @Test
    fun letters_copy_swap_at_bar_one_share_loops_and_save() = test {
        val store = InMemorySessionStore()
        val tomo = tomo(store)
        tomo.groove.openSteps(GroovePart.DRUMS)
        tomo.groove.tapSquare(0, 0.0, .25) // kick on A beat 1
        tomo.groove.close()
        tomo.recordLoop(1) // recorded loop on Bass stays shared across A-D
        tomo.groove.playOrPause()
        tomo.run(.1)

        // Tapping unvisited B while stopped copies A immediately.
        tomo.groove.chooseLetter(1)
        assertEquals(1, tomo.groove.state.value.letter)
        assertEquals(listOf(0.0), tomo.beats(GroovePart.DRUMS))
        tomo.groove.openSteps(GroovePart.DRUMS)
        tomo.groove.tapSquare(1, 2.0, .25) // snare on B beat 3
        tomo.groove.close()
        assertEquals(listOf(0.0, 2.0), tomo.beats(GroovePart.DRUMS))

        // Return to A while playing, then queue B for next Bar 1.
        tomo.groove.chooseLetter(0)
        assertEquals(listOf(0.0), tomo.beats(GroovePart.DRUMS))
        tomo.groove.setPlayer(GroovePart.DRUMS, com.emilioeh.tomo.contracts.PartPlayer.FM1)
        tomo.groove.playOrPause()
        tomo.run(.2)
        tomo.groove.chooseLetter(1)
        assertEquals(0, tomo.groove.state.value.letter, "stays on A until Bar 1")
        assertEquals(1, tomo.groove.state.value.queuedLetter)
        val waitBeats = tomo.tape.loopBars * 4.0 + 0.5
        tomo.run(waitBeats * tomo.beat)
        assertEquals(1, tomo.groove.state.value.letter, "swapped to B at Bar 1")
        assertNull(tomo.groove.state.value.queuedLetter)
        assertEquals(listOf(0.0, 2.0), tomo.beats(GroovePart.DRUMS))
        assertEquals(LoopState.PLAYING, tomo.tape.loops[1].state, "recorded loop stays shared across A-D")

        // Save and reopen restores active letter, all 4 banks, and PartPlayer.
        tomo.model.jams.save("ABCD Jam")
        testScheduler.advanceTimeBy(1_000)
        val id = store.sessions.first().single().id
        val next = tomo(store)
        next.model.jams.open(id)
        next.run(.2)
        assertEquals(1, next.groove.state.value.letter)
        assertEquals(com.emilioeh.tomo.contracts.PartPlayer.FM1, next.now(GroovePart.DRUMS).player)
        assertEquals(listOf(0.0, 2.0), next.beats(GroovePart.DRUMS))
        next.groove.chooseLetter(0)
        assertEquals(listOf(0.0), next.beats(GroovePart.DRUMS))
    }

    @Test
    fun old_pre_groove_jam_opens_into_drums_bass_rhythm_lead() = test {
        val store = InMemorySessionStore()
        val tone = com.emilioeh.tomo.fakes.TonePcmSource(220.0, 2, 96_000)
        val oldDoc = com.emilioeh.tomo.contracts.SessionDoc(
            schemaVersion = 1,
            id = "old-jam",
            name = "Old Tape Jam",
            savedAtEpochMs = 1_000L,
            bpm = 120.0,
            loopBars = 1,
            tracks = List(4) { i -> com.emilioeh.tomo.contracts.TrackDoc(i, "track-${i + 1}", 1, 120.0, .8f, false) },
            samples = emptyList(),
            fx = emptyMap(),
            groove = null,
        )
        store.save(oldDoc, (0..3).associate { "track-${it + 1}" to tone })
        val tomo = tomo(store)
        tomo.model.jams.open("old-jam")
        tomo.run(.2)
        assertTrue(tomo.tape.loops.take(4).all { it.bars == 1 }, "all four old loops restored into Drums/Bass/Rhythm/Lead")
        assertFalse(tomo.groove.state.value.hasAnyNotes)
    }

    @Test
    fun share_mix_falls_back_to_phone_when_fm1_audio_absent_and_bounces_when_heard() = test {
        var loudest = 0
        val tomo = tomo()
        tomo.link.plugIn(com.emilioeh.tomo.profiles.Profiles.of(com.emilioeh.tomo.contracts.FirmwareId.MELODEE))
        tomo.groove.openSteps(GroovePart.DRUMS)
        tomo.groove.tapSquare(0, 0.0, .25)
        tomo.groove.setPlayer(GroovePart.DRUMS, com.emilioeh.tomo.contracts.PartPlayer.FM1)

        // Case 1: FM-1 USB audio is NOT arriving -> phone fallback sounds stand in with a plain note.
        tomo.model.jams.mix(1)
        testScheduler.advanceTimeBy(5_000)
        loudest = tomo.justMade()!!.maxOf { abs(it.toInt()) }
        assertTrue(loudest > 1_000, "fallback mix has sound: $loudest")
        assertTrue(tomo.model.jams.state.value.message?.contains("FM-1's sound was not coming in") == true)

        // Case 2: FM-1 USB audio IS arriving -> engine bounces one pass into the mix.
        loudest = 0
        val engine = tomo.phone.engine
        fun sine(frames: Int) = ShortArray(frames * 2) { (8_000 * kotlin.math.sin(2 * kotlin.math.PI * 440.0 * (it / 2) / 48_000.0)).toInt().toShort() }
        val prime = sine(512)
        val step = sine(2_304)
        engine.fm1Input.open(48_000, 2)
        repeat(8) { engine.fm1Input.write(prime, 512, tomo.phone.nanos - 10_000_000L) }
        tomo.run(.01)
        assertTrue(tomo.phone.now.fm1Heard, "FM-1 input is heard")
        tomo.model.tape.setBars(2)
        tomo.model.jams.mix(1)
        // Drive the fake audio engine 1:1 with virtual time while the coroutine polls fm1BounceProgress().
        val totalSeconds = 2 * 4 * 60.0 / tomo.model.ui.value.bpm + 4.0
        var elapsed = 0.0
        while (tomo.model.jams.state.value.mixing != null && elapsed < totalSeconds) {
            engine.fm1Input.write(step, 2_304, tomo.phone.nanos - 10_000_000L)
            tomo.run(.05)
            testScheduler.advanceTimeBy(48)
            elapsed += .048
        }
        testScheduler.advanceTimeBy(5_000)
        loudest = tomo.justMade()!!.maxOf { abs(it.toInt()) }
        assertTrue(loudest > 2_000, "bounced FM-1 audio is in the mix: $loudest")
        assertNull(tomo.model.jams.state.value.message)
    }

    // ---- the same pads and strings for Bass, Rhythm and Lead

    private fun Rig.take(part: GroovePart, bars: Double = 1.0, play: () -> Unit): List<com.emilioeh.tomo.contracts.GrooveNote> {
        groove.choose(part)
        model.setMetronome(true)
        groove.record(phone.nanos)
        while (hears < .1) run(.02)
        play()
        while (hears < bars * 4 - .2) run(.05)
        groove.record(phone.nanos)
        return now(part).timing.notes.sortedBy { it.beat }.map { it.note }
    }

    @Test
    fun a_chord_pad_is_a_chord_on_lead_and_its_lowest_note_on_bass() = test {
        for (part in listOf(GroovePart.BASS, GroovePart.LEAD)) {
            val tomo = tomo()
            assertEquals(listOf("F", "C", "G", "Bb", "Dm", "Am"), tomo.groove.also { it.choose(part) }.pads().map { it.label }.take(6))
            val note = tomo.take(part) {
                tomo.groove.padDown(1, 5, tomo.phone.nanos)
                tomo.run(.4)
                assertTrue(tomo.loudest() > .02f, "$part sounds: ${tomo.loudest()}")
                tomo.groove.padUp(1, tomo.phone.nanos)
            }.single()
            assertEquals(if (part == GroovePart.BASS) null else com.emilioeh.tomo.contracts.ChordQuality.MINOR, note.chord)
            assertEquals(9, Key(0, Scale.MAJOR).jam.note(note.place!!).mod(12), "an A")
            assertEquals(com.emilioeh.tomo.contracts.Chord(9, com.emilioeh.tomo.contracts.ChordQuality.MINOR), tomo.groove.also { it.setHold(true); it.padDown(1, 5, tomo.phone.nanos) }.stringChord(null))
        }
    }

    @Test
    fun strings_have_the_chord_or_every_note_of_the_key() = test {
        val c = com.emilioeh.tomo.contracts.Chord(0, com.emilioeh.tomo.contracts.ChordQuality.MAJOR)
        for (part in GroovePart.entries.drop(1)) {
            val chord = List(part.stringCount) { c.string(part, it) }
            assertTrue(chord.all { it.mod(12) in listOf(0, 4, 7) } && chord.zipWithNext().all { (a, b) -> a < b }, "$part $chord")
            val all = List(part.stringCount) { Key(9, Scale.MINOR).string(part, it) }
            assertEquals(9, all[0].mod(12))
            assertEquals(listOf(9, 11, 0, 2, 4, 5, 7, 9), all.take(8).map { it.mod(12) })
        }
    }

    @Test
    fun a_melody_on_all_strings_lasts_as_long_as_the_finger() = test {
        val tomo = tomo()
        tomo.groove.choose(GroovePart.LEAD)
        tomo.groove.setAllNotes(true)
        val notes = tomo.take(GroovePart.LEAD) {
            tomo.groove.strum(1, 0, tomo.phone.nanos)
            tomo.run(tomo.beat)
            tomo.groove.stringUp(1, tomo.phone.nanos)
            tomo.run(.1)
            tomo.groove.strum(1, 2, tomo.phone.nanos)
            tomo.run(tomo.beat / 4)
            tomo.groove.strum(1, 3, tomo.phone.nanos) // slides on
            tomo.run(tomo.beat / 4)
            tomo.groove.stringUp(1, tomo.phone.nanos)
        }
        assertEquals(listOf(0, 4, 5), notes.map { Key(0, Scale.MAJOR).jam.note(it.place!!).mod(12) })
        assertTrue(notes[0].beats in .9..1.1 && notes[1].beats in .2..(.32) && notes[2].beats in .2..(.32), "${notes.map { it.beats }}")
        tomo.groove.playOrPause()
        tomo.run(2.0)
        assertTrue(tomo.loudest() < .002f, "nothing hangs: ${tomo.loudest()}")
    }

    @Test
    fun a_switch_or_another_part_lets_go_of_a_held_string() = test {
        for (stop in listOf<(Rig) -> Unit>({ it.groove.setAllNotes(false) }, { it.groove.choose(GroovePart.BASS) }, { it.model.allQuiet() })) {
            val tomo = tomo()
            tomo.groove.choose(GroovePart.LEAD)
            tomo.groove.setAllNotes(true)
            tomo.groove.strum(1, 4, tomo.phone.nanos)
            tomo.run(.3)
            assertTrue(tomo.loudest() > .02f)
            stop(tomo)
            tomo.run(2.0)
            assertTrue(tomo.loudest() < .002f, "${tomo.loudest()}")
        }
    }

    @Test
    fun hold_goes_on_until_the_next_chord_on_bass_too() = test {
        val tomo = tomo()
        tomo.groove.setHold(true)
        val notes = tomo.take(GroovePart.BASS) {
            tomo.groove.padDown(1, 0, tomo.phone.nanos)
            tomo.run(.05)
            tomo.groove.padUp(1, tomo.phone.nanos)
            tomo.run(tomo.beat)
            assertEquals(setOf(0), tomo.groove.state.value.down)
            tomo.groove.padDown(1, 4, tomo.phone.nanos)
            tomo.run(.05)
            tomo.groove.padUp(1, tomo.phone.nanos)
            tomo.run(tomo.beat / 2)
            tomo.groove.setHold(false)
        }
        assertEquals(2, notes.size)
        assertTrue(notes[0].beats > .9 && notes[1].beats in .4..(.75), "${notes.map { it.beats }}")
    }

    @Test
    fun one_drum_is_heard_alone_until_he_leaves_it() = test {
        val tomo = tomo()
        val g = tomo.groove
        g.openSteps(GroovePart.DRUMS)
        g.tapSquare(0, 0.0, .25) // kick
        g.tapSquare(0, 2.0, .25)
        g.tapSquare(1, 1.0, .25) // snare
        val notes = g.state.value.of(GroovePart.DRUMS).book.now
        fun heard() = tomo.phone.posted.filterIsInstance<com.emilioeh.tomo.audio.groove.SetPartNotes>().last { it.part == GroovePart.DRUMS }.notes!!.size
        assertEquals(3, heard())
        g.soloDrum(GroovePart.DRUMS, com.emilioeh.tomo.contracts.DrumVoice.KICK)
        tomo.run(.1)
        assertEquals(2, heard())
        assertEquals(GroovePart.DRUMS.ordinal, tomo.tape.only, "and nothing else of the song")
        assertEquals(notes, g.state.value.of(GroovePart.DRUMS).book.now, "his notes stay")
        g.soloDrum(GroovePart.DRUMS, com.emilioeh.tomo.contracts.DrumVoice.SNARE)
        assertEquals(1, heard())
        g.soloDrum(GroovePart.DRUMS, null)
        tomo.run(.1)
        assertEquals(3, heard())
        assertEquals(com.emilioeh.tomo.audio.tape.EVERYTHING, tomo.tape.only)
    }

    // ---- what the loops play, to be seen

    @Test
    fun the_loop_lights_its_own_pads_and_marks_the_others() = test {
        val tomo = tomo()
        val g = tomo.groove
        g.openSteps(GroovePart.RHYTHM)
        g.tapSquare(5, 0.0, .25) // Am for the whole bar
        g.openSteps(GroovePart.BASS)
        g.tapSquare(0, 1.0, .25) // C
        g.openSteps(GroovePart.DRUMS)
        g.tapSquare(0, 0.0, .25)
        assertEquals(listOf(GroovePart.BASS), g.state.value.lines(GroovePart.BASS).map { it.part }, "only its own until he turns the others on")
        g.setMarks(true)
        val ui = g.state.value
        val pads = padsOf(GroovePart.BASS, ui.key, null) { null }
        fun lit(own: GroovePart, beat: Double) = ui.lines(own).flatMap { line -> line.at(beat).flatMap { one -> padsOf(own, ui.key, null) { null }.filter { one.lights(it, own, ui.key) }.map { line.part to it.label } } }
        assertEquals(8, pads.size)
        assertEquals(listOf(GroovePart.RHYTHM to "Am"), lit(GroovePart.BASS, .1))
        assertEquals(setOf(GroovePart.BASS to "C", GroovePart.RHYTHM to "Am"), lit(GroovePart.BASS, 1.1).toSet())
        assertEquals(setOf(GroovePart.BASS to "C", GroovePart.RHYTHM to "Am"), lit(GroovePart.LEAD, 5.1).toSet(), "a one bar loop goes round")
        assertEquals(listOf(GroovePart.DRUMS to "Kick"), lit(GroovePart.DRUMS, .1), "nothing of the others on the drums")
        assertEquals(emptyList(), lit(GroovePart.DRUMS, 2.0))
        g.setMarks(false)
        assertEquals(listOf(GroovePart.BASS), g.state.value.lines(GroovePart.BASS).map { it.part }, "the switch hides the others")
    }
}
