package com.emilioeh.tomo.groove

import com.emilioeh.tomo.ui.Page
import com.emilioeh.tomo.Rig
import com.emilioeh.tomo.audio.groove.PlayPart
import com.emilioeh.tomo.audio.groove.octavesOf
import com.emilioeh.tomo.contracts.Feel
import com.emilioeh.tomo.contracts.FirmwareId
import com.emilioeh.tomo.contracts.GrooveNote
import com.emilioeh.tomo.contracts.GroovePart
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest

/** What he picks for a track, or for the jam, that changes how it is tapped or heard, and never a note. */
@OptIn(ExperimentalCoroutinesApi::class)
class StepsOctaveSwingTest {
    private class All(val scope: TestScope, firmware: FirmwareId? = null) {
        val rig = Rig(scope.backgroundScope, UnconfinedTestDispatcher(scope.testScheduler), firmware = firmware)
        val model = rig.model
        val groove = model.groove
        val ui get() = groove.state.value
        /** Plays on until he hears [beat]. */
        fun until(beat: Double) { repeat(2_000) { if ((groove.heardBeat() ?: -9.0) < beat) rig.run(.01) } }
        fun later() = scope.testScheduler.advanceTimeBy(5_000)
        fun notes(part: GroovePart): List<GrooveNote> = ui.of(part).book.now.takes.flatMap { it.notes }
        fun heard(part: GroovePart) = ui.of(part).timing.notes.map { it.beat }.sorted()
        /** Everything by hand: the pitches that went on, and those that are still on. */
        fun played(part: GroovePart) = rig.phone.posted.filterIsInstance<PlayPart>().filter { it.part == part }
        fun hanging(part: GroovePart): Set<Int> = played(part).fold(setOf()) { on, one -> if (one.velocity > 0) on + one.pitch else on - one.pitch }
        init { model.openPage(Page.ARRANGE) }
    }

    private fun test(firmware: FirmwareId? = null, body: suspend All.() -> Unit) = runTest(UnconfinedTestDispatcher()) { All(this, firmware).body() }
    private fun assertBeats(expected: List<Double>, actual: List<Double>) =
        assertTrue(expected.size == actual.size && expected.zip(actual).all { (a, b) -> abs(a - b) < 1e-9 }, "expected $expected, got $actual")

    @Test
    fun another_step_size_moves_no_note() = test {
        groove.openSteps(GroovePart.DRUMS)
        groove.tapSquare(0, .25, .25)
        groove.setSteps(StepSize.THIRTY_SECONDS)
        groove.tapSquare(0, 1.125, .125)
        groove.setSteps(StepSize.TRIPLETS)
        groove.tapSquare(0, 2 + 1 / 3.0, 1 / 3.0)
        groove.close()
        // And one that he plays, a little off.
        groove.record(rig.phone.nanos)
        until(3.25)
        groove.padDown(1, 0, rig.phone.nanos)
        rig.run(.05)
        groove.padUp(1, rig.phone.nanos)
        groove.record(rig.phone.nanos)
        val notes = notes(GroovePart.DRUMS)
        val beats = heard(GroovePart.DRUMS)
        assertEquals(4, notes.size)
        for (size in StepSize.entries) {
            groove.setSteps(size)
            assertEquals(size, ui.of(GroovePart.DRUMS).steps)
            assertEquals(notes, notes(GroovePart.DRUMS))
            assertEquals(beats, heard(GroovePart.DRUMS))
            val bar = StepBar.of(GroovePart.DRUMS, ui)
            assertEquals(4, bar.notes.size, "all of them are drawn on $size")
            assertEquals(List(4) { size.squares }, bar.squares)
        }
        // The other tracks have their own.
        assertEquals(StepSize.SIXTEENTHS, ui.of(GroovePart.BASS).steps)
    }

    @Test
    fun a_note_between_two_big_squares_is_there_and_comes_out() = test {
        groove.openSteps(GroovePart.BASS)
        groove.tapSquare(0, .75, .25)
        groove.tapSquare(0, 1.0, .25)
        groove.setSteps(StepSize.EIGHTHS)
        val bar = StepBar.of(GroovePart.BASS, ui)
        assertEquals(listOf(null, 0), bar.notes.map(bar::squareOf))
        groove.remove(bar.notes.first().at)
        assertEquals(listOf(1.0), heard(GroovePart.BASS))
        groove.undo()
        assertEquals(listOf(.75, 1.0), heard(GroovePart.BASS))
    }

