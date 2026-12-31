package com.emilioeh.tomo.groove

import com.emilioeh.tomo.Rig
import com.emilioeh.tomo.audio.tape.LoopState
import com.emilioeh.tomo.contracts.FirmwareId
import com.emilioeh.tomo.contracts.GroovePart
import com.emilioeh.tomo.contracts.SessionStore
import com.emilioeh.tomo.fakes.InMemorySessionStore
import com.emilioeh.tomo.tape.beatsIn
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest

/** In an empty jam nothing counts him in: his first note begins it, and his playing says how long and how fast it is. */
@OptIn(ExperimentalCoroutinesApi::class)
class FirstTakeInTheAppTest {
    private fun test(body: suspend TestScope.() -> Unit) = runTest(UnconfinedTestDispatcher()) { body() }
    private fun TestScope.tomo(sessions: SessionStore = InMemorySessionStore(), firmware: FirmwareId? = null) =
        Rig(backgroundScope, UnconfinedTestDispatcher(testScheduler), sessions, firmware = firmware).also { it.model.groove.choose(GroovePart.DRUMS) }

    private val Rig.groove get() = model.groove
    private val Rig.ui get() = groove.state.value
    private fun Rig.record() = groove.record(phone.nanos)

    /** Plays [pad] at each of these seconds from now on, and stops the take at [stop]. */
    private fun Rig.take(vararg at: Double, stop: Double, pad: (Int) -> Int = { it % 2 }) {
        val zero = phone.nanos
        fun until(seconds: Double) { while (phone.nanos - zero < seconds * 1e9) { phone.run(.002); model.look() } }
        at.forEachIndexed { i, seconds ->
            until(seconds)
            groove.padDown(5, pad(i), phone.nanos)
            until(seconds + .06)
            groove.padUp(5, phone.nanos)
        }
        until(stop)
        record()
        run(.05)
    }

    /** A bar and a bit at 100 beats a minute, by feel. */
    private val beat = doubleArrayOf(0.0, .61, .9, 1.19, 1.82, 2.1)

    @Test
    fun his_playing_makes_the_length_and_the_speed() = test {
        val tomo = tomo()
        tomo.record()
        assertTrue(tomo.ui.recording && tomo.ui.waiting)
        tomo.run(3.0)
        assertTrue(tomo.ui.waiting, "it has all the time in the world")
        assertFalse(tomo.tape.playing || tomo.phone.metronome || tomo.phone.clock.running, "nothing counts him in")
        tomo.take(*beat, stop = 2.44)
        assertFalse(tomo.ui.recording || tomo.ui.waiting || tomo.ui.first)
        assertTrue(tomo.tape.playing, "it goes round at once")
        assertFalse(tomo.model.ui.value.metronome)
        val bpm = tomo.phone.clock.bpm
        assertEquals(100.0, bpm, 1.5)
        assertEquals(bpm, tomo.model.ui.value.tempo, .01) // the sound counts in whole frames
        assertEquals(1, tomo.ui.of(GroovePart.DRUMS).bars)
        val kept = tomo.ui.of(GroovePart.DRUMS).timing.notes.map { it.beat * 60 / bpm }.sorted()
        assertEquals(beat.size, kept.size)
        assertTrue(kept.zip(beat.toList()).all { (a, b) -> abs(a - b) < .004 }, "played ${beat.toList()}, kept $kept")
        val heard = (tomo.phone.nanos - tomo.phone.clock.barOneNanos - 22_000_000L) / 1e9
        assertEquals(2.49, heard.mod(4 * 60 / bpm) + 4 * 60 / bpm, .08, "it goes on where he is")
    }

    /** A busy phone may tell Tomo about a touch much later. What counts is when his finger came down. */
    @Test
    fun a_touch_that_comes_in_late_is_kept_where_it_was() = test {
        val tomo = tomo()
        tomo.record()
        for ((i, late) in listOf(0.0, .0, .4, 1.0).withIndex()) {
            val touched = tomo.phone.nanos
            tomo.run(late)
            tomo.groove.padDown(5, 0, touched)
            tomo.groove.padUp(5, touched + 50_000_000)
            while (tomo.phone.nanos - touched < (if (i == 3) 1.0 else .6) * 1e9) tomo.phone.run(.002)
        }
        tomo.groove.record(tomo.phone.nanos - 400_000_000)
        assertEquals(100.0, tomo.model.ui.value.tempo, 1.5)
        assertEquals(4, tomo.ui.of(GroovePart.DRUMS).count)
    }

    @Test
    fun without_a_note_it_is_taken_back() = test {
        val tomo = tomo()
        tomo.record()
        tomo.run(1.0)
        tomo.record()
        tomo.run(.2)
        assertFalse(tomo.ui.recording || tomo.tape.playing || tomo.ui.hasNotes)
        assertEquals(96, tomo.model.ui.value.bpm)
    }

    @Test
    fun undo_and_play_it_again_at_another_speed() = test {
        val tomo = tomo()
        tomo.record()
        tomo.take(*beat, stop = 2.44)
        tomo.groove.undo()
        tomo.run(.2)
        assertFalse(tomo.tape.playing, "nothing is left to go round")
        tomo.record()
        assertTrue(tomo.ui.waiting, "so it waits for him again")
        tomo.take(0.0, .5, 1.0, 1.5, stop = 2.02)
        assertEquals(120.0, tomo.phone.clock.bpm, 2.0)
    }

