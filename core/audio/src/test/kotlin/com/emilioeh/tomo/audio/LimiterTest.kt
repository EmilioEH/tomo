package com.emilioeh.tomo.audio

import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class LimiterTest {
    private fun limit(input: Take, block: Int = 128): Take {
        val limiter = Limiter()
        val left = input.left.copyOf()
        val right = input.right.copyOf()
        for (at in 0 until input.frames step block) {
            val l = left.copyOfRange(at, at + block)
            val r = right.copyOfRange(at, at + block)
            limiter.process(l, r, block)
            l.copyInto(left, at)
            r.copyInto(right, at)
        }
        return Take(left, right)
    }

    @Test
    fun limiter_never_passes_minus_1_dBFS() {
        val random = Random(1)
        // Full-scale noise, noise four times over, and lone spikes out of silence.
        for (kind in 0..2) {
            val input = Take(
                FloatArray(128 * 2_000) { i -> if (kind < 2) (random.nextFloat() * 2 - 1) * (1 + 3 * kind) else if (i % 997 == 0) 3f else 0f },
                FloatArray(128 * 2_000) { if (kind < 2) (random.nextFloat() * 2 - 1) * (1 + 3 * kind) else 0f },
            )
            val out = limit(input)
            assertTrue(out.left.peak() <= 0.8913f && out.right.peak() <= 0.8913f, "kind $kind: ${out.left.peak()} ${out.right.peak()}")
            assertTrue(out.left.peak() > 0.7f, "it holds back, it does not mute")
        }
    }

    @Test
    fun quiet_sound_only_comes_later() {
        val input = Take(FloatArray(12_800) { (0.8 * sin(2 * PI * 300 * it / RATE)).toFloat() }, FloatArray(12_800) { 0.1f })
        val delay = Limiter().delayFrames
        val out = limit(input)
        assertTrue(delay in 1..240, "short enough to play live: $delay")
        for (i in delay until input.frames) {
            assertEquals(input.left[i - delay], out.left[i], 1e-6f)
            assertEquals(input.right[i - delay], out.right[i], 1e-6f)
        }
    }

    @Test
    fun a_loud_low_tone_stays_a_clean_tone() {
        // Six dB too loud. A limiter that follows the wave itself would turn this into a buzz.
        val input = FloatArray(128 * 750) { (1.8 * sin(2 * PI * 220 * it / RATE)).toFloat() }
        val out = limit(Take(input, input)).left
        val from = 48_000
        val tone = out.strengthAt(220.0, from, out.size)
        val buzz = listOf(660.0, 1_100.0, 1_540.0).sumOf { out.strengthAt(it, from, out.size) }
        assertTrue(buzz < tone * 0.02, "buzz ${buzz / tone}")
    }

    @Test
    fun it_lets_go_after_a_loud_moment() {
        val input = FloatArray(128 * 375) { ((if (it < 4_800) 3.0 else 0.5) * sin(2 * PI * 500 * it / RATE)).toFloat() }
        val out = limit(Take(input, input)).left
        assertEquals(0.5f, out.peak(out.size - 4_800, out.size), 0.01f)
    }
}
