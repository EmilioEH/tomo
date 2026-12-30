package com.emilioeh.tomo.audio.groove

import com.emilioeh.tomo.audio.SetTempo
import com.emilioeh.tomo.audio.peak
import com.emilioeh.tomo.audio.tape.Desk
import com.emilioeh.tomo.audio.tape.GoRound
import com.emilioeh.tomo.audio.tape.SetLoopBars
import com.emilioeh.tomo.audio.tape.onsets
import com.emilioeh.tomo.contracts.DrumVoice
import com.emilioeh.tomo.contracts.GrooveNote
import com.emilioeh.tomo.contracts.GroovePart
import com.emilioeh.tomo.contracts.GroovePattern
import com.emilioeh.tomo.contracts.GrooveTake
import com.emilioeh.tomo.contracts.JamKey
import com.emilioeh.tomo.contracts.KeyPlace
import java.util.Random
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class FirstTakeTest {
    private val kick = GrooveNote(0.0, .1, drum = DrumVoice.KICK)
    private val hat = GrooveNote(0.0, .1, drum = DrumVoice.CLOSED_HAT)
    private val from = 7_000_000_000L
    private fun at(seconds: Double) = from + (seconds * 1e9).toLong()

    /** Beats at [bpm] as he would play them, and where he stops. */
    private fun played(bpm: Double, beats: List<Double>, stop: Double, note: GrooveNote = kick, others: GrooveNote = hat): FirstLoop {
        val take = FirstTake(GroovePart.DRUMS)
        beats.forEachIndexed { i, beat -> take.down(1, if (i == 0 || beat % 4.0 == 0.0) note else others, at(beat * 60 / bpm)) }
        return take.finish(at(stop * 60 / bpm))!!
    }

    @Test
    fun his_playing_sets_length_and_tempo() {
        val rock = listOf(0.0, .5, 1.0, 1.5, 2.0, 2.5, 3.0, 3.5)
        for (bpm in listOf(72.0, 96.0, 123.0, 150.0)) for (off in listOf(-.1, 0.0, .15, .5)) {
            val loop = played(bpm, rock + rock.map { it + 4 }, 8 + off)
            // Two slow bars and four quick ones are the same loop, and nobody can hear which one he counted.
            val twice = loop.bars / 2.0
            assertTrue(twice in listOf(.5, 1.0, 2.0) && (twice == 1.0 || bpm !in 90.0..130.0), "$bpm, stopped $off beats off: ${loop.bars} bars")
            assertTrue(abs(loop.bpm / twice - bpm) < bpm * .01, "$bpm, stopped $off beats off: ${loop.bpm}")
            assertTrue(loop.notes.size == 16 && loop.notes.zip(rock + rock.map { it + 4 }).all { (a, b) -> abs(a.beat / twice - b) < .05 })
            assertTrue(abs(loop.barOneNanos - at(8 * 60 / bpm)) < 30_000_000, "the next round begins where he meant it")
        }
    }

    @Test
    fun a_shaky_hand_still_loops_in_time_and_no_note_is_moved() {
        val dice = Random(11)
        var good = 0
        repeat(200) {
            val bpm = 70 + dice.nextDouble() * 90
            val shape = listOf(listOf(0.0, .75, 1.5, 2.0, 2.75, 3.5), listOf(0.0, 1.0, 1.5, 2.5, 3.0), listOf(0.0, 2 / 3.0, 1.0, 5 / 3.0, 2.0, 8 / 3.0, 3.0, 11 / 3.0))[it % 3]
            val beats = (shape + shape.map { b -> b + 4 }).mapIndexed { i, b -> if (i == 0) 0.0 else b + dice.nextGaussian() * .012 * bpm / 60 }
            val loop = played(bpm, beats, 8 + dice.nextGaussian() * .04 * bpm / 60)
            val round = loop.bars * 240 / loop.bpm
            if (abs(round - 480 / bpm) < .04) good++
            val spaces = loop.notes.zipWithNext { a, b -> (b.beat - a.beat) * 60 / loop.bpm }
            val his = beats.zipWithNext { a, b -> (b - a) * 60 / bpm }
            assertTrue(spaces.zip(his).all { (a, b) -> abs(a - b) < 1e-6 }, "the time between his notes stays his")
        }
        assertTrue(good >= 180, "$good of 200 loops are within 40 ms")
    }

    /** The same drum every time, so that nothing tells the first beat from the last. */
    @Test
    fun one_drum_struck_evenly_is_a_loop_too() {
        val dice = Random(5)
        for ((name, shape) in listOf("four" to listOf(0.0, 1.0, 2.0, 3.0), "eight" to List(8) { it / 2.0 }, "two bars" to List(8) { it * 1.0 }, "a gap" to listOf(0.0, 1.0, 2.0, 2.5, 3.0))) for (lands in listOf(false, true)) {
            var good = 0
            repeat(100) {
                val bpm = 75 + dice.nextDouble() * 70
                val long = if (shape.last() > 4) 8.0 else 4.0
                val beats = (shape + if (lands) listOf(long) else emptyList()).mapIndexed { i, b -> if (i == 0) 0.0 else b + dice.nextGaussian() * .012 * bpm / 60 }
                val stop = long + if (lands) (.2 + .2 * dice.nextDouble()) * bpm / 60 else dice.nextGaussian() * .04 * bpm / 60
                val loop = played(bpm, beats, stop, others = kick)
                if (abs(loop.bars * 240 / loop.bpm - long * 60 / bpm) < .05) good++
            }
            assertTrue(good >= 95, "$name, ${if (lands) "with the one again" else "stopped on the one"}: $good of 100")
        }
    }

    @Test
    fun a_last_hit_on_the_one_is_the_first_one_again() {
        val loop = played(100.0, listOf(0.0, 1.0, 1.5, 2.0, 3.0, 4.0), 4.7)
        assertEquals(1, loop.bars)
        assertTrue(abs(loop.bpm - 100) < .5 && loop.notes.size == 5 && loop.oneIsPlayed)
    }

    @Test
    fun a_free_rhythm_is_as_long_as_he_says() {
        val loop = played(60.0, listOf(0.0, .31, 1.93, 2.02), 3.1)
        assertTrue(abs(loop.bars * 240 / loop.bpm - 3.1) < .03, "${loop.bars} bars at ${loop.bpm}")
        val two = played(60.0, listOf(0.0, .9), 5.0)
        assertTrue(abs(two.bars * 240 / two.bpm - 5) < 1e-6 && two.bpm in 60.0..200.0)
        assertTrue(two.oneIsPlayed.not())
    }

    @Test
    fun under_a_bar_it_repeats_until_it_is_one() {
        val loop = played(60.0, listOf(0.0, .4), .8)
        assertTrue(abs(loop.bars * 240 / loop.bpm - 1.6) < 1e-6)
        assertEquals(listOf(0.0, 1.0, 2.0, 3.0), loop.notes.map { kotlin.math.round(it.beat * 1_000) / 1_000 }.sorted())
    }

    @Test
    fun it_waits_and_nothing_played_is_nothing() {
        val take = FirstTake(GroovePart.BASS)
        assertTrue(take.waiting && take.seconds(at(100.0)) == 0.0 && !take.full(at(100.0)))
        assertNull(take.finish(at(9.0)))
        val low = GrooveNote(0.0, 0.0, place = KeyPlace(0, -2))
        take.down(1, low, at(0.0)); take.up(1, at(.4)); take.down(2, low, at(1.0))
        assertTrue(!take.waiting && !take.full(at(15.9)) && take.full(at(16.0)))
        val loop = take.finish(at(2.0))!!
        assertEquals(2, loop.notes.size)
        assertTrue(abs(loop.notes[0].beats * 60 / loop.bpm - .4) < 1e-6 && abs(loop.notes[1].beats * 60 / loop.bpm - 1.0) < 1e-6, "as long as he held them")
        assertTrue((60..64).all { bars -> played(60.0, listOf(0.0, 3.0, 9.0), bars / 4.0).bpm in 60.0..200.0 })
    }

    // --- Going round ---

    private fun score(vararg beats: Double, bars: Int = 1) = PartScore.of(GroovePart.DRUMS, GroovePattern(bars, listOf(GrooveTake(beats.map { kick.copy(beat = it) }))), JamKey())

    @Test
    fun it_goes_on_from_where_he_stopped_without_a_gap() {
        for (late in listOf(0.0, .03, .12)) {
            val desk = Desk(outMs = 40.0)
            desk.run(9_600)
            val pressed = desk.nanos
            desk.post(SetPartNotes(GroovePart.DRUMS, score(0.0, 2.0)), GoRound(100.0, 1, pressed - (late * 1e9).toLong(), oneIsPlayed = false))
            val at = desk.frame.toInt()
            desk.run(400_000)
            assertEquals(2, desk.tape.loopBars)
            assertEquals(100.0, desk.engine.snapshot.clock.bpm, .01)
            val found = onsets({ desk.left[at + it] }, 390_000, loud = .05f, quiet = 9_000)
            val missed = (late * 48_000).toInt()
            assertTrue(abs(found[0] - desk.limiter) < 200, "the one comes at once: $found")
            for (i in 1..5) assertTrue(abs(found[i] - (i * 57_600 - missed + desk.limiter)) < 200, "$late s late, and from then on in time: $found")
        }
    }

    @Test
    fun a_one_he_just_played_is_not_struck_twice_and_an_early_stop_waits() {
        val desk = Desk()
        desk.post(SetPartNotes(GroovePart.DRUMS, score(0.0)), GoRound(120.0, 1, desk.nanos - 100_000_000, oneIsPlayed = true))
        desk.run(80_000)
        assertTrue(desk.left.peak(0, 80_000) < .001f)
        val soon = Desk()
        soon.post(SetPartNotes(GroovePart.DRUMS, score(0.0)), GoRound(120.0, 1, soon.nanos + 100_000_000, oneIsPlayed = false))
        val at = soon.frame.toInt()
        soon.run(30_000)
        assertTrue(abs(onsets({ soon.left[at + it] }, 29_000, loud = .01f).single() - 4_800 - soon.limiter) < 200)
    }

    @Test
    fun a_jam_that_goes_already_keeps_its_tempo() {
        val desk = Desk()
        desk.post(SetTempo(90.0), SetLoopBars(4), SetPartNotes(GroovePart.DRUMS, score(0.0)), com.emilioeh.tomo.audio.tape.StartJam(false))
        desk.run(1_000)
        desk.post(GoRound(150.0, 1, desk.nanos, false)); desk.run(1_000)
        assertTrue(abs(desk.engine.snapshot.clock.bpm - 90) < .1 && desk.tape.loopBars == 4)
    }
}
