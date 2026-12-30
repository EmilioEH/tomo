package com.emilioeh.tomo.audio.tape

import com.emilioeh.tomo.audio.SetDelays
import com.emilioeh.tomo.audio.SetRunning
import com.emilioeh.tomo.audio.check.tapAlong
import com.emilioeh.tomo.contracts.DrumVoice
import com.emilioeh.tomo.contracts.PlayGesture.Drum
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DelayFixTest {
    /** Plays the FM-1 exactly when he hears each beat, and gives where the notes went on tape. */
    private fun onTheHeardBeat(outMs: Double, inMs: Double, trim: Int = 0, hidden: Double = 0.0): List<Int> {
        val desk = Desk(outMs = outMs, fm1LateMs = inMs)
        desk.post(SetDelays(trim, hidden), SetRunning(true), SetRecordSource(RecordSource.FM1_ONLY))
        desk.run(256)
        // Beats are heard this many frames after 0, on the clock on the wall.
        val beat = desk.engine.snapshot.clock.let { ((it.barOneNanos - 1_000_000_000_000L) * 48 / 1_000_000 + (trim + hidden) * 48).toLong() }
        desk.fm1 = { frame -> if ((frame - beat).mod(24_000L) < 400) .5f else 0f }
        desk.run(96_000)
        desk.post(TapTrack(0))
        desk.run(96_000 * 7)
        val tape = desk.tapeOf(0)
        return onsets({ tape[it] / 16_384f }, tape.size)
    }

    private fun assertOnBeat(found: List<Int>, what: String, many: IntRange = 15..17) {
        assertTrue(found.size in many, "$what: $found")
        found.forEach { val off = (it + 12_000).mod(24_000) - 12_000; assertTrue(abs(off) <= 48, "$what: $off frames off") }
    }

    @Test
    fun fm1_note_played_on_the_heard_beat_lands_within_1_ms() {
        for (out in listOf(5.0, 34.6, 90.0, 200.0)) for (into in listOf(5.0, 23.0, 60.0)) assertOnBeat(onTheHeardBeat(out, into), "out $out, in $into")
    }

    @Test
    fun trim_and_the_hidden_part_move_it() {
        assertOnBeat(onTheHeardBeat(34.6, 6.0, trim = 22), "trim")
        assertOnBeat(onTheHeardBeat(34.6, 6.0, trim = 22, hidden = 11.6), "trim and hidden")
    }

    @Test
    fun inside_sounds_shift_by_output_only() {
        for (out in listOf(0.0, 40.0, 150.0)) {
            val desk = Desk(outMs = out)
            desk.post(SetDelays(20, 0.0), TapTrack(0))
            desk.run(256)
            val made = desk.frame - 256 + 96_000 // where bar 1 is made
            val heard = made + ((out + 20) * 48).toLong() + desk.limiter // what he hears as bar 1, and taps along with
            desk.runTo(heard + 48_000)
            desk.play(Drum(DrumVoice.KICK))
            val played = desk.frame
            desk.run(96_000 * 5)
            val tape = desk.tapeOf(0)
            val found = onsets({ tape[it] / 16_384f }, tape.size, loud = .002f).single()
            assertTrue(abs(found - 48_000 - (played - heard - 48_000)) <= 60, "out $out: $found")
        }
    }

    @Test
    fun a_bounce_of_the_fm1_starts_on_its_bar_one() {
        for ((outMs, inMs) in listOf(0.0 to 0.0, 40.0 to 12.0, 90.0 to 25.0)) {
            val desk = Desk(outMs = outMs, fm1LateMs = inMs)
            var beat = Long.MAX_VALUE
            desk.fm1 = { frame -> if (frame >= beat && (frame - beat) % 24_000L < 400) .5f else 0f }
            desk.run(48_000)
            check(desk.engine.startFm1Bounce(1, 120.0))
            desk.post(StartJam(countIn = false))
            desk.run(256)
            beat = desk.engine.snapshot.clock.let { (it.barOneNanos - 1_000_000_000_000L) * 48 / 1_000_000 }
            desk.run(96_000 * 2)
            val pass = kotlin.test.assertNotNull(desk.engine.finishFm1Bounce())
            val all = java.nio.ShortBuffer.allocate(pass.frames * 2)
            pass.read(0, all, pass.frames)
            assertOnBeat(onsets({ all.get(it * 2) / 32_768f }, pass.frames), "$outMs ms out, $inMs ms in", 3..5)
        }
    }

    @Test
    fun both_sources_on_one_track_line_up() {
        val desk = Desk(outMs = 50.0, fm1LateMs = 12.0)
        desk.post(SetRunning(true))
        desk.run(256)
        val at = desk.frame + 96_000 * 4 + 40_000
        desk.fm1 = { frame -> if (frame in at until at + 400) .5f else 0f }
        desk.run(48_000)
        desk.post(TapTrack(0))
        desk.runTo(at + 24_000) // the FM-1 at one moment, the phone half a second later
        val phone = desk.frame
        desk.play(Drum(DrumVoice.KICK))
        desk.run(96_000 * 6)
        val tape = desk.tapeOf(0)
        val found = onsets({ tape[it] / 16_384f }, tape.size, loud = .002f, quiet = 6_000)
        assertEquals(2, found.size, "$found")
        assertTrue(abs((found[1] - found[0]) - (phone - at)) <= 60, "$found")
    }

    @Test
    fun delay_changing_mid_recording_does_not_tear() {
        val desk = Desk(outMs = 40.0, fm1LateMs = 8.0)
        desk.fm1 = { frame -> (.4 * kotlin.math.sin(frame * 2 * Math.PI * 200 / 48_000)).toFloat() }
        desk.post(SetRunning(true))
        desk.run(48_000)
        desk.post(TapTrack(0))
        desk.run(96_000 * 3)
        assertEquals(LoopState.RECORDING, desk.loop(0).state)
        desk.outMs = 55.0
        desk.run(24_000)
        desk.outMs = 30.0
        desk.run(96_000 * 4)
        val tape = desk.tapeOf(0)
        val step = (2_000 until tape.size - 2_000).maxOf { abs(tape[it] - tape[it - 1]) }
        assertTrue(step < .4 * 16_384 * 2 * Math.PI * 200 / 48_000 * 1.1, "$step")
    }

    // --- Tap along ---

    private val beat = 500_000_000L
    private fun late(vararg ms: Int) = ms.mapIndexed { i, late -> 7_000_000_000L + i * beat + late * 1_000_000L }

    @Test
    fun tap_along_ignores_two_wild_taps() {
        val result = tapAlong(late(20, 24, 160, 22, 21, -140, 25, 23), 7_000_000_000L, 120.0)
        assertEquals(6, result.usable)
        assertTrue(result.trimMs!! in 22..23)
    }

    @Test
    fun fewer_than_5_usable_taps_change_nothing() {
        assertNull(tapAlong(late(20, 24, 22, 21), 7_000_000_000L, 120.0).trimMs)
        assertNull(tapAlong(late(-200, 150, 20, 90, -100, 24, 22, 200), 7_000_000_000L, 120.0).trimMs)
        assertEquals(80, tapAlong(late(120, 121, 119, 120, 122, 120), 7_000_000_000L, 120.0).trimMs, "never more than 80")
    }
}
