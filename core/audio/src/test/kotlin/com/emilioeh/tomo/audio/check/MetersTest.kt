package com.emilioeh.tomo.audio.check

import java.util.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MetersTest {
    private val block = 441
    private val rate = 44_100

    /** Feeds blocks as a phone would see them: up to [jitterMs] late, from a clock that is [ppm] fast. */
    private fun feed(
        seconds: Int,
        ppm: Double,
        jitterMs: Double = 3.0,
        startNanos: Long = 77_000_000_000,
        skip: Set<Int> = emptySet(),
        onBlock: (frames: Int, nanos: Long) -> Unit,
    ) {
        val random = Random(11)
        val blockNanos = block / (rate * (1 + ppm / 1e6)) * 1e9
        for (i in 1..(seconds * rate / block)) {
            if (i in skip) continue
            onBlock(block, startNanos + (i * blockNanos + random.nextDouble() * jitterMs * 1e6).toLong())
        }
    }

    @Test
    fun drift_of_plus_and_minus_1500_ppm_is_measured_within_20_ppm() {
        for (ppm in listOf(-1_500.0, -400.0, 0.0, 400.0, 1_500.0)) {
            val meter = DriftMeter(rate)
            var frames = 0L
            feed(seconds = 60, ppm = ppm) { count, nanos ->
                frames += count
                meter.add(frames, nanos)
            }
            assertEquals(ppm, assertNotNull(meter.ppm), 20.0)
        }
    }

    @Test
    fun too_little_time_gives_no_drift() {
        val meter = DriftMeter(rate)
        var frames = 0L
        assertNull(meter.ppm)
        feed(seconds = 5, ppm = 400.0) { count, nanos -> frames += count; meter.add(frames, nanos) }
        assertNull(meter.ppm)
    }

    @Test
    fun drift_starts_over_after_a_pause() {
        val meter = DriftMeter(rate)
        var frames = 0L
        feed(seconds = 30, ppm = 900.0) { count, nanos -> frames += count; meter.add(frames, nanos) }
        feed(seconds = 60, ppm = 900.0, startNanos = 777_000_000_000) { count, nanos -> frames += count; meter.add(frames, nanos) }
        assertEquals(900.0, assertNotNull(meter.ppm), 20.0)
    }

    @Test
    fun drift_between_two_clocks() {
        assertEquals(1_000.0, ppmBetween(fast = 1_500.0, slow = 500.0), 1.0)
        assertEquals(0.0, ppmBetween(300.0, 300.0), 1e-9)
    }

    @Test
    fun a_missing_block_counts_as_one_dropout() {
        for (ppm in listOf(-1_500.0, 0.0, 1_500.0)) {
            val meter = DropoutMeter(rate)
            feed(seconds = 30, ppm = ppm, skip = setOf(1_234)) { count, nanos -> meter.onBlock(count, nanos) }
            meter.finish()
            assertEquals(1, meter.dropouts, "at $ppm ppm")
            assertEquals(10.0, meter.lostMs, 4.0)
        }
    }

    @Test
    fun late_blocks_and_drift_are_not_dropouts() {
        for (ppm in listOf(-1_500.0, 1_500.0)) {
            val meter = DropoutMeter(rate)
            feed(seconds = 600, ppm = ppm, jitterMs = 9.0) { count, nanos -> meter.onBlock(count, nanos) }
            meter.finish()
            assertEquals(0, meter.dropouts, "at $ppm ppm")
        }
    }

    @Test
    fun three_gaps_far_apart_are_three() {
        val meter = DropoutMeter(rate)
        feed(seconds = 30, ppm = 400.0, skip = setOf(500, 1_500, 2_900)) { count, nanos -> meter.onBlock(count, nanos) }
        meter.finish()
        assertEquals(3, meter.dropouts)
    }
}
