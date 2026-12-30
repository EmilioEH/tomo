package com.emilioeh.tomo.audio.groove

import com.emilioeh.tomo.audio.peak
import com.emilioeh.tomo.audio.rmsDb
import com.emilioeh.tomo.audio.tape.Desk
import com.emilioeh.tomo.audio.tape.SetTapeStop
import com.emilioeh.tomo.audio.tape.StartJam
import com.emilioeh.tomo.contracts.ChordQuality
import com.emilioeh.tomo.contracts.DrumVoice
import com.emilioeh.tomo.contracts.GrooveNote
import com.emilioeh.tomo.contracts.GroovePart
import com.emilioeh.tomo.contracts.KeyPlace
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class LiveTakeTest {
    private val kick = GrooveNote(0.0, .1, drum = DrumVoice.KICK)
    private fun low(step: Int = 0) = GrooveNote(0.0, 0.0, place = KeyPlace(step, -2))
    private fun drums(vararg beats: Double, bars: Int = 4, empty: Boolean = true, from: Double = 0.0) =
        LiveTake(GroovePart.DRUMS, bars, empty, from).apply { beats.forEach { down(1, kick, it) } }

    private fun assertBeats(expected: List<Double>, notes: List<GrooveNote>) =
        assertTrue(expected.size == notes.size && expected.zip(notes).all { (a, b) -> abs(a - b.beat) < 1e-9 }, "expected $expected, got ${notes.map { it.beat }}")

    @Test
    fun an_empty_part_becomes_as_long_as_he_played() {
        for ((stop, bars) in listOf(3.6 to 1, 4.0 to 1, 4.5 to 1, 5.2 to 2, 8.3 to 2, 9.0 to 4, 16.2 to 4, 40.0 to 4)) assertEquals(bars, drums(0.01, 1.5, 2.98).finish(stop).first, "stopped at $stop")
        assertEquals(2, drums(0.0, 4.9).finish(4.95).first, "a note in the second bar counts")
        assertEquals(2, drums(0.0, bars = 2).finish(13.0).first, "never longer than the jam")
        assertEquals(1, drums(0.0, 3.5, 3.77).finish(4.1).first, "a last note late in the bar belongs to that bar")
    }

    @Test
    fun a_last_note_on_the_next_bar_is_the_first_one_again() {
        for (landing in listOf(3.95, 4.0, 4.09)) {
            val (bars, notes) = drums(0.02, 1.0, landing).finish(4.3)
            assertEquals(1, bars)
            assertBeats(listOf(0.02, 1.0), notes)
        }
        assertBeats(listOf(0.02, 3.875), drums(0.02, 3.875).finish(4.2).second)
        assertBeats(listOf(0.02, .4), drums(0.02, 4.4).finish(4.5).second)
    }

    @Test
    fun it_loops_from_the_bar_he_started_in() {
        // He came in at bar 4 of a jam that was going round and played two bars.
        val (bars, notes) = drums(12.013, 14.5, 17.291, from = 9.0).finish(20.1)
        assertEquals(2, bars)
        assertBeats(listOf(4.013, 6.5, 1.291), notes)
    }

    @Test
    fun a_note_just_before_the_first_beat_loops_there_and_the_count_in_stays_out() {
        val (bars, notes) = drums(-3.0, -1.2, -.02, 1.0).finish(4.0)
        assertEquals(1, bars)
        assertBeats(listOf(3.98, 1.0), notes)
    }

    @Test
    fun a_part_with_notes_keeps_its_length_and_every_round_adds_to_the_take() {
        val take = drums(.5, 4.25, 9.75, bars = 1, empty = false)
        assertBeats(listOf(.5, .25, 1.75), take.notes())
        assertEquals(1, take.finish(12.0).first)
    }

    @Test
    fun a_note_is_as_long_as_he_held_it_and_the_next_one_ends_it() {
        val take = LiveTake(GroovePart.BASS, 4, true, 0.0)
        take.down(1, low(0), .1)
        take.down(2, low(2), 1.1)
        take.up(1, 1.3) // it was over already
        take.up(2, 1.85)
        take.down(3, low(4), 3.0)
        val notes = take.finish(3.5).second
        assertEquals(listOf(1.0, .75, .5), notes.map { Math.round(it.beats * 1e6) / 1e6 })
        assertEquals(listOf(0, 2, 4), notes.map { it.place!!.step })
    }

    @Test
    fun strings_ring_over_the_chords_without_ending_them() {
        fun chord(step: Int) = GrooveNote(0.0, 0.0, place = KeyPlace(step), chord = ChordQuality.MAJOR)
        val take = LiveTake(GroovePart.RHYTHM, 4, true, 0.0)
        take.down(1, chord(0), 0.0)
        take.down(-5, GrooveNote(0.0, 1.0, place = KeyPlace(4)), .5)
        take.up(-5, .52)
        take.down(1, chord(3), 2.0)
        take.up(1, 3.0)
        val notes = take.finish(3.9).second.sortedBy { it.beat }
        assertEquals(listOf(0.0, .5, 2.0), notes.map { it.beat })
        assertTrue(notes[0].beats > 1.9, "the first chord goes on until the second: ${notes[0].beats}")
        assertEquals(null, notes[1].chord)
    }

    @Test
    fun a_jam_can_start_empty_with_a_bar_to_get_ready() {
        val desk = Desk()
        desk.post(StartJam(countIn = true))
        desk.run(24_000 * 4 - 2_000)
        assertTrue(desk.tape.playing && desk.engine.snapshot.clock.running)
        assertTrue(desk.left.peak(48_000, 60_000) > .02f, "he hears the count")
        desk.run(10_000)
        desk.post(StartJam(countIn = true)) // already on
        assertEquals(0.0, desk.tape.zeroBeat)
        assertEquals(0f, desk.left.peak(24_000 * 4 + 200, 24_000 * 4 + 8_000), "and then nothing, because it is empty")
    }

    @Test
    fun what_he_plays_by_hand_is_heard_with_the_sound_of_the_part_and_not_braked() {
        for (part in GroovePart.entries) {
            val desk = Desk()
            desk.post(StartJam(countIn = false), SetTapeStop(true))
            desk.run(48_000)
            val at = desk.frame.toInt()
            desk.post(PlayPart(part, if (part == GroovePart.DRUMS) 0 else 60, null, 100))
            desk.run(12_000)
            assertTrue(desk.left.rmsDb(at, at + 12_000) > -45, "$part")
            desk.post(PlayPart(part, if (part == GroovePart.DRUMS) 0 else 60, null, 0))
            desk.run(48_000)
            assertEquals(0f, desk.left.peak(at + 40_000, at + 60_000), "$part ends")
        }
    }
}