    @Test
    fun another_part_while_it_waits() = test {
        val tomo = tomo()
        tomo.record()
        tomo.groove.choose(GroovePart.LEAD)
        assertTrue(tomo.ui.recording && tomo.ui.waiting)
        tomo.take(0.0, .5, 1.0, 1.5, stop = 2.0)
        assertEquals(listOf(0, 0, 0, 4), GroovePart.entries.take(4).map { tomo.ui.of(it).count })
    }

    @Test
    fun the_second_part_goes_by_the_first() = test {
        val tomo = tomo()
        tomo.record()
        tomo.take(*beat, stop = 2.44)
        val bpm = tomo.phone.clock.bpm
        tomo.groove.choose(GroovePart.BASS)
        tomo.record()
        assertTrue(tomo.ui.recording && !tomo.ui.waiting)
        assertFalse(tomo.model.ui.value.metronome, "his drums are there to play to")
        tomo.run(1.0)
        tomo.record()
        assertEquals(bpm, tomo.phone.clock.bpm)
    }

    @Test
    fun with_the_click_on_it_counts_in_as_always() = test {
        val tomo = tomo()
        tomo.model.setMetronome(true)
        tomo.record()
        assertFalse(tomo.ui.waiting)
        tomo.run(.1)
        assertTrue(tomo.tape.playing)
        assertTrue(tomo.tape.beatsIn((tomo.phone.nanos - tomo.phone.clock.barOneNanos) * tomo.phone.clock.bpm / 60e9)!! < 0)
    }

    @Test
    fun it_ends_by_itself_before_it_gets_too_long() = test {
        val tomo = tomo()
        tomo.record()
        tomo.groove.padDown(1, 0, tomo.phone.nanos)
        tomo.groove.padUp(1, tomo.phone.nanos)
        tomo.run(17.0)
        assertFalse(tomo.ui.recording)
        assertTrue(tomo.tape.playing)
    }

    @Test
    fun the_exact_speed_is_saved_and_comes_back() = test {
        val store = InMemorySessionStore()
        val tomo = tomo(store)
        tomo.record()
        tomo.take(*beat, stop = 2.44)
        val bpm = tomo.phone.clock.bpm
        testScheduler.advanceTimeBy(5_000)
        val next = tomo(store)
        next.model.jams.takeLastJam()
        next.run(.2)
        assertEquals(bpm, next.phone.clock.bpm)
        assertEquals(tomo.ui.of(GroovePart.DRUMS).book.now, next.ui.of(GroovePart.DRUMS).book.now)
    }

    @Test
    fun the_sound_itself_waits_for_him_too() = test {
        val tomo = tomo()
        tomo.groove.setKeepsSound(true)
        tomo.record()
        tomo.run(1.0)
        assertEquals(LoopState.WAITING, tomo.tape.loops[0].state)
        assertFalse(tomo.tape.playing)
        tomo.take(*beat, stop = 2.44)
        tomo.run(.5)
        assertEquals(LoopState.PLAYING, tomo.tape.loops[0].state)
        assertEquals(tomo.phone.clock.bpm, tomo.model.ui.value.tempo)
        assertEquals(100.0, tomo.model.ui.value.tempo, 3.0)
    }

    @Test
    fun the_fm1s_keys_begin_it_too() = test {
        val tomo = tomo(firmware = FirmwareId.MELODEE)
        tomo.record()
        // Channel 2 is its bass, so that is what he means.
        tomo.link.pressKey(2, 36, 100, tomo.phone.nanos)
        assertEquals(GroovePart.BASS, tomo.groove.part)
        assertFalse(tomo.ui.waiting)
        tomo.run(.5)
        tomo.link.pressKey(2, 36, 0, tomo.phone.nanos)
        tomo.run(1.5)
        tomo.record()
        assertEquals(1, tomo.ui.of(GroovePart.BASS).count)
        tomo.run(.1)
        assertTrue(tomo.tape.playing)
    }

    @Test
    fun strings_are_kept_and_a_strum_counts_as_one() = test {
        val tomo = tomo()
        tomo.groove.choose(GroovePart.RHYTHM)
        tomo.record()
        val zero = tomo.phone.nanos
        for (strum in 0 until 4) for (string in 0 until 5) {
            while (tomo.phone.nanos - zero < (strum * .6 + string * .04) * 1e9) tomo.phone.run(.002)
            tomo.groove.strum(1L, string + 4, tomo.phone.nanos)
        }
        while (tomo.phone.nanos - zero < 2.42e9) tomo.phone.run(.002)
        tomo.record()
        assertEquals(20, tomo.ui.of(GroovePart.RHYTHM).count)
        tomo.run(.1)
        assertEquals(100.0, tomo.phone.clock.bpm, 1.5)
    }

    @Test
    fun the_tape_goes_with_his_finger_and_then_back_on_the_beat() = test {
        val tomo = tomo()
        tomo.record()
        tomo.take(*beat, stop = 2.44)
        tomo.run(1.0)
        tomo.model.tape.pull(0.0)
        tomo.run(.1)
        assertTrue(tomo.tape.pulled)
        repeat(20) { tomo.model.tape.pull(-it * .1); tomo.run(.05) }
        assertTrue(tomo.tape.beatsBehind > 2.5, "it ran backwards while the beat went on: ${tomo.tape.beatsBehind}")
        tomo.model.tape.letGoOfTape()
        tomo.run(1.0)
        assertFalse(tomo.tape.pulled)
        assertEquals(0.0, tomo.tape.beatsBehind, .001)
    }
}
