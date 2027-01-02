package com.emilioeh.tomo.audio.tape

import com.emilioeh.tomo.audio.EngineCommand
import com.emilioeh.tomo.audio.assertMakesNoObjects
import com.emilioeh.tomo.audio.fx.Bend
import com.emilioeh.tomo.audio.fx.HandFilter
import com.emilioeh.tomo.audio.groove.PartScore
import com.emilioeh.tomo.audio.groove.SetPartNotes
import com.emilioeh.tomo.contracts.DrumVoice
import com.emilioeh.tomo.contracts.GrooveNote
import com.emilioeh.tomo.contracts.GroovePart
import com.emilioeh.tomo.contracts.GroovePattern
import com.emilioeh.tomo.contracts.GrooveTake
import com.emilioeh.tomo.contracts.JamKey
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** What his fingers do on Live: filter, pitch bend, rolls, and mutes that wait for the bar. */
class LiveHandsTest {
    private val beat = 24_000 // at 120

    private fun notes(part: GroovePart, vararg notes: GrooveNote, bars: Int = 1): EngineCommand =
        SetPartNotes(part, PartScore.of(part, GroovePattern(bars, listOf(GrooveTake(notes.toList()))), JamKey()))

    private fun drums(voice: DrumVoice, vararg at: Double) = notes(GroovePart.DRUMS, *at.map { GrooveNote(it, .25, 100, drum = voice) }.toTypedArray())
    private fun long(part: GroovePart, note: Int) = notes(part, GrooveNote(0.0, 4.0, 100, place = JamKey().place(note)))

    private fun Desk.zero() = barOneFrame().toInt()
    private fun Desk.beats(loud: Float = 1e-4f, quiet: Int = 400) = zero().let { zero -> onsets({ left[zero + it] }, frame.toInt() - zero, loud, quiet).map { it / beat.toDouble() } }
    private fun near(expected: List<Double>, found: List<Double>) {
        assertEquals(expected.size, found.size, "$found")
        for ((e, f) in expected.zip(found)) assertTrue(f - e in -.002..0.002, "$e came at $f")
    }

    // ---- mutes on the bar

    @Test
    fun a_track_goes_out_and_comes_back_with_the_bar() {
        val desk = Desk()
        desk.post(drums(DrumVoice.CLOSED_HAT, 0.0, 1.0, 2.0, 3.0), SetTapePlaying(true))
        desk.run(beat * 3 / 2)
        desk.post(SetTrackAt(0, .8f, muted = true, beat = 4.0))
        desk.run(beat)
        assertTrue(!desk.loop(0).muted && desk.loop(0).waiting!!.muted && !desk.tape.isOut(0), "it waits")
        desk.run(beat * 2)
        assertTrue(desk.loop(0).muted && desk.loop(0).waiting == null)
        desk.post(SetTrackAt(0, .8f, muted = false, beat = 8.0))
        desk.run(beat * 5)
        near(listOf(0.0, 1.0, 2.0, 3.0, 8.0, 9.0), desk.beats())
    }

    @Test
    fun a_second_tap_takes_it_back_and_a_slide_is_heard_at_once() {
        val desk = Desk()
        desk.post(drums(DrumVoice.CLOSED_HAT, 0.0, 1.0, 2.0, 3.0), SetTapePlaying(true))
        desk.run(beat)
        desk.post(SetTrackAt(0, .8f, true, 4.0))
        desk.run(beat)
        desk.post(ForgetTrackAt(0))
        desk.run(beat * 3)
        assertTrue(!desk.loop(0).muted && desk.loop(0).waiting == null)
        desk.post(SetTrackAt(0, .8f, true, 8.0), SetTrack(0, .5f, false))
        desk.run(beat * 4)
        assertTrue(!desk.loop(0).muted && desk.loop(0).volume == .5f)
    }

