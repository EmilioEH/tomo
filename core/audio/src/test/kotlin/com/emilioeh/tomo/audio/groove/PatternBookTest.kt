package com.emilioeh.tomo.audio.groove

import com.emilioeh.tomo.contracts.DrumVoice
import com.emilioeh.tomo.contracts.Feel
import com.emilioeh.tomo.contracts.GrooveNote
import com.emilioeh.tomo.contracts.GroovePart
import com.emilioeh.tomo.contracts.GroovePattern
import com.emilioeh.tomo.contracts.GrooveTake
import com.emilioeh.tomo.contracts.KeyPlace
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PatternBookTest {
    private fun kick(beat: Double) = GrooveNote(beat, .25, drum = DrumVoice.KICK)
    private fun snare(beat: Double) = GrooveNote(beat, .25, drum = DrumVoice.SNARE)
    private fun bass(beat: Double, step: Int = 0) = GrooveNote(beat, .5, place = KeyPlace(step, -2))
    private val PatternBook.notes get() = now.takes.flatMap { it.notes }

    @Test
    fun any_row_of_changes_can_be_undone_exactly() {
        val random = Random(1)
        repeat(50) {
            var book = PatternBook(GroovePart.DRUMS)
            val pages = arrayListOf(book)
            repeat(40) {
                val at = NoteAt(random.nextInt(3), random.nextInt(4))
                val new = when (random.nextInt(7)) {
                    0 -> book.played(List(3) { kick(random.nextDouble(0.0, 5.0)) })
                    1, 2 -> book.tapped(snare(random.nextInt(16) / 4.0))
                    3 -> book.removed(at)
                    4 -> book.changed(at) { it.copy(velocity = 60, beat = it.beat + .1) }
                    5 -> book.withBars(listOf(1, 2, 4)[random.nextInt(3)])
                    else -> book.withThrees(random.nextInt(4), random.nextBoolean())
                }
                if (new !== book) pages += new
                book = new
            }
            for (page in pages.dropLast(1).reversed()) {
                book = book.undo()
                assertEquals(page.now, book.now)
            }
            assertFalse(book.canUndo)
        }
    }

    @Test
    fun a_take_comes_off_whole_whatever_was_picked_for_it() {
        val first = PatternBook(GroovePart.BASS).played(listOf(bass(.013), bass(1.31)))
        val second = first.played(listOf(bass(2.72))).withFeel(1, Feel.TIGHT).withFeel(1, Feel.SWUNG)
        assertEquals(Feel.SWUNG, second.now.takes[1].feel)
        assertEquals(first.now, second.undo().now)
        assertEquals(.013, second.notes[0].beat, "the real timing stays")
    }

    @Test
    fun picking_a_feel_outlives_undoing_a_tap() {
        val book = PatternBook(GroovePart.BASS).played(listOf(bass(.01))).tapped(bass(2.0)).withFeel(0, Feel.TIGHT).undo()
        assertEquals(listOf(Feel.TIGHT), book.now.takes.map { it.feel })
    }

    @Test
    fun an_opened_jam_still_gives_up_its_takes_one_by_one() {
        val saved = GroovePattern(takes = listOf(GrooveTake(listOf(kick(0.0))), GrooveTake(listOf(snare(1.0)))))
        val book = PatternBook(GroovePart.DRUMS, saved).undo()
        assertEquals(listOf(kick(0.0)), book.notes)
        assertFalse(book.undo().canUndo)
    }

    @Test
    fun drums_stack_and_bass_does_not() {
        assertEquals(2, PatternBook(GroovePart.DRUMS).tapped(kick(1.0)).tapped(snare(1.0)).notes.size)
        assertEquals(1, PatternBook(GroovePart.DRUMS).tapped(kick(1.0)).tapped(kick(1.0).copy(velocity = 70)).notes.size)
        assertEquals(listOf(bass(1.0, 4)), PatternBook(GroovePart.BASS).tapped(bass(1.0, 0)).tapped(bass(1.0, 4)).notes)
    }

    @Test
    fun tapping_adds_to_a_played_part_without_moving_it() {
        val played = listOf(bass(.137), bass(1.291))
        val book = PatternBook(GroovePart.BASS).played(played).tapped(bass(2.0)).tapped(bass(3.0))
        assertEquals(played, book.now.takes[0].notes)
        assertEquals(listOf(false, true), book.now.takes.map { it.tapped })
        assertEquals(played, book.removed(NoteAt(1, 0)).removed(NoteAt(1, 0)).notes)
    }

    @Test
    fun nothing_lands_outside_the_pattern() {
        val book = PatternBook(GroovePart.DRUMS)
        assertTrue(book.tapped(kick(4.0)) === book && book.played(listOf(kick(-.01))) === book)
        val short = book.withBars(2).tapped(kick(5.0)).withBars(1)
        assertEquals(emptyList(), short.notes)
        assertEquals(listOf(kick(5.0)), short.undo().notes)
    }

    @Test
    fun what_he_taps_into_a_track_that_swings_swings_too() {
        val swings = PatternBook(GroovePart.BASS).played(listOf(bass(.5))).tapped(bass(1.0)).withSwing(true)
        assertTrue(swings.now.swings)
        assertTrue(swings.tapped(bass(2.0)).now.swings)
        assertTrue(swings.tapped(bass(2.0), under = Under(listOf(1))).now.let { it.swings && it.takes.size == 3 })
        val straight = swings.withSwing(false)
        assertTrue(straight.now.takes.all { it.feel == Feel.AS_PLAYED })
        assertEquals(Feel.AS_PLAYED, straight.tapped(bass(2.0), under = Under(listOf(1))).now.takes.last().feel)
        // It's only how the notes are heard, so undo still takes off the last one.
        assertEquals(1, swings.undo().now.takes.size)
        assertTrue(swings.undo().now.swings)
    }
}
