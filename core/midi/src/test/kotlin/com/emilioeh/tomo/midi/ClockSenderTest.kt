package com.emilioeh.tomo.midi

import com.emilioeh.tomo.contracts.BeatClock
import kotlin.math.abs
import kotlin.math.roundToLong
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ClockSenderTest {
    private data class SentEvent(val status: Int, val atNanos: Long)

    private class Harness {
        val gate = OutboundGate()
        val sent = ArrayList<SentEvent>()
        val sender = ClockSender(gate) { msg, atNanos ->
            val bytes = msg.copyBytes()
            assertEquals(1, bytes.size)
            sent += SentEvent(bytes[0].toInt() and 0xFF, atNanos)
            true
        }

        fun stepRange(startNanos: Long, endNanos: Long, stepNanos: Long = 10_000_000L) {
            var now = startNanos
            while (now <= endNanos) {
                sender.advance(now)
                now += stepNanos
            }
        }
    }

    @Test
    fun ticks_are_even() {
        val h = Harness()
        val barOne = 1_000_000_000L
        h.sender.onConnected(nowNanos = barOne - 100_000_000L)
        h.sender.setClock(BeatClock(running = true, bpm = 120.0, barOneNanos = barOne), nowNanos = barOne - 100_000_000L)

        // 48,000 ticks at 120 BPM = 1,000 seconds. Step in 10 ms increments until tick 48,000 is emitted.
        val targetEnd = barOne + 1_000_000_000_000L
        var now = barOne - 100_000_000L
        while (now <= targetEnd) {
            h.sender.advance(now)
            now += 10_000_000L
        }

        assertEquals(0xFA, h.sent.first().status)
        assertEquals(barOne, h.sent.first().atNanos)

        val ticks = h.sent.filter { it.status == 0xF8 }
        assertTrue(ticks.size >= 48_001, "Expected at least 48,001 ticks, got ${ticks.size}")

        for (i in 1..48_000) {
            val delta = ticks[i].atNanos - ticks[i - 1].atNanos
            assertTrue(
                delta == 20_833_333L || delta == 20_833_334L,
                "Tick $i delta out of range: $delta ns",
            )
        }

        val errorNs = abs(ticks[48_000].atNanos - targetEnd)
        assertTrue(errorNs < 1_000L, "Expected error < 1 us after 48,000 ticks, got $errorNs ns")
    }

    @Test
    fun start_lands_on_bar_one() {
        // 1. Future barOneNanos: waits until 50 ms before barOne, then sends FA right before F8 at barOne.
        val future = Harness()
        val barOne = 200_000_000L
        future.sender.onConnected(nowNanos = 0L)
        future.sender.setClock(BeatClock(running = true, bpm = 120.0, barOneNanos = barOne), nowNanos = 0L)

        future.sender.advance(149_999_999L)
        assertTrue(future.sent.isEmpty())

        future.sender.advance(150_000_000L)
        assertEquals(
            listOf(SentEvent(0xFA, barOne), SentEvent(0xF8, barOne)),
            future.sent,
        )

        // 2. Past barOneNanos: waits for next bar line (Bar 2 at 2,000 ms for 120 BPM).
        val past = Harness()
        val pastBarOne = 0L
        val nextBar = 2_000_000_000L
        past.sender.onConnected(nowNanos = 500_000_000L)
        past.sender.setClock(BeatClock(running = true, bpm = 120.0, barOneNanos = pastBarOne), nowNanos = 500_000_000L)

        past.sender.advance(1_949_999_999L)
        assertTrue(past.sent.isEmpty())

        past.sender.advance(1_950_000_000L)
        assertEquals(
            listOf(SentEvent(0xFA, nextBar), SentEvent(0xF8, nextBar)),
            past.sent,
        )
    }

    @Test
    fun stop_sends_FC_and_ends_ticks() {
        val h = Harness()
        h.sender.onConnected(0L)
        h.sender.setClock(BeatClock(running = true, bpm = 120.0, barOneNanos = 0L), nowNanos = 0L)
        h.stepRange(0L, 100_000_000L)
        val countBeforeStop = h.sent.size
        assertTrue(countBeforeStop > 1)

        h.sender.setClock(BeatClock(running = false, bpm = 120.0, barOneNanos = 0L), nowNanos = 100_000_000L)
        assertEquals(countBeforeStop + 1, h.sent.size)
        assertEquals(0xFC, h.sent.last().status)

        h.stepRange(110_000_000L, 600_000_000L)
        assertEquals(countBeforeStop + 1, h.sent.size)
    }

    @Test
    fun null_stops_and_sends_FC() {
        val h = Harness()
        h.sender.onConnected(0L)
        h.sender.setClock(BeatClock(running = true, bpm = 120.0, barOneNanos = 0L), nowNanos = 0L)
        h.stepRange(0L, 100_000_000L)
        val countBeforeStop = h.sent.size

        h.sender.setClock(null, nowNanos = 100_000_000L)
        assertEquals(countBeforeStop + 1, h.sent.size)
        assertEquals(0xFC, h.sent.last().status)

        h.stepRange(110_000_000L, 600_000_000L)
        h.sender.setClock(null, nowNanos = 600_000_000L)
        assertEquals(countBeforeStop + 1, h.sent.size)
    }

    @Test
    fun tempo_change_keeps_beat() {
        val h = Harness()
        h.sender.onConnected(0L)
        h.sender.setClock(BeatClock(running = true, bpm = 120.0, barOneNanos = 0L), nowNanos = 0L)
        h.stepRange(0L, 1_000_000_000L)

        // At 1.0 s (beat 2 = 2 beats after bar 1), switch to 130 BPM keeping beat 2 at 1.0 s.
        val newBarOne = (1_000_000_000.0 - 2.0 * (60_000_000_000.0 / 130.0)).roundToLong()
        h.sender.setClock(BeatClock(running = true, bpm = 130.0, barOneNanos = newBarOne), nowNanos = 1_000_000_000L)
        h.stepRange(1_010_000_000L, 3_000_000_000L)

        val ticks = h.sent.filter { it.status == 0xF8 }
        for (i in 1 until ticks.size) {
            val gap = ticks[i].atNanos - ticks[i - 1].atNanos
            assertTrue(gap in 14_000_000L..22_000_000L, "Gap at tick $i out of bounds: $gap ns")
        }

        // After settling (last 10 ticks), spacing matches 130 BPM (19,230,769 ns +/- 1 ns).
        for (i in ticks.size - 10 until ticks.size) {
            val gap = ticks[i].atNanos - ticks[i - 1].atNanos
            assertTrue(gap in 19_230_768L..19_230_770L, "Settled 130 BPM gap unexpected: $gap ns")
        }
    }

    @Test
    fun small_shift_slides_over_one_beat() {
        val h = Harness()
        h.sender.onConnected(0L)
        h.sender.setClock(BeatClock(running = true, bpm = 120.0, barOneNanos = 0L), nowNanos = 0L)
        h.stepRange(0L, 1_000_000_000L)
        val countBeforeShift = h.sent.count { it.status == 0xF8 }
        val shiftNanos = 2_400_000L // +2.4 ms (< 5 ms)

        h.sender.setClock(BeatClock(running = true, bpm = 120.0, barOneNanos = shiftNanos), nowNanos = 1_000_000_000L)
        h.stepRange(1_010_000_000L, 1_700_000_000L)

        val ticks = h.sent.filter { it.status == 0xF8 }
        val firstAfterOldGrid = ((countBeforeShift.toDouble() * 2_500_000_000.0) / 120.0).roundToLong()
        val firstShift = ticks[countBeforeShift].atNanos - firstAfterOldGrid
        assertTrue(firstShift in 99_000L..101_000L, "Expected first slide step ~+0.1 ms, got $firstShift ns")

        val settledIdx = countBeforeShift + ClockSender.TICKS_PER_BEAT - 1
        val settledNewGrid = shiftNanos + ((settledIdx.toDouble() * 2_500_000_000.0) / 120.0).roundToLong()
        assertEquals(settledNewGrid, ticks[settledIdx].atNanos)
    }

    @Test
    fun large_shift_jumps_immediately() {
        val h = Harness()
        h.sender.onConnected(0L)
        h.sender.setClock(BeatClock(running = true, bpm = 120.0, barOneNanos = 0L), nowNanos = 0L)
        h.stepRange(0L, 1_000_000_000L)
        val countBeforeShift = h.sent.count { it.status == 0xF8 }
        val shiftNanos = 10_000_000L // +10 ms (>= 5 ms)

        h.sender.setClock(BeatClock(running = true, bpm = 120.0, barOneNanos = shiftNanos), nowNanos = 1_000_000_000L)
        h.stepRange(1_010_000_000L, 1_200_000_000L)

        val ticks = h.sent.filter { it.status == 0xF8 }
        val expectedNext = shiftNanos + ((countBeforeShift.toDouble() * 2_500_000_000.0) / 120.0).roundToLong()
        assertEquals(expectedNext, ticks[countBeforeShift].atNanos)
    }

    @Test
    fun plug_in_while_playing_joins_on_the_next_bar() {
        val h = Harness()
        h.sender.setClock(BeatClock(running = true, bpm = 120.0, barOneNanos = 0L), nowNanos = 0L)
        h.stepRange(0L, 500_000_000L)
        assertTrue(h.sent.isEmpty())

        h.sender.onConnected(nowNanos = 500_000_000L)
        h.stepRange(510_000_000L, 1_940_000_000L)
        assertTrue(h.sent.isEmpty())

        h.sender.advance(1_950_000_000L)
        assertEquals(
            listOf(SentEvent(0xFA, 2_000_000_000L), SentEvent(0xF8, 2_000_000_000L)),
            h.sent,
        )
    }
}
