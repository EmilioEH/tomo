package com.emilioeh.tomo.audio

import com.emilioeh.tomo.contracts.Chord
import com.emilioeh.tomo.contracts.ChordQuality
import com.emilioeh.tomo.contracts.PlayGesture.Pad
import com.emilioeh.tomo.contracts.PlayGesture.PlayChord
import com.emilioeh.tomo.contracts.PlayGesture.Strum
import kotlin.math.abs
import kotlin.math.log2
import kotlin.math.roundToInt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PreviewSynthTest {
    private val c = Chord(0, ChordQuality.MAJOR)
    private val g = Chord(7, ChordQuality.MAJOR)

    /** The lowest strong tone in the first half second. */
    private fun noteOf(sound: FloatArray): Int {
        val strengths = (24..119).associateWith { sound.strengthAt(hzOf(it), 2_400, 26_400) }
        val most = strengths.values.max()
        return strengths.entries.first { it.value > most * 0.25 && it.value >= (strengths[it.key + 1] ?: 0.0) }.key
    }

    private fun pluck(zone: Int, chord: Chord?, letGo: Boolean = true): FloatArray {
        val script = Script()
        if (chord != null) script.play(0, PlayChord(chord))
        if (letGo) script.play(4_800, PlayChord(null))
        return script.play(48_000, Strum(zone)).render(48_000 + 28_800).mono.copyOfRange(48_000, 76_800)
    }

    @Test
    fun strings_follow_the_chord() {
        val notes = List(16) { noteOf(pluck(it, c)) }
        assertEquals(listOf(0, 4, 7, 0), notes.take(4).map { it % 12 }, "C, E, G, C")
        assertEquals(notes.sorted().distinct(), notes, "low to high, every string its own note")
        assertEquals(12, notes[3] - notes[0])

        assertEquals(listOf(7, 11, 2, 5), List(4) { noteOf(pluck(it, Chord(7, ChordQuality.SEVENTH))) % 12 }, "G, B, D, F")
        assertEquals(listOf(9, 0, 4, 9), List(4) { noteOf(pluck(it, Chord(9, ChordQuality.MINOR))) % 12 }, "A, C, E, A")
        assertEquals(listOf(9, 0, 4, 7), List(4) { noteOf(pluck(it, Chord(9, ChordQuality.MINOR_SEVENTH))) % 12 }, "A, C, E, G")
    }

    @Test
    fun strings_are_in_c_before_any_chord() =
        assertEquals(listOf(0, 4, 7, 0), List(4) { noteOf(pluck(it, chord = null, letGo = false)) % 12 })

    @Test
    fun strings_from_the_old_chord_do_not_ring_into_the_new_one() {
        // Zone 4 is an E in C major. G major has no E, but it has the G of zone 5.
        val take = Script().play(0, Strum(4)).play(0, Strum(5)).play(24_064, PlayChord(g)).play(24_064, PlayChord(null)).render(72_000)
        val notes = List(16) { noteOf(pluck(it, c)) }
        val e = hzOf(notes[4])
        assertTrue(take.mono.strengthAt(e, 40_000, 64_000) < take.mono.strengthAt(e, 4_000, 23_000) * 0.02)
        val high = hzOf(notes[5])
        assertTrue(take.mono.strengthAt(high, 40_000, 64_000) > take.mono.strengthAt(high, 4_000, 23_000) * 0.05)
    }

    @Test
    fun chords_hold_the_right_notes_and_no_others() {
        for ((chord, names) in listOf(
            c to setOf(0, 4, 7), g to setOf(7, 11, 2),
            Chord(9, ChordQuality.MINOR) to setOf(9, 0, 4), Chord(10, ChordQuality.MAJOR) to setOf(10, 2, 5),
            Chord(7, ChordQuality.SEVENTH) to setOf(7, 11, 2, 5), Chord(9, ChordQuality.MINOR_SEVENTH) to setOf(9, 0, 4, 7),
        )) {
            val sound = Script().play(0, PlayChord(chord)).render(48_000).mono
            // Between C3 and B4, where the chord itself sits, not its overtones.
            val strengths = (48..71).associateWith { sound.strengthAt(hzOf(it), 9_600, 48_000) }
            val most = strengths.values.max()
            assertEquals(names, strengths.filter { it.value > most * 0.1 }.keys.map { it % 12 }.toSet(), "$chord")
        }
    }

    @Test
    fun everything_is_in_tune() {
        for (note in listOf(36, 48, 60, 72, 84, 96)) {
            val sound = Script().play(0, Pad(note, 100)).render(52_800).mono
            assertTrue(abs(sound.centsOff(note, 4_800, 52_800)) <= 2.0, "pad $note is ${sound.centsOff(note, 4_800, 52_800)} cents off")
        }
        for (zone in 0..15) {
            val sound = pluck(zone, c)
            val note = noteOf(sound)
            assertTrue(abs(sound.centsOff(note, 2_400, 26_400)) <= 3.0, "string $zone")
        }
    }

    @Test
    fun a_chord_holds_while_held_and_fades_when_let_go() {
        val held = Script().play(0, PlayChord(c)).render(seconds(3.0)).mono
        assertTrue(held.rmsDb(seconds(2.0), seconds(2.5)) > held.rmsDb(seconds(0.2), seconds(0.7)) - 20, "still there after two seconds")
        val letGo = Script().play(0, PlayChord(c)).play(24_064, PlayChord(null)).render(seconds(3.0)).mono
        assertTrue(letGo.peak(24_064 + 4_800, 24_064 + 9_600) > 0.002f, "a soft end, not a cut")
        assertEquals(0f, letGo.peak(seconds(1.5)))
        assertNoClick(letGo, 24_064, 40_000)
    }

    @Test
    fun a_quick_tap_still_plays_the_whole_chord() {
        val sound = Script().play(0, PlayChord(c)).play(0, PlayChord(null)).render(48_000).mono
        for (note in listOf(0, 4, 7)) {
            assertTrue((48..71).filter { it % 12 == note }.maxOf { sound.strengthAt(hzOf(it), 0, 14_400) } > 0.005, "note $note")
        }
    }

    @Test
    fun harder_is_louder() {
        fun loud(velocity: Int) = Script().play(0, Strum(6, velocity)).render(24_000).mono.rmsDb()
        assertTrue(loud(127) > loud(90) + 1 && loud(90) > loud(40) + 5, "${loud(127)} ${loud(90)} ${loud(40)}")
        assertTrue(loud(1) > -90, "a soft touch is soft, not silent")
    }

    @Test
    fun twenty_notes_at_once_steal_the_oldest() {
        val script = Script()
        for (k in 0 until 20) script.play(k * 1_280, Pad(50 + k, 100))
        val sound = script.render(96_000).mono
        fun rings(note: Int) = sound.strengthAt(hzOf(note), 48_000, 96_000)
        val newest = rings(69)
        for (k in 0..3) assertTrue(rings(50 + k) < newest * 0.03, "note $k is gone")
        // Its two neighbours sound too, so look for a real peak.
        for (k in 5..18) assertTrue(rings(50 + k) > newest * 0.1, "note $k still sounds")
    }

    @Test
    fun stealing_does_not_click() {
        val script = Script()
        for (k in 0 until 16) script.play(k * 128, Pad(45 + k, 110))
        // The seventeenth is as soft as it gets, so what is heard here is the oldest leaving.
        val sound = script.play(24_064, Pad(70, 1)).render(48_000).mono
        assertNoClick(sound, 24_064, 26_000)
    }

    @Test
    fun plucking_a_ringing_string_again_does_not_click() {
        val sound = Script().play(0, Strum(2, 120)).play(9_600, Strum(2, 1)).render(24_000).mono
        assertNoClick(sound, 9_600, 12_000)
    }

    @Test
    fun sliding_along_the_strings_does_not_cut_a_held_note() {
        fun hold(slide: Boolean): Double {
            val script = Script().play(0, Pad(66, 100)) // F sharp, in no C chord
            if (slide) for (k in 0 until 48) script.play(9_600 + k * 640, Strum(if (k / 16 % 2 == 0) k % 16 else 15 - k % 16))
            return script.render(72_000).mono.strengthAt(hzOf(66), 48_000, 72_000)
        }
        assertTrue(abs(20 * log2(hold(true) / hold(false)) / log2(10.0)) < 1.0)
    }

    // --- How it comes across on a phone ---

    @Test
    fun every_string_is_heard_on_a_phone_speaker() {
        for (chord in listOf(c, Chord(4, ChordQuality.MINOR), Chord(2, ChordQuality.MINOR), Chord(7, ChordQuality.SEVENTH))) {
            val loud = List(16) { zone -> pluck(zone, chord).throughPhoneSpeaker().rmsDb(0, 14_400) }
            assertTrue(loud.min() > -50 && loud.max() - loud.min() < 9, "$chord: ${loud.map { it.roundToInt() }}")
        }
    }

    @Test
    fun strings_sit_on_top_of_the_chord() {
        val chord = Script().play(0, PlayChord(c)).render(48_000).mono.throughPhoneSpeaker().rmsDb(0, 24_000)
        val strings = Script().apply { for (z in 0..15) play(z * 1_536, Strum(z)) }.render(48_000).mono.throughPhoneSpeaker().rmsDb(0, 24_000)
        assertTrue(chord > -45)
        assertTrue(strings - chord in -2.0..8.0, "strings $strings, chord $chord")
    }

    @Test
    fun low_strings_are_left_and_high_strings_right() {
        fun lean(zone: Int): Double {
            val take = Script().play(0, Strum(zone)).render(24_000)
            return take.right.rmsDb() - take.left.rmsDb()
        }
        assertTrue(lean(0) in -8.0..-1.5, "${lean(0)}")
        assertTrue(lean(15) in 1.5..8.0, "${lean(15)}")
    }

    @Test
    fun one_speaker_loses_nothing() {
        // Folded shut or on a mono speaker, left and right become one. Width must not cancel out.
        val take = Script().play(0, PlayChord(c)).render(96_000)
        val each = (take.left.rmsDb() + take.right.rmsDb()) / 2
        assertTrue(each > -50 && take.mono.rmsDb() > each - 1.5)
        assertTrue(FloatArray(take.frames) { (take.left[it] - take.right[it]) / 2 }.rmsDb() > each - 25, "but it is wider than one point")
    }
}
