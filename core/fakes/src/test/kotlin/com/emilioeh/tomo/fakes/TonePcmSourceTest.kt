package com.emilioeh.tomo.fakes

import java.nio.ShortBuffer
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class TonePcmSourceTest {
    @Test
    fun tone_source_reads_the_same_in_any_block_size() {
        val tone = TonePcmSource(997.0, channels = 2, frames = 5_000)
        val whole = tone.all(blockFrames = 5_000)

        for (block in listOf(1, 7, 128, 256, 4_999)) {
            assertContentEquals(whole, tone.all(block), "block of $block")
        }
    }

    @Test
    fun it_is_the_tone_it_says_it_is() {
        val tone = TonePcmSource(1_000.0, channels = 1, frames = 48_000).all()

        val risingCrossings = (1 until tone.size).count { tone[it - 1] < 0 && tone[it] >= 0 }
        assertEquals(1_000, risingCrossings, "one per wave", absoluteTolerance = 1)
        assertTrue(tone.maxOf { abs(it.toInt()) } in 16_000..16_500, "half of full scale")
    }

    @Test
    fun stops_at_the_end_and_when_the_buffer_is_full() {
        val tone = TonePcmSource(440.0, channels = 2, frames = 100)

        assertEquals(10, tone.read(90, ShortBuffer.allocate(400), 50))
        assertEquals(0, tone.read(100, ShortBuffer.allocate(400), 50))
        val small = ShortBuffer.allocate(5)
        assertEquals(2, tone.read(0, small, 50), "only whole frames")
        assertEquals(4, small.position())
    }

    private fun assertEquals(expected: Int, actual: Int, message: String, absoluteTolerance: Int) =
        assertTrue(abs(expected - actual) <= absoluteTolerance, "$message: expected about $expected, was $actual")
}