    @Test
    fun it_lands_at_once_when_nothing_plays_and_when_the_music_ends() {
        val desk = Desk()
        desk.post(drums(DrumVoice.CLOSED_HAT, 0.0), SetTrackAt(0, .6f, true, 4.0))
        desk.run(256)
        assertTrue(desk.loop(0).muted && desk.loop(0).volume == .6f)
        desk.post(SetTapePlaying(true), SetTrackAt(0, .6f, false, 4.0))
        desk.run(beat)
        assertTrue(desk.loop(0).muted)
        desk.post(SetTapePlaying(false))
        desk.run(512)
        assertTrue(!desk.loop(0).muted && desk.loop(0).waiting == null)
    }

    @Test
    fun his_turn_and_only_go_on_over_a_mute_that_waits() {
        val desk = Desk()
        desk.post(drums(DrumVoice.CLOSED_HAT, 0.0, 1.0, 2.0, 3.0), long(GroovePart.BASS, 40), SetTapePlaying(true))
        desk.post(SetTurn(TakeTurn(1 shl 1, 4.0, 8.0)), SetTrackAt(1, .8f, true, 8.0))
        desk.run(beat * 5)
        assertTrue(desk.tape.turnIsOn && !desk.tape.isQuiet(1) && desk.tape.isQuiet(0))
        desk.run(beat * 4)
        assertTrue(desk.tape.turn == null && desk.loop(1).muted && !desk.tape.isQuiet(0))
        desk.post(SetOnly(1), SetTrackAt(0, .8f, true, 12.0))
        desk.run(beat * 4)
        assertTrue(desk.tape.only == 1 && desk.loop(0).muted)
    }

    // ---- rolls

    @Test
    fun a_roll_strikes_the_last_drum_on_the_grid_and_the_beat_comes_back_in_its_place() {
        val desk = Desk()
        desk.post(drums(DrumVoice.CLOSED_HAT, 0.0, 1.0, 2.0, 3.0), SetTapePlaying(true))
        desk.run(beat * 6 / 5)
        desk.post(SetHeld(0, roll = .5f))
        desk.run(beat) // at 2.2
        desk.post(SetHeld(0, roll = .25f))
        desk.run(beat * 4 / 5) // at 3
        desk.run(beat / 10)
        desk.post(SetHeld(0))
        desk.run(beat * 2)
        near(listOf(0.0, 1.0, 1.5, 2.0, 2.25, 2.5, 2.75, 3.0, 4.0, 5.0), desk.beats(.03f, 1_500))
    }

    @Test
    fun only_the_drum_heard_last_rolls() {
        val desk = Desk()
        val pattern = listOf(GrooveNote(0.0, .25, 110, drum = DrumVoice.KICK), GrooveNote(1.0, .25, 100, drum = DrumVoice.CLOSED_HAT))
        desk.post(notes(GroovePart.DRUMS, *pattern.toTypedArray()), SetTapePlaying(true))
        desk.run(beat * 3 / 2)
        desk.post(SetHeld(0, roll = .25f))
        desk.run(beat * 4)
        // The kick would come back at 4, and is as deep as nothing else here.
        val zero = desk.zero()
        fun deep(from: Double) = (0 until 2_000).sumOf { desk.left[zero + (from * beat).toInt() + it].toDouble() } / 2_000
        assertTrue(abs(deep(4.0)) < abs(deep(0.0)) / 20 + 1e-3, "${deep(4.0)} against ${deep(0.0)}")
        desk.post(SetHeld(0))
        desk.run(beat * 4)
        assertEquals(deep(0.0), deep(8.0), abs(deep(0.0)) / 5 + 1e-3)
    }

