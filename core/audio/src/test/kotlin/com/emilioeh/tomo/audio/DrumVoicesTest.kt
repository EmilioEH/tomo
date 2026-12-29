package com.emilioeh.tomo.audio

import com.emilioeh.tomo.contracts.DrumVoice
import com.emilioeh.tomo.contracts.DrumVoice.CLAP
import com.emilioeh.tomo.contracts.DrumVoice.CLOSED_HAT
import com.emilioeh.tomo.contracts.DrumVoice.KICK
import com.emilioeh.tomo.contracts.DrumVoice.SNARE
import com.emilioeh.tomo.contracts.PlayGesture.Drum
import com.emilioeh.tomo.contracts.PlayGesture.PlayChord
import com.emilioeh.tomo.contracts.Chord
import com.emilioeh.tomo.contracts.ChordQuality
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DrumVoicesTest {
    private fun hit(voice: DrumVoice, velocity: Int = 100) = Script().play(0, Drum(voice, velocity)).render(48_000).mono

    /** The pitch that splits the energy in half. */
    private fun middleHz(sound: FloatArray): Double {
        val bands = List(60) { 40.0 * Math.pow(1.1, it.toDouble()) }.filter { it < 20_000 }
        // A wide band holds more, so each strength counts for the width of its step.
        val energy = bands.map { hz -> sound.strengthAt(hz, 0, 9_600).let { it * it * hz } }
        var sum = 0.0
        return bands[energy.indexOfFirst { sum += it; sum >= energy.sum() / 2 }]
    }

    @Test
    fun each_drum_has_its_own_place() {
        val at = DrumVoice.entries.associateWith { middleHz(hit(it)) }
        assertTrue(at.getValue(KICK) < 200, "$at")
        assertTrue(at.getValue(SNARE) in 180.0..4_000.0, "$at")
        assertTrue(at.getValue(CLAP) in 700.0..4_000.0, "$at")
        assertTrue(at.getValue(CLOSED_HAT) > 5_000, "$at")
    }

    @Test
    fun every_drum_is_heard_on_a_phone_speaker() {
        // Loudest 50 ms of each. The kick has to survive a speaker that cannot make its low end.
        val loud = DrumVoice.entries.associateWith { voice ->
            hit(voice).throughPhoneSpeaker().let { s -> (0 until 9_600 step 480).maxOf { s.rmsDb(it, it + 2_400) } }
        }
        assertTrue(loud.values.min() > -40 && loud.values.max() - loud.values.min() < 9, "$loud")
    }

    @Test
    fun drums_are_over_quickly_and_end_in_silence() {
        for (voice in DrumVoice.entries) {
            val sound = hit(voice)
            assertTrue(sound.peak(0, 960) > 0.05f, "$voice starts at once")
            assertEquals(0f, sound.peak(seconds(0.7)), "$voice")
        }
    }

    @Test
    fun two_hits_are_never_quite_the_same() {
        for (voice in listOf(SNARE, CLOSED_HAT, CLAP)) {
            val sound = Script().play(0, Drum(voice)).play(48_000, Drum(voice)).render(96_000).mono
            assertTrue((0 until 4_800).any { abs(sound[it] - sound[48_000 + it]) > 0.01f }, "$voice")
            assertEquals(sound.rmsDb(0, 48_000), sound.rmsDb(48_000, 96_000), 1.5, "$voice is as loud as before")
        }
    }

    @Test
    fun harder_is_louder_and_a_roll_does_not_click() {
        assertTrue(hit(SNARE, 120).rmsDb() > hit(SNARE, 60).rmsDb() + 4)
        val roll = Script().play(0, Drum(KICK, 120)).play(3_840, Drum(KICK, 1)).render(24_000).mono
        assertNoClick(roll, 3_840, 4_800, lookBack = 3_000)
    }

    @Test
    fun drums_and_chords_do_not_push_each_other_down() {
        // The limiter is for accidents. A normal kick on a normal chord must not duck the chord.
        val chord = Script().play(0, PlayChord(Chord(0, ChordQuality.MAJOR))).render(48_000).mono
        val kick = Script().play(24_064, Drum(KICK)).render(48_000).mono
        val both = Script().play(0, PlayChord(Chord(0, ChordQuality.MAJOR))).play(24_064, Drum(KICK)).render(48_000).mono
        assertTrue(kick.peak() > 0.2f)
        assertFalse((0 until 48_000).any { abs(both[it] - chord[it] - kick[it]) > 0.001f })
    }
}
