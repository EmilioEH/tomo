package com.emilioeh.tomo.audio

import com.emilioeh.tomo.audio.tape.Desk
import com.emilioeh.tomo.audio.tape.LoopState
import com.emilioeh.tomo.audio.tape.TapTrack
import com.emilioeh.tomo.audio.tape.onsets
import com.emilioeh.tomo.contracts.BeatClock
import com.emilioeh.tomo.contracts.DrumVoice
import com.emilioeh.tomo.contracts.PlayGesture.Drum
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class FollowTest {

    /** A kick on the first beat of each of four bars. */
    private fun withLoop(desk: Desk) {
        val pcm = object : com.emilioeh.tomo.contracts.PcmSource {
            override val channels = 2
            override val frames = 384_000
            override fun read(startFrame: Int, dest: java.nio.ShortBuffer, frameCount: Int): Int {
                for (i in 0 until frameCount) repeat(2) { dest.put(if ((startFrame + i) % 384_000 < 300) 8_000 else if ((startFrame + i) % 96_000 < 300) 3_000 else 0) }
                return frameCount
            }
        }
        assertTrue(desk.engine.loadTrack(0, pcm, 4, 120.0, .8f, false, 1f, hasPhone = true, hasFm1 = false))
        desk.run(256)
    }

    private val Desk.clock get() = engine.snapshot.clock

    /** How far Tomo's beat is from the other clock's at this moment, in ms, going by when both are heard. */
    private fun apart(desk: Desk, bpm: Double, barOne: Long): Double {
        val mine = (desk.nanos - desk.clock.barOneNanos) * desk.clock.bpm / 60e9
        return (mine - (desk.nanos - barOne) * bpm / 60e9) * 60e3 / bpm
    }

    @Test
    fun ticks_without_start_do_not_start_the_tape() {
        val desk = Desk()
        withLoop(desk)
        repeat(20) { desk.post(Follow(BeatClock(false, 124.0, desk.nanos))); desk.run(4_800) }
        assertFalse(desk.clock.running || desk.tape.playing)
    }

    @Test
    fun stays_within_5_ms_for_30_minutes() {
        val desk = Desk(outMs = 35.0)
        desk.keepsSound = false
        withLoop(desk)
        // Its clock is 1,500 ppm off, and what it calls bar 1 trembles by up to 2 ms.
        val real = 120.0 * 1.0015
        val barOne = desk.nanos + 3_000_000
        val random = kotlin.random.Random(2)
        desk.post(Follow(BeatClock(true, real, barOne)))
        desk.run(4_800)
        var worst = 0.0
        repeat(3_600) {
            val now = desk.nanos
            val guess = real + random.nextDouble(-.02, .02)
            val since = (now - barOne) * real / guess + random.nextDouble(-2e6, 2e6)
            desk.post(Follow(BeatClock(true, guess, now - since.toLong())))
            desk.run(24_000)
            worst = maxOf(worst, abs(apart(desk, real, barOne)))
        }
        assertTrue(worst < 5, "$worst ms apart")
        assertTrue(desk.tape.playing)
    }

    @Test
    fun a_start_plays_from_bar_one_on_its_beat() {
        val desk = Desk(outMs = 40.0)
        withLoop(desk)
        val barOne = desk.nanos + 10_000_000
        desk.post(Follow(BeatClock(false, 120.0, 0)))
        desk.run(1_024)
        desk.post(Follow(BeatClock(true, 120.0, barOne)))
        desk.run(48_000)
        assertTrue(desk.tape.playing)
        assertTrue(abs(apart(desk, 120.0, barOne)) < 1)
        assertTrue(abs((desk.clock.barOneNanos - barOne) / 1e6) < 1)
    }

    @Test
    fun sync_bar_1_starts_or_moves_the_bar() {
        val desk = Desk()
        withLoop(desk)
        desk.post(Follow(BeatClock(false, 120.0, 0)))
        desk.run(24_000)
        val tap = desk.nanos
        desk.post(SyncBarOne(tap))
        desk.run(24_000)
        assertTrue(desk.tape.playing && desk.clock.running)
        assertTrue(abs(desk.clock.barOneNanos - tap) < 2_000_000)
        repeat(10) { desk.post(Follow(BeatClock(false, 120.0, 0))); desk.run(4_800) }
        assertTrue(desk.clock.running, "ticks go on, and so does the tape")
        val again = desk.nanos
        desk.post(SyncBarOne(again))
        desk.run(4_800)
        assertTrue(abs(desk.clock.barOneNanos - again) < 2_000_000)
    }

    @Test
    fun song_position_wraps_to_the_loop() {
        val desk = Desk()
        withLoop(desk)
        val at = desk.frame.toInt()
        desk.post(Follow(BeatClock(true, 120.0, desk.nanos - 5 * 2_000_000_000L))) // five bars back, so this is bar 2
        desk.run(96_000 * 4 - 1_000)
        val found = onsets({ desk.left[at + it] }, 96_000 * 4 - 1_000, loud = .05f)
        assertEquals(4, found.size, "$found")
        val loud = found.map { desk.left.peak(at + it, at + it + 400) }
        assertEquals(3, loud.indexOf(loud.max()), "the loud one is bar 1, three bars away: $loud")
    }

    @Test
    fun fm1_stop_stops_the_tape_and_keeps_the_place() {
        val desk = Desk()
        withLoop(desk)
        val barOne = desk.nanos
        desk.post(Follow(BeatClock(true, 120.0, barOne)))
        desk.run(96_000 * 2 + 48_000)
        desk.post(Follow(BeatClock(false, 120.0, barOne)))
        desk.run(48_000)
        assertFalse(desk.clock.running || desk.tape.playing)
        assertEquals(LoopState.PLAYING, desk.loop(0).state)
        // Continue comes with a bar 1 that lies as far back as it had played.
        val again = desk.nanos - 5_000_000_000L
        desk.post(Follow(BeatClock(true, 120.0, again)))
        val at = desk.frame.toInt()
        desk.run(96_000 * 2)
        val found = onsets({ desk.left[at + it] }, 96_000 * 2, loud = .05f)
        assertTrue(abs(found.first() - 48_000) < 600, "half a bar was left: $found")
    }

    @Test
    fun clock_lost_mid_recording_keeps_the_recording() {
        val desk = Desk()
        desk.post(Follow(BeatClock(true, 120.0, desk.nanos)))
        desk.run(1_024)
        desk.post(TapTrack(1))
        desk.run(96_000)
        assertEquals(LoopState.RECORDING, desk.loop(1).state)
        desk.play(Drum(DrumVoice.KICK))
        desk.run(48_000)
        desk.post(Follow(BeatClock(false, 120.0, 0)))
        desk.run(2_048)
        assertEquals(LoopState.PLAYING, desk.loop(1).state)
        assertTrue(desk.tapeOf(1).any { abs(it.toInt()) > 1_000 })
        desk.post(Follow(null)); desk.run(256)
        assertFalse(desk.clock.running)
    }

    @Test
    fun back_to_its_own_tempo_afterwards() {
        val desk = Desk(bpm = 96.0)
        desk.post(Follow(BeatClock(true, 140.0, desk.nanos)))
        desk.run(1_024)
        assertTrue(abs(desk.clock.bpm - 140) < 1)
        desk.post(SetTempo(100.0)); desk.run(256)
        assertTrue(abs(desk.clock.bpm - 140) < 1, "the FM-1 leads")
        desk.post(Follow(null)); desk.run(256)
        assertEquals(100.0, desk.clock.bpm)
    }
}