    @Test
    fun a_recorded_beat_rolls_too() {
        val desk = Desk()
        desk.post(SetLoopBars(2), TapTrack(0))
        desk.fm1 = { f -> f.mod(beat.toLong()).let { if (it < 1_500) sin(it * .25).toFloat() * (1 - it / 1_500f) * .8f else 0f } }
        desk.run(beat * 16)
        desk.fm1 = null
        check(desk.loop(0).bars > 0) { desk.loop(0).state }
        val start = desk.frame.toInt()
        desk.run(beat * 2)
        desk.post(SetHeld(0, roll = .25f))
        desk.run(beat * 2)
        desk.post(SetHeld(0))
        desk.run(beat * 3)
        val hits = onsets({ desk.left[start + it] }, beat * 7, .05f, 900)
        val steps = hits.zipWithNext { a, b -> ((b - a) / (beat / 4.0)).roundToInt() }
        assertTrue(steps.count { it == 1 } in 6..8 && steps.takeLast(2) == listOf(4, 4), "$steps")
        // It is back where it would have been without him.
        assertEquals(0.0, ((hits.last() - hits.first()) / beat.toDouble()).let { it - it.roundToInt() }, .02)
    }

    // ---- bends

    private fun sine(hertz: Double) = object {
        var at = 0
        fun next() = sin(2 * PI * hertz * at++ / 48_000).toFloat()
    }

    private fun steepest(sound: FloatArray, from: Int = 1, to: Int = sound.size) = (from until to).maxOf { abs(sound[it] - sound[it - 1]) }
    private fun crossings(sound: FloatArray, from: Int, to: Int) = (from + 1 until to).count { sound[it] >= 0 && sound[it - 1] < 0 }

    @Test
    fun a_bend_is_in_tune_and_comes_and_goes_without_a_click() {
        val tone = sine(440.0)
        val bend = Bend { l, r, frames -> for (i in 0 until frames) { l[i] = tone.next(); r[i] = l[i] } }
        val all = FloatArray(48_000 * 3)
        val l = FloatArray(256)
        val r = FloatArray(256)
        var at = 0
        var piece = 0
        while (at < all.size) {
            bend.much.target = if (at in 48_000 until 96_000) 2f else 0f
            val count = minOf(intArrayOf(128, 1, 77, 256, 3)[piece++ % 5], all.size - at)
            bend.make(l, r, count)
            l.copyInto(all, at, 0, count)
            at += count
        }
        assertEquals(440.0 * 2, crossings(all, 0, 48_000) * 2.0, 4.0)
        assertEquals(493.9, crossings(all, 60_000, 96_000) * 48_000.0 / 36_000, 2.0)
        assertTrue(steepest(all) < 2 * PI * 500 / 48_000 * 1.02, "${steepest(all)}")
        // At rest again, every frame is given on just as it is made.
        val before = tone.at
        bend.make(l, r, 200)
        assertEquals(before + 200, tone.at)
        assertEquals(sin(2 * PI * 440 * (before + 100) / 48_000).toFloat(), l[100])
    }

    @Test
    fun a_bent_bass_is_higher_and_on_its_beat() {
        fun play(bend: Float): Desk = Desk().apply {
            post(long(GroovePart.BASS, 45), SetTapePlaying(true), SetHeld(1, bend = bend))
            run(beat * 9)
        }
        val plain = play(0f)
        val bent = play(2f)
        fun Desk.pitch() = zero().let { crossings(left, it + beat, it + beat * 3) }
        assertEquals(1.1225, bent.pitch() / plain.pitch().toDouble(), .03)
        assertEquals(plain.beats(.01f).first(), bent.beats(.01f).first(), .01)
    }

    @Test
    fun a_recording_bends_and_is_back_on_the_song_without_a_click() {
        val desk = Desk()
        desk.post(SetLoopBars(2), TapTrack(3))
        desk.fm1 = { f -> sin(2 * PI * 440 * f / 48_000).toFloat() * .5f }
        desk.run(beat * 16)
        desk.fm1 = null
        desk.run(beat)
        val start = desk.frame.toInt()
        desk.post(SetHeld(3, bend = 2f))
        desk.run(beat * 2)
        desk.post(SetHeld(3))
        desk.run(beat * 2)
        val loop = desk.left.copyOfRange(start, start + beat * 4)
        val plain = crossings(loop, beat * 5 / 2, beat * 4) / 1.5
        val bent = crossings(loop, beat / 2, beat * 2) / 1.5
        assertEquals(1.1225, bent / plain, .03)
        val most = loop.maxOf { abs(it) }
        assertTrue(steepest(loop) < most * 2 * PI * 500 / 48_000 * 1.5, "${steepest(loop)} of $most")
    }

