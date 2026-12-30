package com.emilioeh.tomo.audio.tape

import com.emilioeh.tomo.audio.groove.PartScore
import com.emilioeh.tomo.audio.groove.SetPartNotes
import com.emilioeh.tomo.audio.peak
import com.emilioeh.tomo.contracts.GrooveNote
import com.emilioeh.tomo.contracts.GroovePart
import com.emilioeh.tomo.contracts.GroovePattern
import com.emilioeh.tomo.contracts.GrooveTake
import com.emilioeh.tomo.contracts.JamKey
import com.emilioeh.tomo.contracts.KeyPlace
import com.emilioeh.tomo.contracts.PcmSource
import com.emilioeh.tomo.fakes.TonePcmSource
import java.nio.ShortBuffer
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** His finger on the timeline. */
class PullTapeTest {
    private val bar = 96_000

    private fun tone(desk: Desk, hz: Double, bars: Int = 4) =
        assertTrue(desk.engine.loadTrack(0, TonePcmSource(hz, 2, bars * bar), bars, 120.0, .8f, false, 1f, hasPhone = true, hasFm1 = false))

    /** A ramp tells the exact position on tape. */
    private val ramp = object : PcmSource {
        override val channels = 2
        override val frames = 384_000
        override fun read(startFrame: Int, dest: ShortBuffer, frameCount: Int): Int {
            for (i in 0 until frameCount) repeat(2) { dest.put(((startFrame + i) / 24).toShort()) }
            return frameCount
        }
    }

    /** Moves the finger at [speed] times normal, reported 120 times a second with uneven gaps, as a phone does. */
    private fun drag(desk: Desk, speed: Double, frames: Int, from: Double = 0.0): Double {
        val start = desk.frame
        var at = from
        while (desk.frame < start + frames) {
            desk.run(if ((desk.frame / 128) % 2 == 0L) 384 else 512)
            at = from + (desk.frame - start) * speed / 24_000
            desk.post(PullTape(at))
        }
        return at
    }

    private fun pitch(s: FloatArray, from: Int, to: Int): Double {
        val ups = (from + 1 until to).filter { s[it - 1] < 0 && s[it] >= 0 }
        return (ups.size - 1) * 48_000.0 / (ups.last() - ups.first())
    }

    @Test
    fun the_sound_follows_the_speed_of_his_finger_both_ways() {
        for (speed in listOf(.5, 1.0, 2.0, 4.0, -1.0, -3.0)) {
            val desk = Desk()
            tone(desk, 500.0)
            desk.post(SetTapePlaying(true)); desk.run(48_000)
            desk.post(PullTape(0.0))
            val at = desk.frame.toInt()
            drag(desk, speed, 24_000)
            assertTrue(desk.tape.pulled)
            val heard = pitch(desk.left, at + 12_000, at + 23_000)
            assertTrue(abs(heard - 500 * abs(speed)) < 500 * abs(speed) * .04, "$speed: $heard")
        }
    }

    @Test
    fun the_tape_is_where_his_finger_is() {
        val desk = Desk()
        assertTrue(desk.engine.loadTrack(0, ramp, 4, 120.0, .8f, false, 1f, hasPhone = true, hasFm1 = false))
        desk.post(SetTapePlaying(true))
        val start = desk.frame
        desk.run(192_000)
        desk.post(PullTape(0.0))
        val held = desk.frame - start
        val to = drag(desk, -2.0, 24_000)
        val lag = desk.left[desk.frame.toInt() - 1] * 16_384 * 24 - (held + to * 24_000)
        assertTrue(abs(lag) < 5_000, "a tenth of a second behind at most: $lag")
        desk.run(24_000) // now he holds still
        assertTrue(desk.left.peak(desk.frame.toInt() - 4_800, desk.frame.toInt()) < 1e-4f, "a tape that stands still is silent")
        val there = (desk.frame - start) / 24_000.0 - desk.tape.beatsBehind
        assertTrue(abs(there - (held / 24_000.0 + to)) < .05, "$there")
    }

    @Test
    fun letting_go_is_back_on_the_beat_to_the_frame() {
        for (speed in listOf(0.0, -2.0, 5.0)) {
            val desk = Desk()
            assertTrue(desk.engine.loadTrack(0, ramp, 4, 120.0, .8f, false, 1f, hasPhone = true, hasFm1 = false))
            desk.post(SetTapePlaying(true))
            val start = desk.frame
            desk.run(48_000)
            val barOne = desk.engine.snapshot.clock.barOneNanos
            desk.post(PullTape(0.0)); drag(desk, speed, 20_000)
            desk.post(LetGoOfTape)
            val at = desk.frame.toInt() + 20_000
            desk.run(48_000)
            assertFalse(desk.tape.pulled)
            assertEquals(0.0, desk.tape.beatsBehind)
            assertEquals(barOne, desk.engine.snapshot.clock.barOneNanos, "the clock never stopped")
            val onTape = desk.left[at] * 16_384 * 24
            assertTrue(abs(onTape - (at - desk.limiter - start)) <= 48, "$speed: $onTape")
        }
    }

