package com.emilioeh.tomo.audio.check

import java.util.Random
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class GapMeterTest {
    private val rate = 44_100
    private val block = 441

    private class Heard(val result: GapResult, val oldCount: Int)

    /**
     * Sound as Android hands it over: made by a clock that is [ppm] fast, passed on in lumps of [lump] frames, and
     * read by Tomo in blocks of 10 ms. The moment each block sounded comes from stamps four times a second that are
     * a little off, smoothed the way `FrameClock` does it. [lostAt] says when (s) 10 ms went missing.
     */
    private fun listen(seconds: Int, ppm: Double, lump: Int, lostAt: List<Double> = emptyList(), lostFrames: Int = 441, seed: Long = 1, stampJitterMs: Double = 0.5): Heard {
        val random = Random(seed)
        val real = rate * (1 + ppm / 1e6)
        val meter = GapMeter(rate, seconds + 5)
        val old = DropoutMeter(rate)
        // The moment, in seconds, when received frame number [frame] sounded.
        fun soundedAt(frame: Long): Double {
            var made = frame
            for (at in lostAt) if (made / real >= at) made += lostFrames
            return made / real
        }
        var clockFrame = 0L
        var clockAt = 0.0
        var nextStamp = 0.0
        var known = false
        var stepped = 0
        for (k in 0L until seconds.toLong() * rate / block) {
            val end = (k + 1) * block
            val lumpEnd = ceil(end / lump.toDouble()).toLong() * lump
            val arrived = soundedAt(lumpEnd) + 0.003 + abs(random.nextGaussian()) * 0.0002
            if (arrived >= nextStamp) {
                nextStamp = arrived + 0.25
                val stampAt = soundedAt(lumpEnd) + random.nextGaussian() * stampJitterMs / 1_000
                val error = stampAt - (clockAt + (lumpEnd - clockFrame) / rate.toDouble())
                stepped = if (error > 0.003) maxOf(stepped, 0) + 1 else if (error < -0.003) minOf(stepped, 0) - 1 else 0
                clockAt = if (!known || abs(error) > 0.02 || abs(stepped) == 3) stampAt else stampAt - error + error / 5
                if (abs(stepped) == 3) stepped = 0
                clockFrame = lumpEnd
                known = true
            }
            val sounded = clockAt + (k * block - clockFrame) / rate.toDouble()
            val start = 5_000_000_000L
            meter.add(block, start + (sounded * 1e9).toLong(), start + (arrived * 1e9).toLong())
            old.onBlock(block, start + (arrived * 1e9).toLong())
        }
        return Heard(assertNotNull(meter.result()), old.dropouts)
    }

    /** The first run on a real Fold and FM-1 counted 14 gaps and +2010 ppm in 68 seconds. */
    @Test
    fun lumps_that_do_not_fit_the_blocks_are_not_gaps() {
        for (lump in listOf(224, 440, 448, 880, 896, 1_024)) for (ppm in listOf(-1_500.0, 0.0, 700.0, 2_000.0)) {
            val heard = listen(seconds = 68, ppm = ppm, lump = lump)
            assertEquals(0, heard.result.gaps, "lumps of $lump at $ppm ppm")
            assertEquals(ppm, assertNotNull(heard.result.ppm), 60.0, "lumps of $lump")
        }
        assertTrue(listen(68, 700.0, 440).oldCount >= 10, "the old meter was fooled by this")
    }

    @Test
    fun real_gaps_are_counted_and_leave_the_speed_alone() {
        for (lump in listOf(440, 448, 880)) {
            val every5s = List(12) { 5.3 + it * 5.0 }
            val heard = listen(seconds = 68, ppm = 700.0, lump = lump, lostAt = every5s).result
            assertEquals(12, heard.gaps, "lumps of $lump")
            assertEquals(120.0, heard.lostMs, 25.0)
            assertEquals(700.0, assertNotNull(heard.ppm), 250.0)
        }
        val one = listen(seconds = 600, ppm = -400.0, lump = 448, lostAt = listOf(321.4)).result
        assertEquals(1, one.gaps)
        assertEquals(-400.0, assertNotNull(one.ppm), 20.0)
    }

    @Test
    fun ten_steady_minutes_have_no_gaps() {
        for (jitter in listOf(0.5, 1.5)) for (seed in 1L..5L) {
            val heard = listen(seconds = 600, ppm = 1_000.0, lump = 440, seed = seed, stampJitterMs = jitter).result
            assertEquals(0, heard.gaps, "stamps $jitter ms off, seed $seed")
        }
    }

    @Test
    fun says_how_long_sound_waits_before_tomo_gets_it() {
        val heard = listen(seconds = 68, ppm = 700.0, lump = 440).result
        assertTrue(heard.waitLowMs in 1.0..5.0, "${heard.waitLowMs}")
        assertTrue(heard.waitHighMs in 11.0..18.0, "${heard.waitHighMs}")
        assertEquals(0.0, heard.waitGrewMs, 1.5)
        assertTrue(heard.unsteadyMs < 2.5, "${heard.unsteadyMs}")
    }

    @Test
    fun too_little_sound_gives_nothing() {
        val meter = GapMeter(rate, 20)
        assertNull(meter.result())
        repeat(300) { meter.add(block, it * 10_000_000L, it * 10_000_000L + 13_000_000) }
        assertNull(meter.result())
    }
}
