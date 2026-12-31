package com.emilioeh.tomo.audio.groove

import com.emilioeh.tomo.audio.Script
import com.emilioeh.tomo.audio.hzOf
import com.emilioeh.tomo.audio.rmsDb
import com.emilioeh.tomo.audio.strengthAt
import com.emilioeh.tomo.audio.throughPhoneSpeaker
import com.emilioeh.tomo.contracts.Chord
import com.emilioeh.tomo.contracts.ChordQuality
import com.emilioeh.tomo.contracts.PlayGesture.PlayChord
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class VoicingTest {
    private val jazz = ChordQuality.entries.filter { it > ChordQuality.MINOR_SUS }
    private val all = jazz.flatMap { quality -> List(12) { Chord(it, quality) } }

    /** What tells one chord from another: its third, or the fourth that hangs in its place, and its seventh, or the sixth. */
    private val ChordQuality.heart: Set<Int>
        get() = setOf(if (this == ChordQuality.SEVENTH_SUS) 5 else if (minor) 3 else 4, when (this) {
            ChordQuality.SIXTH_NINTH, ChordQuality.MINOR_SIXTH_NINTH, ChordQuality.DIMINISHED -> 9
            ChordQuality.MAJOR_SEVENTH, ChordQuality.MAJOR_SEVENTH_NINTH, ChordQuality.MAJOR_SHARP_ELEVENTH -> 11
            else -> 10
        })

    @Test
    fun a_hand_has_the_root_below_and_what_makes_the_chord_above_it() {
        for (chord in all) {
            val hand = chord.hand!!.toList()
            assertEquals(chord.root, hand[0] % 12, "$chord")
            val above = hand.drop(1).map { (it - chord.root).mod(12) }
            assertTrue(above.containsAll(chord.quality.heart) && above.all { it in chord.quality.steps }, "$chord $above")
            assertTrue(above.toSet().size == above.size && above.size in 3..4, "$chord $above")
            assertTrue(hand == hand.sorted() && hand[0] in 40..51 && hand[1] >= 52 && hand.last() <= 76, "$chord $hand")
            // No two of them a half step apart at the bottom, where that growls, and never three in a row.
            assertTrue(hand[2] - hand[1] > 1 || hand[1] >= 57, "$chord $hand")
            assertTrue(hand.windowed(3).none { it[2] - it[0] <= 2 }, "$chord $hand")
        }
    }

    @Test
    fun the_middle_of_the_hand_hardly_moves() {
        val middles = all.map { chord -> chord.hand!!.drop(1).average() }
        assertTrue(middles.max() - middles.min() <= 8, "${middles.min()} to ${middles.max()}")
    }

    @Test
    fun the_fm1_gets_four_notes_at_most_and_still_the_heart_of_the_chord() {
        for (chord in all) {
            val notes = chord.midiNotes().toList()
            assertTrue(notes.size == MOST_FM1_NOTES && notes.all { it in chord.hand!! }, "$chord $notes")
            assertTrue(notes[0] == chord.hand!![0] && notes.drop(1).map { (it - chord.root).mod(12) }.containsAll(chord.quality.heart), "$chord $notes")
        }
    }

    @Test
    fun the_chords_from_before_are_as_they_were() {
        assertTrue(ChordQuality.entries.filter { it !in jazz }.all { Chord(3, it).hand == null })
        assertNull(Chord(0, ChordQuality.NINTH).hand)
        assertEquals(listOf(60, 64, 67, 74), Chord(0, ChordQuality.NINTH).midiNotes().toList())
        assertEquals(listOf(55, 59, 62, 65), Chord(7, ChordQuality.SEVENTH).midiNotes().toList())
    }

    @Test
    fun the_phone_plays_just_those_notes_and_a_small_speaker_still_gives_them() {
        for (quality in jazz) for (root in listOf(0, 6)) {
            val chord = Chord(root, quality)
            val sound = Script().play(0, PlayChord(chord)).render(48_000).mono
            val hand = chord.hand!!.toList()
            val strengths = (48..76).associateWith { sound.strengthAt(hzOf(it), 9_600, 48_000) }
            val quietest = hand.drop(1).minOf(strengths::getValue)
            // Overtones of the root are weaker than what the hand plays.
            assertTrue(strengths.filter { it.key !in hand && it.key - hand[0] != 12 && it.key - hand[0] != 19 }.values.max() < quietest, "$chord")
            assertTrue(sound.throughPhoneSpeaker().rmsDb(0, 24_000) > -45, "$chord")
        }
    }

    /** Every pair of notes that are far enough apart to be clear, and none that beats against another more than a jazz pianist would let it. */
    @Test
    fun rubs_are_there_on_purpose_only() {
        for (chord in all) {
            val hand = chord.hand!!.drop(1)
            assertTrue(hand.zipWithNext().count { (a, b) -> b - a == 1 } <= 1, "$chord $hand")
            assertTrue(abs(hand.last() - hand.first()) <= 14, "$chord $hand")
        }
    }
}