    // ---- the filter

    @Test
    fun the_filter_muffles_to_the_left_thins_to_the_right_and_is_not_there_in_the_middle() {
        fun level(hertz: Double, place: Float): Double {
            val filter = HandFilter(1)
            val tone = sine(hertz)
            filter.place.target = place
            var sum = 0.0
            for (piece in 0 until 200) {
                val l = FloatArray(128) { tone.next() }
                filter.begin(128)
                filter.process(0, l, l.copyOf(), 128)
                if (piece >= 100) for (x in l) sum += x * x
            }
            return sqrt(sum / 12_800 * 2)
        }
        assertEquals(1.0, level(3_000.0, 0f), .01)
        assertTrue(level(3_000.0, -1f) < .02 && level(60.0, -1f) > .7)
        assertTrue(level(60.0, 1f) < .02 && level(9_000.0, 1f) > .7)
        assertTrue(level(3_000.0, -.5f) in .1..1.0)
    }

    @Test
    fun the_filter_comes_and_goes_without_a_click_even_across_the_middle() {
        val filter = HandFilter(1)
        val tone = sine(300.0)
        val all = FloatArray(128 * 1_500)
        val l = FloatArray(128)
        val r = FloatArray(128)
        for (piece in 0 until 1_500) {
            filter.place.target = when (piece / 300) { 0 -> 0f; 1 -> -1f; 2 -> .9f; 3 -> -.3f; else -> 0f }
            for (i in 0 until 128) l[i] = tone.next().also { r[i] = it }
            filter.begin(128)
            filter.process(0, l, r, 128)
            l.copyInto(all, piece * 128)
        }
        assertTrue(steepest(all) < 2 * PI * 300 / 48_000 * 1.6, "${steepest(all)}")
        assertEquals(sin(2 * PI * 300 * (all.size - 1) / 48_000).toFloat(), all.last(), "gone for good")
    }

    @Test
    fun letting_go_leaves_nothing_behind() {
        fun play(vararg held: SetHeld): FloatArray = Desk().run {
            post(drums(DrumVoice.KICK, 0.0, 1.0, 2.5), long(GroovePart.LEAD, 60), SetTapePlaying(true))
            run(beat)
            post(*held)
            run(beat * 2)
            if (held.isNotEmpty()) post(SetHeld(0), SetHeld(3))
            run(beat * 10)
            left.copyOfRange(zero() + beat * 8, zero() + beat * 12)
        }
        val plain = play()
        val after = play(SetHeld(0, filter = -.8f, roll = .25f), SetHeld(3, filter = .7f, bend = -2f))
        // The lead's own phase went another way meanwhile. How loud it is did not.
        fun loud(sound: FloatArray) = sqrt(sound.sumOf { it.toDouble() * it } / sound.size)
        assertEquals(1.0, loud(after) / loud(plain), .03)
    }

    @Test
    fun his_fingers_make_no_objects() {
        val desk = Desk().apply { keepsSound = false }
        val busy = (0 until 16).map { it / 4.0 }
        desk.post(
            drums(DrumVoice.CLOSED_HAT, *busy.toDoubleArray()), long(GroovePart.BASS, 40), long(GroovePart.LEAD, 70), SetTapePlaying(true),
            SetHeld(0, filter = -.5f, roll = .125f), SetHeld(1, filter = .5f, bend = 1.3f), SetHeld(3, bend = -2f), SetTrackAt(3, .8f, true, 4.0),
        )
        val out = FloatArray(256)
        assertMakesNoObjects(stretch = 1_500) { desk.engine.renderBlock(out, 128, desk.nanos) }
    }
}
