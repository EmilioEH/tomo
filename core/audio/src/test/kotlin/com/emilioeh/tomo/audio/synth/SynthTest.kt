package com.emilioeh.tomo.audio.synth

import com.emilioeh.tomo.audio.PreviewSynth
import com.emilioeh.tomo.audio.assertMakesNoObjects
import com.emilioeh.tomo.audio.groove.PartSound
import com.emilioeh.tomo.audio.peak
import com.emilioeh.tomo.audio.rmsDb
import com.emilioeh.tomo.contracts.Chord
import com.emilioeh.tomo.contracts.ChordQuality
import com.emilioeh.tomo.contracts.GroovePart
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SynthTest {
    private val sounds = PartSound.entries.filter { it.keys is Patch }
    private val PartSound.home get() = when (part) { GroovePart.BASS -> 41; GroovePart.LEAD -> 72; else -> 60 }

    /** What [steps] make: at which frame, and what to do. */
    private fun PartSound.plays(frames: Int, vararg steps: Pair<Int, PreviewSynth.() -> Unit>): FloatArray {
        val synth = PreviewSynth(keys!!, keys!!)
        val left = FloatArray(frames)
        val right = FloatArray(frames)
        val a = FloatArray(BLOCK)
        val b = FloatArray(BLOCK)
        for (at in 0 until frames step BLOCK) {
            for ((frame, step) in steps) if (frame in at until at + BLOCK) synth.step()
            a.fill(0f); b.fill(0f)
            synth.render(a, b, BLOCK)
            for (i in 0 until minOf(BLOCK, frames - at)) { left[at + i] = a[i]; right[at + i] = b[i] }
        }
        return FloatArray(frames) { (left[it] + right[it]) / 2 }
    }

    /** How strong the tone [hz] is. */
    private fun FloatArray.tone(hz: Double, from: Int, to: Int): Double {
        var x = 0.0
        var y = 0.0
        for (i in from until to) {
            val soft = sin(PI * (i - from) / (to - from)).pow(2)
            x += this[i] * soft * cos(2 * PI * hz * i / 48_000)
            y += this[i] * soft * sin(2 * PI * hz * i / 48_000)
        }
        return hypot(x, y)
    }

    @Test
    fun all_fifteen_are_there() = assertEquals(15, sounds.size)

    @Test
    fun every_one_plays_the_note_it_is_asked_for() {
        for (sound in sounds) for (key in listOf(sound.home - 5, sound.home, sound.home + 7)) {
            val heard = sound.plays(72_000, 0 to { press(key, 100) })
            assertTrue(heard.all { it.isFinite() } && heard.peak() in .02f..1.2f, "$sound ${heard.peak()}")
            // A bell and a pad with a layer below still have to be strongest on a tone of the note itself.
            fun near(cents: Double) = (1..2).sumOf { heard.tone(440 * 2.0.pow((key - 69 + cents / 100) / 12) * it, 12_000, 60_000) }
            val best = (-60..60 step 10).maxBy { near(it.toDouble()) }
            assertTrue(abs(best) <= 20, "$sound at $key is $best cents off")
        }
    }

    @Test
    fun every_one_ends_when_it_is_let_go() {
        for (sound in sounds) {
            val heard = sound.plays(192_000, 0 to { press(sound.home, 100) }, 24_000 to { letGo(sound.home) })
            assertEquals(0f, heard.peak(168_000), "$sound leaves nothing behind")
        }
    }

    @Test
    fun nothing_is_off_centre() {
        for (sound in sounds) {
            val heard = sound.plays(96_000, 0 to { press(sound.home, 110) })
            assertTrue(abs(heard.drop(24_000).average()) < .003, "$sound ${heard.average()}")
        }
    }

    @Test
    fun the_same_notes_sound_the_same_again() {
        // A loop goes round exactly as he played it.
        for (sound in sounds) {
            fun once() = sound.plays(48_000, 0 to { press(sound.home, 100) }, 12_032 to { letGo(sound.home); press(sound.home + 4, 80) })
            assertContentEquals(once(), once(), "$sound")
        }
    }

    @Test
    fun a_gliding_one_slides_and_plays_one_note_at_a_time() {
        // Not an octave: this sound has a layer an octave down, which would hide the first note.
        val heard = PartSound.GLIDING_LEAD.plays(96_000, 0 to { press(60, 100) }, 48_000 to { press(67, 100) })
        val first = 261.63
        val second = 392.0
        assertTrue(heard.tone(second, 48_500, 50_500) < heard.tone(second, 60_000, 62_000) * .7, "it is not there yet at first")
        assertTrue(heard.tone(first, 24_000, 48_000) > heard.tone(first, 70_000, 94_000) * 20, "the first note is gone")
    }

    @Test
    fun a_chord_and_all_strings_at_once_stay_clean() {
        for (sound in sounds.filter { it.part != GroovePart.BASS }) {
            val heard = sound.plays(96_000, 0 to { chord(Chord(0, ChordQuality.MAJOR), 100, audible = true) }, 24_064 to { for (string in 0 until 16) pluck(string, 80) })
            assertTrue(heard.all { it.isFinite() }, "$sound")
            assertTrue(heard.rmsDb(4_800, 24_000) > -45, "$sound")
        }
    }

    @Test
    fun they_make_no_objects_and_take_little_time() {
        val left = FloatArray(BLOCK)
        val right = FloatArray(BLOCK)
        for (sound in listOf(PartSound.SUPERSAW, PartSound.WARM_PAD, PartSound.FM_PIANO)) {
            val synth = PreviewSynth(sound.keys!!, sound.keys!!)
            fun strum() { for (string in 0 until 16) synth.pluck(string, 80); synth.chord(Chord(0, ChordQuality.SEVENTH), 90, audible = true) }
            strum()
            assertMakesNoObjects(stretch = 400, stretches = 6, notCounted = { if (it % 100 == 0) strum() }) { synth.render(left, right, BLOCK) }
            strum()
            val from = System.nanoTime()
            repeat(375) { synth.render(left, right, BLOCK) }
            println("$sound with a full strum takes ${(System.nanoTime() - from) / 10_000_000.0}% of the time there is on this computer")
        }
    }

    private companion object { const val BLOCK = 128 }
}
