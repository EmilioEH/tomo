package com.emilioeh.tomo.play

import com.emilioeh.tomo.Rig
import com.emilioeh.tomo.contracts.Chord
import com.emilioeh.tomo.contracts.ChordQuality
import com.emilioeh.tomo.contracts.GroovePart
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest

@OptIn(ExperimentalCoroutinesApi::class)
class ProgressionsTest {
    private class All(val scope: TestScope) {
        val rig = Rig(scope.backgroundScope, UnconfinedTestDispatcher(scope.testScheduler))
        val model = rig.model
        val groove = model.groove
        val ui get() = groove.state.value
        val names get() = ui.progressionChords.joinToString(" ") { it.name }
        fun later() = scope.testScheduler.advanceTimeBy(5_000)
        fun tap(pad: Int) { groove.padDown(1, pad, rig.phone.nanos); groove.padUp(1, rig.phone.nanos) }
    }

    private fun test(body: suspend All.() -> Unit) = runTest(UnconfinedTestDispatcher()) { All(this).body() }

    @Test
    fun there_are_eight_different_ones_for_major_and_for_minor() {
        for (scale in Scale.entries) {
            val all = progressionsOf(scale)
            assertEquals(8, all.map { it.pads }.toSet().size)
            assertEquals(8, all.map { it.name }.toSet().size)
            assertTrue(all.all { one -> one.pads.size == PROGRESSION_CHORDS && one.pads.all { it in CHORD_PADS.indices } })
        }
    }

    @Test
    fun it_moves_with_the_key_and_minor_has_its_own() = test {
        groove.setProgression(progressionsOf(Scale.MAJOR)[0].pads)
        assertEquals("C G Am F", names)
        model.play.setKey(Key(2, Scale.MAJOR))
        assertEquals("D A Bm G", names)
        model.play.setKey(Key(9, Scale.MINOR))
        assertEquals("Am F C G", names)
        assertEquals("Brooding", progressionName(ui.progression, Scale.MINOR))
        groove.setProgression(listOf(1, 1, 4, 4))
        model.play.setKey(Key(0, Scale.MAJOR))
        assertEquals("C C Dm Dm", names, "his own stays on its pads")
        assertEquals("Your own", progressionName(ui.progression, Scale.MAJOR))
    }

    @Test
    fun each_chord_has_a_bar_and_a_short_loop_still_has_all_four() {
        assertEquals(listOf(0, 0, 1, 2, 3, 0), listOf(0.0, 3.9, 4.0, 8.0, 15.9, 16.0).map { chordOnBeat(it, 4) })
        assertEquals(listOf(0, 1, 3, 0), listOf(0.0, 4.0, 28.0, 32.0).map { chordOnBeat(it, 8) })
        assertEquals(listOf(0, 1, 2, 3, 0), listOf(0.0, 2.0, 4.0, 7.9, 8.0).map { chordOnBeat(it, 2) })
        assertEquals(0, chordOnBeat(-1.0, 4), "before the first beat")
    }

    @Test
    fun with_nothing_playing_the_lights_go_along_with_his_fingers() = test {
        groove.choose(GroovePart.RHYTHM)
        groove.setProgression(listOf(1, 2, 5, 0))
        tap(1)
        assertEquals(0, ui.progressionAt)
        tap(4)
        assertEquals(0, ui.progressionAt, "another chord moves nothing")
        for ((pad, at) in listOf(2 to 1, 5 to 2, 0 to 3, 1 to 0)) {
            tap(pad)
            assertEquals(at, ui.progressionAt)
        }
    }

    /** They only light up. The strings follow them, for a hand that only strums. */
    @Test
    fun it_plays_nothing_by_itself_and_the_strings_follow_it() = test {
        groove.setProgression(listOf(1, 2, 5, 0))
        groove.choose(GroovePart.RHYTHM)
        assertEquals(Chord(0, ChordQuality.MAJOR), groove.stringChord(null))
        assertEquals(Chord(9, ChordQuality.MINOR), groove.stringChord(8.0))
        assertTrue(!ui.hasAnyNotes)
        rig.phone.run(.3)
        assertTrue(rig.phone.heard.all { abs(it) < .001f })
        groove.hearProgression()
        rig.phone.run(.2)
        assertTrue(rig.phone.heard.any { abs(it) > .01f }, "a short taste when he picks one")
    }

    @Test
    fun it_is_saved_with_the_jam_and_an_older_jam_has_none() = test {
        model.play.setKey(Key(7, Scale.MAJOR))
        groove.setProgression(listOf(1, 2, 5, 4))
        model.jams.save("Four chords")
        later()
        val saved = model.jams.state.value.saved.single().id
        groove.setProgression(emptyList())
        model.play.setKey(Key(0, Scale.MAJOR))
        model.jams.save("None", asNew = true)
        later()
        model.jams.open(saved)
        later()
        assertEquals("G D Em Am", names)
        model.jams.open(model.jams.state.value.saved.first { it.id != saved }.id)
        later()
        assertTrue(ui.progression.isEmpty())
    }
}
