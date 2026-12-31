package com.emilioeh.tomo.play

import com.emilioeh.tomo.Rig
import com.emilioeh.tomo.contracts.Chord
import com.emilioeh.tomo.contracts.ChordQuality
import com.emilioeh.tomo.contracts.GroovePart
import com.emilioeh.tomo.groove.jam
import com.emilioeh.tomo.groove.shown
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

    // ---- tracks that follow

    private val All.bass: List<Pair<Double, String>> get() = ui.heard(GroovePart.BASS).timing.notes.sortedBy { it.beat }.map { it.beat to it.note }.map { (beat, note) -> beat to ui.key.nameOf(ui.key.jam.note(note.place!!)) }
    private val All.rhythm: List<Pair<Double, String>> get() = ui.heard(GroovePart.RHYTHM).timing.notes.sortedBy { it.beat }.map { it.beat to it.note }.map { (beat, note) -> beat to Chord(ui.key.jam.note(note.place!!).mod(12), note.chord!!).name }

    @Test
    fun a_bass_line_of_one_bar_goes_along_with_the_chords() = test {
        groove.setProgression(listOf(1, 2, 5, 0)) // C G Am F
        groove.openSteps(GroovePart.BASS)
        groove.tapSquare(0, 0.0, .25) // C
        groove.tapSquare(4, 2.0, .25) // G
        assertEquals(listOf(0.0 to "C", 2.0 to "G"), bass)
        groove.setFollows(true)
        assertEquals(listOf(0.0 to "C", 2.0 to "G", 4.0 to "G", 6.0 to "D", 8.0 to "A", 10.0 to "E", 12.0 to "F", 14.0 to "C"), bass)
        assertEquals(2, ui.shown(GroovePart.BASS).count, "what he put in stays")
        groove.setProgression(listOf(1, 3, 0, 1)) // C Bb F C
        assertEquals(listOf("C", "G", "A#", "F", "F", "C", "C", "G"), bass.map { it.second }, "Bb is not in the key, and fits all the same")
        groove.setFollows(false)
        assertEquals(2, bass.size)
    }

    @Test
    fun what_he_played_along_with_the_chords_stays_as_it_was() = test {
        groove.setProgression(listOf(1, 2, 5, 0))
        groove.openSteps(GroovePart.BASS)
        groove.setBars(4)
        for ((lane, beat) in listOf(0 to 0.0, 4 to 4.0, 5 to 8.0, 3 to 12.0)) groove.tapSquare(lane, beat, .25)
        val before = bass
        groove.setFollows(true)
        assertEquals(before, bass)
        groove.setProgression(listOf(5, 0, 1, 2)) // and with other chords it changes along: Am F C G
        assertEquals(listOf("A", "F", "C", "G"), bass.map { it.second })
        model.play.setKey(Key(2, Scale.MAJOR))
        assertEquals(listOf("B", "G", "D", "A"), bass.map { it.second })
    }

    @Test
    fun rhythm_without_chords_to_follow_keeps_only_its_beat_and_flavor() = test {
        groove.openSteps(GroovePart.RHYTHM)
        groove.tapSquare(1, 1.0, .25) // C
        groove.setProgression(listOf(1, 2, 5, 0))
        groove.setFollows(true)
        assertEquals(listOf(1.0 to "C", 5.0 to "G", 9.0 to "Am", 13.0 to "F"), rhythm)
    }

    /** In the third bar he hears Am, plays its lowest note, and that comes back there and over every other chord. */
    @Test
    fun a_take_in_a_later_round_fits_the_chord_he_heard() = test {
        groove.setProgression(listOf(1, 2, 5, 0))
        groove.setFollows(true)
        val chords = ui.chordsNow!!
        val a = com.emilioeh.tomo.contracts.GrooveNote(0.0, 1.0, place = ui.key.jam.place(57))
        val home = chords.moved(a, com.emilioeh.tomo.groove.Follow.standOf(chords.on(8.0), chords.key), chords.on(0.0))
        assertEquals("C", ui.key.nameOf(ui.key.jam.note(home.place!!)))
        assertEquals(a, chords.moved(home, 0, chords.on(8.0)), "and back is the very same note")
    }

    @Test
    fun a_flavor_is_held_for_one_chord_or_tapped_to_stay() = test {
        groove.choose(GroovePart.RHYTHM)
        val now = rig.phone.nanos
        fun names() = groove.pads().map { it.label }
        groove.flavorDown(Flavor.SUS, now)
        assertEquals("Csus", names()[1])
        groove.padDown(1, 1, now + 100_000_000)
        groove.padUp(1, now + 200_000_000)
        groove.flavorUp(Flavor.SUS, now + 250_000_000)
        assertEquals("C", names()[1], "it was only for that chord")
        groove.flavorDown(Flavor.NINTH, now)
        groove.flavorUp(Flavor.NINTH, now + 100_000_000)
        assertEquals("Am9", names()[5], "a tap leaves it on")
        groove.flavorDown(Flavor.SEVENTH, now)
        assertEquals("Am7", names()[5])
        groove.flavorUp(Flavor.SEVENTH, now + 900_000_000)
        assertEquals("Am9", names()[5], "and after holding another one it is back")
        groove.flavorDown(Flavor.NINTH, now)
        groove.flavorUp(Flavor.NINTH, now + 100_000_000)
        assertEquals("Am", names()[5])
    }

    @Test
    fun steps_tapped_over_other_chords_keep_the_ones_they_belong_to() = test {
        groove.openSteps(GroovePart.BASS)
        groove.setBars(4)
        groove.tapSquare(0, 0.0, .25) // C, with no chords yet
        groove.setProgression(listOf(1, 2, 5, 0)) // C G Am F
        groove.tapSquare(4, 4.0, .25) // G over G
        groove.tapSquare(5, 8.0, .25) // A over Am
        groove.setFollows(true)
        assertEquals(listOf(0.0 to "C", 4.0 to "G", 8.0 to "A"), bass, "over the same chords it is what he tapped")
        assertEquals(listOf(0, 8), ui.of(GroovePart.BASS).book.now.takes.map { it.on.size })
        groove.setProgression(listOf(5, 0, 1, 2)) // Am F C G
        groove.tapSquare(4, 12.0, .25) // G over G again
        assertEquals("G", bass.last().second)
        assertEquals(3, ui.of(GroovePart.BASS).book.now.takes.size)
    }

    @Test
    fun without_chords_nothing_follows_and_a_new_jam_starts_plain() = test {
        groove.setProgression(listOf(1, 2, 5, 0))
        groove.setFollows(true)
        groove.setProgression(emptyList())
        assertTrue(!ui.follows)
        groove.setFollows(true)
        assertTrue(!ui.follows, "there is nothing to follow")
        groove.setProgression(listOf(1, 2, 5, 0))
        assertTrue(!ui.follows)
        groove.setFollows(true)
        model.jams.startNew()
        later()
        assertTrue(!ui.follows)
        assertEquals(listOf(1, 2, 5, 0), ui.progression, "the chords stay")
    }

    @Test
    fun following_and_flavors_are_saved() = test {
        groove.setProgression(listOf(1, 2, 5, 0))
        groove.setFollows(true)
        groove.openSteps(GroovePart.BASS)
        groove.tapSquare(0, 0.0, .25)
        val before = bass
        model.jams.save("Follows")
        later()
        val id = model.jams.state.value.saved.single().id
        model.jams.startNew()
        later()
        groove.setFollows(false)
        model.jams.open(id)
        later()
        assertTrue(ui.follows)
        assertEquals(before, bass)
    }
}