    private fun steepest(s: FloatArray, from: Int, to: Int) = (from + 1 until to).maxOf { abs(s[it] - s[it - 1]) }

    @Test
    fun nothing_clicks_when_he_grabs_stops_turns_and_lets_go() {
        val desk = Desk()
        tone(desk, 220.0)
        desk.post(SetTapePlaying(true)); desk.run(48_000)
        val usual = steepest(desk.left, 2_000, 40_000)
        var at = 0.0
        desk.post(PullTape(0.0))
        for (speed in listOf(1.0, 0.0, -1.0, 1.0, -.3)) at = drag(desk, speed, 9_600, at)
        desk.post(LetGoOfTape); desk.run(2_000)
        desk.post(PullTape(0.0)); drag(desk, -1.0, 5_000); desk.post(LetGoOfTape)
        desk.run(24_000)
        // A quick finger makes the tone itself steeper, so a little more is allowed than at normal speed.
        val step = steepest(desk.left, 48_000, desk.frame.toInt())
        assertTrue(step < usual * 2, "$step against $usual")
    }

    @Test
    fun notes_go_with_the_tape_too() {
        val desk = Desk()
        val long = GrooveNote(0.0, 16.0, place = KeyPlace(0), velocity = 110)
        desk.post(SetPartNotes(GroovePart.LEAD, PartScore.of(GroovePart.LEAD, GroovePattern(4, listOf(GrooveTake(listOf(long)))), JamKey())), StartJam(false))
        desk.run(5 * bar)
        val here = desk.frame.toInt()
        val normal = pitch(desk.left, here - 24_000, here - 12_000)
        desk.post(PullTape(0.0))
        drag(desk, -2.0, 24_000)
        val back = pitch(desk.left, here + 12_000, here + 23_000)
        assertTrue(abs(back / normal - 2) < .12, "$normal becomes $back")
        assertTrue(desk.left.peak(here + 12_000, here + 23_000) > .02f)
        desk.run(24_000)
        assertTrue(desk.left.peak(desk.frame.toInt() - 4_800, desk.frame.toInt()) < 1e-3f, "and stand still with it")
        desk.post(LetGoOfTape); desk.run(24_000)
        assertTrue(abs(pitch(desk.left, desk.frame.toInt() - 11_000, desk.frame.toInt()) / normal - 1) < .02)
    }

    @Test
    fun ahead_he_hears_what_comes_next() {
        val desk = Desk()
        val notes = listOf(0.0 to 0, 4.0 to 7, 8.0 to 0, 12.0 to 0).map { (beat, up) -> GrooveNote(beat, 4.0, place = KeyPlace(0, up / 7), velocity = 110) }
        desk.post(SetPartNotes(GroovePart.LEAD, PartScore.of(GroovePart.LEAD, GroovePattern(4, listOf(GrooveTake(notes))), JamKey())), StartJam(false))
        desk.run(4 * bar + 72_000) // second round, late in bar 1
        val here = desk.frame.toInt()
        val low = pitch(desk.left, here - 24_000, here - 1_000)
        desk.post(PullTape(0.0))
        val at = drag(desk, 4.0, 14_400)
        drag(desk, 1.0, 14_400, at)
        val now = pitch(desk.left, desk.frame.toInt() - 9_000, desk.frame.toInt() - 1_000)
        assertTrue(abs(now / low - 2) < .1, "the high note of bar 2: $low, $now")
    }

    @Test
    fun without_a_jam_and_with_nonsense_nothing_happens() {
        val desk = Desk()
        desk.post(PullTape(1.0), LetGoOfTape); desk.run(1_000)
        assertFalse(desk.tape.pulled)
        tone(desk, 300.0, bars = 1)
        desk.post(SetTapePlaying(true)); desk.run(10_000)
        desk.post(PullTape(Double.NaN)); desk.run(256)
        assertFalse(desk.tape.pulled)
        desk.post(PullTape(0.0)); desk.run(256)
        for (beats in listOf(1e6, -1e6, 3.0)) { desk.post(PullTape(beats)); desk.run(9_600) }
        assertTrue((0 until desk.frame.toInt()).all { desk.left[it].isFinite() && abs(desk.left[it]) <= 1f })
        desk.post(SetTapeStop(true), SetTapeStop(false)); desk.run(256)
        desk.post(SetTapePlaying(false)); desk.run(1_000)
        assertFalse(desk.tape.pulled || desk.tape.playing)
        assertEquals(120, desk.engine.snapshot.clock.bpm.roundToInt())
    }
}
