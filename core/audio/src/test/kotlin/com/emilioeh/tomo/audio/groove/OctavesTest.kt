package com.emilioeh.tomo.audio.groove

import com.emilioeh.tomo.contracts.Chord
import com.emilioeh.tomo.contracts.ChordQuality
import com.emilioeh.tomo.contracts.GrooveNote
import com.emilioeh.tomo.contracts.GroovePart
import com.emilioeh.tomo.contracts.GroovePattern
import com.emilioeh.tomo.contracts.GrooveTake
import com.emilioeh.tomo.contracts.JamKey
import com.emilioeh.tomo.contracts.KeyPlace
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class OctavesTest {
    private val key = JamKey()
    private fun score(kind: GroovePart, octaves: Int, vararg places: KeyPlace, chord: ChordQuality? = null) =
        PartScore.of(kind, GroovePattern(1, listOf(GrooveTake(places.mapIndexed { i, place -> GrooveNote(i * .5, .25, place = place, chord = chord) }))), key, octaves)

    @Test
    fun a_track_is_heard_lower_or_higher() {
        val line = arrayOf(KeyPlace(0, -2), KeyPlace(4, -2), KeyPlace(0, -1))
        val own = score(GroovePart.BASS, 0, *line).pitch
        for (by in octavesOf(GroovePart.BASS)) assertContentEquals(own.map { it + 12 * by }, score(GroovePart.BASS, by, *line).pitch.toList(), "$by")
        // It can go no further than its sounds can.
        assertContentEquals(score(GroovePart.BASS, 2, *line).pitch, score(GroovePart.BASS, 7, *line).pitch)
        assertEquals(0..0, octavesOf(GroovePart.DRUMS))
        assertEquals(0..0, octavesOf(GroovePart.SAMPLES))
    }

    @Test
    fun a_note_out_of_reach_stays_nearer_and_never_crosses_over() {
        assertEquals(88 + 12, heardIn(2, 88))
        assertEquals(108, heardIn(2, 108))
        assertEquals(24, heardIn(-1, 24))
        assertEquals(19, heardIn(-1, 31))
        assertEquals(110, heardIn(1, 110))
        assertEquals(5, heardIn(-2, 5))
    }

    /** What he plays on the FM-1's keys is kept so that it is heard just as he played it. */
    @Test
    fun a_note_from_the_keys_comes_out_as_it_was_played() {
        for (by in -2..2) for (note in 0..127) assertEquals(note, heardIn(by, writtenIn(by, note)), "$note, $by")
    }

    /** A chord finds its own place on the keyboard, and all of it moves together. */
    @Test
    fun chords_move_as_a_whole() {
        for (root in 0..11) for (quality in ChordQuality.entries) for (by in octavesOf(GroovePart.RHYTHM)) {
            val chord = Chord(root, quality)
            assertContentEquals(chord.midiNotes().map { it + 12 * by }, chord.midiNotes(by).toList())
            assertTrue(chord.midiNotes(by).all { it in 19..108 }, "$chord $by")
        }
        val moved = score(GroovePart.RHYTHM, 1, KeyPlace(4), chord = ChordQuality.SEVENTH)
        assertEquals(1, moved.octaves)
        assertEquals(score(GroovePart.RHYTHM, 0, KeyPlace(4), chord = ChordQuality.SEVENTH).chord[0], moved.chord[0])
    }
}