    @Test
    fun one_beat_can_have_three_whatever_the_size() = test {
        groove.openSteps(GroovePart.DRUMS)
        groove.setSteps(StepSize.EIGHTHS)
        groove.setThrees(1, true)
        assertEquals(listOf(2, 3, 2, 2), StepBar.of(GroovePart.DRUMS, ui).squares)
        groove.setSteps(StepSize.THIRTY_SECONDS)
        assertEquals(listOf(8, 3, 8, 8), StepBar.of(GroovePart.DRUMS, ui).squares)
    }

    @Test
    fun an_octave_moves_what_he_hears_and_the_way_back_is_exact() = test {
        for (part in listOf(GroovePart.BASS, GroovePart.RHYTHM, GroovePart.LEAD)) {
            groove.openSteps(part)
            groove.tapSquare(2, 0.0, 1.0)
            groove.close()
            val notes = notes(part)
            fun byHand(): List<Int> {
                val from = played(part).size
                groove.padDown(1, 1, rig.phone.nanos)
                groove.padUp(1, rig.phone.nanos)
                groove.strum(2, 5, rig.phone.nanos)
                groove.stringUp(2, rig.phone.nanos)
                later()
                return played(part).drop(from).filter { it.velocity > 0 }.map { it.pitch }
            }
            val own = byHand()
            for (by in octavesOf(part)) {
                groove.setOctave(by)
                later()
                assertEquals(notes, notes(part))
                assertEquals(own.map { it + 12 * by }, byHand(), "$part $by")
                assertEquals(emptySet(), hanging(part), "$part $by")
            }
            groove.setOctave(0)
            later()
            assertEquals(own, byHand())
        }
        groove.choose(GroovePart.DRUMS)
        groove.setOctave(1)
        assertEquals(0, ui.of(GroovePart.DRUMS).octave)
    }

    @Test
    fun a_string_that_rings_while_the_octave_changes_still_ends() = test {
        groove.choose(GroovePart.LEAD)
        groove.strum(1, 4, rig.phone.nanos)
        groove.setOctave(1)
        later()
        assertEquals(emptySet(), hanging(GroovePart.LEAD))
        groove.setAllNotes(true)
        groove.strum(1, 4, rig.phone.nanos)
        groove.setOctave(-1)
        groove.stringUp(1, rig.phone.nanos)
        later()
        assertEquals(emptySet(), hanging(GroovePart.LEAD))
    }

    @Test
    fun a_track_an_octave_up_follows_the_chords_like_any_other() = test {
        groove.setProgression(listOf(1, 2, 5, 0))
        groove.openSteps(GroovePart.BASS)
        groove.tapSquare(0, 0.0, .25)
        groove.setFollows(true)
        fun places() = ui.heard(GroovePart.BASS).timing.notes.map { it.beat to it.note.place }
        val before = places()
        assertEquals(4, before.size)
        groove.setOctave(1)
        assertEquals(before, places())
    }

    @Test
    fun swing_moves_only_what_swings_and_no_note() = test {
        groove.openSteps(GroovePart.DRUMS)
        for (beat in listOf(0.0, .25, .5, 1 + 1 / 3.0)) groove.tapSquare(2, beat, .25)
        groove.openSteps(GroovePart.BASS)
        groove.tapSquare(0, .5, .25)
        val notes = notes(GroovePart.DRUMS)
        assertEquals(setOf(GroovePart.DRUMS, GroovePart.BASS), ui.withNotes)
        assertEquals(emptySet(), ui.swinging)
        groove.setSwing(.7)
        assertBeats(listOf(0.0, .25, .5, 4 / 3.0), heard(GroovePart.DRUMS))
        groove.letSwing(GroovePart.DRUMS, true)
        assertEquals(setOf(GroovePart.DRUMS), ui.swinging)
        assertBeats(listOf(0.0, .35, .7, 4 / 3.0), heard(GroovePart.DRUMS))
        assertBeats(listOf(.5), heard(GroovePart.BASS))
        groove.setSwing(.6)
        assertBeats(listOf(0.0, .3, .6, 4 / 3.0), heard(GroovePart.DRUMS))
        assertEquals(notes, notes(GroovePart.DRUMS))
        // On the squares they stay where he put them.
        val bar = StepBar.of(GroovePart.DRUMS, ui)
        assertBeats(listOf(0.0, .25, .5, 4 / 3.0), bar.notes.map { it.beat })
        assertBeats(listOf(0.0, .3, .6, 4 / 3.0), bar.notes.map { it.heard })
        groove.letSwing(GroovePart.DRUMS, false)
        assertBeats(listOf(0.0, .25, .5, 4 / 3.0), heard(GroovePart.DRUMS))
        groove.setSwing(9.0)
        assertEquals(.75, ui.swing)
        groove.setSwing(0.0)
        assertEquals(.5, ui.swing)
    }

