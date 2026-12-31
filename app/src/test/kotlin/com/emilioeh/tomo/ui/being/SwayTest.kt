package com.emilioeh.tomo.ui.being

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Tomo's sense of time, by the numbers. */
class SwayTest {
    private val sway = Sway()
    private val frame = 1 / 60f

    /** The moments, in seconds, at which it turns round. */
    private fun turns(seconds: Double, energy: Float = .9f, beat: (Double) -> Double, bpm: (Double) -> Double): List<Double> {
        val turns = mutableListOf<Double>()
        var before = sway.side(0f)
        var way = 0f
        repeat((seconds * 60).toInt()) { i ->
            val at = i / 60.0
            sway.go(frame, beat(at), bpm(at), energy)
            val now = sway.side(0f)
            val step = now - before
            if (step * way < 0) turns += at
            if (step != 0f) way = step
            before = now
        }
        return turns
    }

    @Test
    fun it_goes_over_and_back_in_two_beats_and_never_runs_ahead() {
        for (bpm in listOf(60, 84, 96, 120)) {
            val turns = turns(20.0, beat = { it * bpm / 60 }, bpm = { bpm.toDouble() }).filter { it > 4 }
            val beats = turns.map { it * bpm / 60 }
            assertTrue(beats.zipWithNext().all { (a, b) -> abs(b - a - 1) < .06 }, "one turn a beat at $bpm: $beats")
            val late = turns.map { it - Math.round(it * bpm / 60) * 60.0 / bpm }
            assertTrue(late.all { it in .0.. .08 }, "a touch behind at $bpm: $late")
        }
    }

    @Test
    fun fast_music_gets_a_step_in_two_beats() {
        val turns = turns(20.0, beat = { it * 170 / 60 }, bpm = { 170.0 }).filter { it > 4 }.map { it * 170 / 60 }
        assertTrue(turns.zipWithNext().all { (a, b) -> abs(b - a - 2) < .1 }, "$turns")
    }

    /** A dragged tape, another part or a new tempo: it hurries or waits, and never turns back or jumps. */
    @Test
    fun whatever_the_song_does_it_flows_on() {
        repeat(300) { sway.go(frame, it / 60.0 * 1.6, 96.0, 1f) }
        var before = sway.at
        fun on(beat: Double, bpm: Double) {
            sway.go(frame, beat, bpm, 1f)
            val went = sway.at - before
            assertTrue(went > 0 && went < 1.7 * bpm.coerceAtLeast(96.0) / 60 / 60, "$went at $beat")
            before = sway.at
        }
        repeat(300) { on(40.7 + it / 60.0 * 1.6, 96.0) }
        repeat(120) { on((60 - it / 30.0), 96.0) }
        repeat(300) { on(it / 60.0 * 2, 120.0) }
        val beat = 299 / 60.0 * 2
        assertEquals(0.0, (beat - sway.at + 1).mod(2.0) - 1, .15, "and then it fits again")
    }

    @Test
    fun it_grows_and_settles_slowly() {
        var most = 0f
        var before = 0f
        fun go(seconds: Int, beat: Boolean, energy: Float) = repeat(seconds * 60) {
            sway.go(frame, if (beat) it / 60.0 * 1.6 else -1.0, 96.0, energy)
            most = maxOf(most, abs(sway.much - before))
            before = sway.much
        }
        go(1, true, 1f)
        assertTrue(sway.much in .4f.. .95f, "${sway.much} after a second")
        go(4, true, 1f)
        assertEquals(1f, sway.much, .03f)
        go(1, false, 0f)
        assertTrue(sway.much > .25f, "it does not just stop: ${sway.much}")
        go(6, false, 0f)
        assertTrue(sway.still)
        assertTrue(most < .025f, "$most between two pictures")
    }

    /** With no beat to go by, for example when only the FM-1 plays, it finds the time by itself. */
    @Test
    fun without_a_beat_it_leans_into_what_it_hears() {
        for (every in listOf(.52, .6, .7)) {
            val one = Sway()
            var next = 0.3
            val off = mutableListOf<Double>()
            var before = one.at
            repeat(60 * 30) { i ->
                val at = i / 60.0
                if (at >= next) {
                    one.hear(.8f)
                    next += every
                    if (at > 20) off += abs(one.at - Math.round(one.at))
                }
                one.go(frame, -1.0, 96.0, .8f)
                assertTrue(one.at > before)
                before = one.at
            }
            assertTrue(off.average() < .16, "a hit every $every seconds: ${off.average()} of a step away")
        }
    }
}
