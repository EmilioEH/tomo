package com.emilioeh.tomo.midi

import com.emilioeh.tomo.contracts.BeatClock
import kotlin.math.abs
import kotlin.math.roundToLong
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** All at 120 beats a minute, 24 ticks a beat, unless a test says otherwise. */
class ClockFollowerTest {
    private var clock: BeatClock? = null
    private val history = mutableListOf<BeatClock?>()
    private val follower = ClockFollower {
        clock = it
        history += it
    }

    /** When the next tick is due. */
    private var due = 1_000_000_000L

    private fun ticks(count: Int, bpm: Double = 120.0, shake: () -> Long = { 0L }) = repeat(count) {
        follower.onMessage(0xF8, -1, -1, due + shake())
        due += (2.5e9 / bpm).roundToLong()
    }

    private fun send(status: Int, data1: Int = -1, data2: Int = -1) = follower.onMessage(status, data1, data2, due - 5 * MS)
    private val now get() = assertNotNull(clock)
    private fun assertNear(expected: Long, actual: Long, within: Long = MS / 100) =
        assertTrue(abs(expected - actual) <= within, "expected $expected, got $actual, ${(actual - expected) / 1e6} ms off")

    @Test
    fun ticks_alone_never_run() {
        ticks(480)
        assertEquals(120.0, now.bpm, 0.1)
        assertTrue(history.none { it!!.running })
    }

    @Test
    fun start_then_first_tick_is_bar_one() {
        ticks(100)
        send(0xFA)
        assertFalse(now.running)
        val barOne = due
        ticks(1)
        assertTrue(now.running)
        assertNear(barOne, now.barOneNanos)
        ticks(500)
        assertNear(barOne, now.barOneNanos)
    }

    @Test
    fun start_with_no_ticks_before_it() {
        send(0xFA)
        val barOne = due
        ticks(4)
        assertTrue(now.running)
        assertNear(barOne, now.barOneNanos)
    }

    @Test
    fun start_that_begins_its_ticks_afresh() {
        ticks(100)
        due -= 11 * MS
        send(0xFA)
        val barOne = due
        ticks(1)
        assertNear(barOne, now.barOneNanos)
        assertEquals(120.0, now.bpm, 0.01)
        ticks(200)
        assertNear(barOne, now.barOneNanos)
    }

    @Test
    fun song_position_and_continue() {
        ticks(100)
        send(0xF2, 20, 0)
        send(0xFB)
        val next = due
        ticks(1)
        assertTrue(now.running)
        assertNear(next - 2_500 * MS, now.barOneNanos)

        // The high half of the number counts too: 1 * 128 + 2 sixteenths.
        send(0xFC)
        send(0xF2, 2, 1)
        send(0xFB)
        val later = due
        ticks(1)
        assertNear(later - 130 * 125 * MS, now.barOneNanos)
    }

    @Test
    fun stop_keeps_position_for_continue() {
        ticks(50)
        send(0xFA)
        ticks(48)
        send(0xFC)
        assertFalse(now.running)
        ticks(77) // Melodee ticks on while it stands still
        assertFalse(now.running)
        send(0xFB)
        val next = due
        ticks(1)
        assertTrue(now.running)
        assertNear(next - 1_000 * MS, now.barOneNanos)

        send(0xFC)
        send(0xFA)
        val again = due
        ticks(1)
        assertNear(again, now.barOneNanos)
    }

    @Test
    fun jitter_is_smoothed() {
        for (seed in 1..20) {
            follower.reset()
            val random = Random(seed)
            val shake = { random.nextLong(-3 * MS, 3 * MS + 1) }
            ticks(200, shake = shake)
            send(0xFA)
            val barOne = due
            history.clear()
            ticks(2_000, shake = shake)
            val bpms = history.map { it!!.bpm }
            assertTrue(bpms.all { abs(it - 120.0) < 0.2 }, "seed $seed: ${bpms.min()} to ${bpms.max()}")
            // Where the beat is right now, not where Bar 1 was 40 seconds ago.
            val beats = (due - now.barOneNanos) * now.bpm / 60e9
            assertEquals((due - barOne) / 500e6, beats, 0.004, "seed $seed")
        }
    }

    @Test
    fun real_tempo_change_is_followed_within_2_beats() {
        for (shaking in listOf(false, true)) {
            for (to in listOf(140.0, 100.0, 60.0, 200.0)) {
                follower.reset()
                val random = Random(3)
                val shake = { if (shaking) random.nextLong(-MS, MS + 1) else 0L }
                send(0xFA)
                ticks(240, shake = shake)
                ticks(48, to, shake)
                assertEquals(to, now.bpm, if (shaking) 1.0 else 0.2)
                assertTrue(now.running)
                // It did not lose count: this is the start of beat 13.
                val beats = (due - now.barOneNanos) * now.bpm / 60e9
                assertEquals(12.0, beats, 0.02, "to $to, shaking $shaking")
            }
        }
    }

    @Test
    fun ticks_stop_for_1_second() {
        send(0xFA)
        ticks(100)
        val last = due - (2.5e9 / 120).roundToLong()
        follower.checkStillTicking(last + 999 * MS)
        assertTrue(now.running)
        follower.checkStillTicking(last + 1_000 * MS)
        assertFalse(now.running)
        assertEquals(120.0, now.bpm, 0.1)
    }

    @Test
    fun a_missing_tick_alone_changes_nothing() {
        send(0xFA)
        val barOne = due
        ticks(100)
        due += (2.5e9 / 120).roundToLong()
        ticks(100)
        assertTrue(history.all { it!!.running })
        assertNear(barOne, now.barOneNanos, 50_000)
        assertEquals(120.0, now.bpm, 0.01)
    }

    @Test
    fun a_late_tick_is_not_a_missing_one() {
        send(0xFA)
        val barOne = due
        ticks(100)
        ticks(1) { 20 * MS }
        ticks(200)
        assertNear(barOne, now.barOneNanos, 50_000)
    }

    @Test
    fun steady_clock_is_told_twice_a_second_not_at_every_tick() {
        send(0xFA)
        ticks(100)
        history.clear()
        ticks(480)
        assertTrue(history.size in 15..25, "${history.size}")
    }

    @Test
    fun reset_says_there_is_no_clock() {
        ticks(50)
        follower.reset()
        assertNull(clock)
        assertFalse(follower.isRunning)
    }

    @Test
    fun any_order_of_messages_is_safe() {
        val random = Random(12)
        repeat(300_000) {
            due += random.nextLong(0, if (random.nextInt(50) == 0) 2_000 * MS else 40 * MS)
            val status = listOf(0xF8, 0xF8, 0xF8, 0xF8, 0xFA, 0xFB, 0xFC, 0xF2)[random.nextInt(8)]
            follower.onMessage(status, random.nextInt(128), random.nextInt(128), due)
            if (random.nextInt(20) == 0) follower.checkStillTicking(due)
            clock?.let { assertTrue(it.bpm in 19.9..400.1, "${it.bpm}") }
        }
    }

    private companion object {
        const val MS = 1_000_000L
    }
}