    /** A track swings under every letter. */
    @Test
    fun letters_swing_together() = test {
        groove.openSteps(GroovePart.BASS)
        groove.tapSquare(0, .5, .25)
        groove.chooseLetter(1)
        groove.erase()
        groove.tapSquare(0, 1.5, .25)
        groove.letSwing(GroovePart.BASS, true)
        assertBeats(listOf(1.6), heard(GroovePart.BASS))
        groove.chooseLetter(0)
        assertBeats(listOf(.6), heard(GroovePart.BASS))
        groove.setSwing(.7)
        groove.chooseLetter(1)
        assertBeats(listOf(1.7), heard(GroovePart.BASS))
    }

    @Test
    fun all_three_are_saved_and_a_new_jam_has_none() = test {
        assertNull(groove.describe())
        groove.openSteps(GroovePart.BASS)
        groove.tapSquare(0, .5, .25)
        groove.setSteps(StepSize.TRIPLETS)
        groove.setOctave(-1)
        groove.letSwing(GroovePart.BASS, true)
        groove.setSwing(.68)
        val before = heard(GroovePart.BASS)
        model.jams.save("Three")
        later()
        model.jams.startNew()
        later()
        assertEquals(.6, ui.swing)
        assertTrue(ui.parts.all { it.steps == StepSize.SIXTEENTHS && it.octave == 0 })
        model.jams.open(model.jams.state.value.saved.single().id)
        later()
        val bass = ui.of(GroovePart.BASS)
        assertEquals(listOf<Any>(StepSize.TRIPLETS, -1, .68), listOf(bass.steps, bass.octave, ui.swing))
        assertEquals(setOf(GroovePart.BASS), ui.swinging)
        assertEquals(before, heard(GroovePart.BASS))
        assertEquals(Feel.SWUNG, bass.book.now.takes.single().feel)
    }

    /** Or the jam would be saved as newer than it is, and an older Tomo would not open it. */
    @Test
    fun a_track_that_he_takes_out_leaves_nothing_behind() = test {
        groove.openSteps(GroovePart.BASS)
        groove.tapSquare(0, .5, .25)
        val before = groove.describe()
        model.addTrack(GroovePart.LEAD)
        val added = groove.part
        groove.setOctave(1)
        groove.setSteps(StepSize.TRIPLETS)
        assertTrue(groove.describe()!!.parts.any { it.octave == 1 && it.squares == 3 })
        model.removeTrack(added)
        assertEquals(before, groove.describe())
        assertEquals(StepSize.SIXTEENTHS to 0, ui.of(added).let { it.steps to it.octave })
    }

    /** Its own keys already sound as they do there, so only what is kept of them has to fit. */
    @Test
    fun what_the_fm1_plays_is_heard_as_it_was_played() = test(FirmwareId.MELODEE) {
        groove.openSteps(GroovePart.DRUMS)
        groove.tapSquare(0, 0.0, .25)
        groove.close()
        groove.choose(GroovePart.BASS)
        groove.setPlayer(GroovePart.BASS, com.emilioeh.tomo.contracts.PartPlayer.FM1)
        groove.setOctave(1)
        val channel = ui.fm1Channels.getValue(GroovePart.BASS)
        groove.record(rig.phone.nanos)
        until(1.0)
        groove.onFm1Key(channel, 48, 100, rig.phone.nanos)
        rig.run(.2)
        groove.onFm1Key(channel, 48, 0, rig.phone.nanos)
        groove.record(rig.phone.nanos)
        val kept = notes(GroovePart.BASS).single()
        assertEquals(48, ui.key.jam.note(kept.place!!) + 12)
    }
}
