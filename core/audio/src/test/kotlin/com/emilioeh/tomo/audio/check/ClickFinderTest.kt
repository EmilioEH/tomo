package com.emilioeh.tomo.audio.check

import java.util.Random
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ClickFinderTest {
    private val rate = 48_000
    private val noiseRms = 0.01
    private val oneMs = rate / 1000

    /** Clicks start at 0.7 s and come every half second, each a little off the grid. */
    private val sent = List(20) { 33_600 + it * 24_000 + it * 37 }

    private fun noise(seconds: Double, seed: Long = 1) = Random(seed).let { r ->
        FloatArray((seconds * rate).toInt()) { (r.nextGaussian() * noiseRms).toFloat() }
    }

    private fun FloatArray.addClicks(at: List<Int>, rms: Double) = apply {
        val length = CLICK_MS * oneMs
        for (start in at) for (i in 0 until length) this[start + i] += (rms * 1.414 * sin(2 * PI * 3_000 * i / rate)).toFloat()
    }

    private fun assertWithinOneMs(expected: List<Int>, found: List<Int>) {
        assertEquals(expected.size, found.size, "found $found")
        expected.zip(found).forEach { (e, f) -> assertTrue(abs(e - f) <= oneMs, "click at $e was found at $f") }
    }

    @Test
    fun finds_20_clicks_in_noise() {
        for (seed in 1L..10L) {
            val heard = noise(11.0, seed).addClicks(sent, rms = noiseRms * 10) // 20 dB above
            assertWithinOneMs(sent, findOnsets(heard, rate))
        }
    }

    @Test
    fun no_clicks_means_none_found() {
        for (seed in 1L..10L) assertEquals(emptyList(), findOnsets(noise(11.0, seed), rate))
        assertEquals(emptyList(), findOnsets(FloatArray(rate), rate), "pure silence")
        assertEquals(emptyList(), findOnsets(FloatArray(0), rate))
    }

    @Test
    fun a_steady_hum_or_offset_is_not_a_click() {
        val hum = FloatArray(11 * rate) { (0.2 + 0.1 * sin(2 * PI * 50 * it / rate)).toFloat() }
        assertEquals(emptyList(), findOnsets(hum, rate))

        val quietNoise = noise(11.0)
        for (i in hum.indices) hum[i] += quietNoise[i]
        assertWithinOneMs(sent, findOnsets(hum.addClicks(sent, noiseRms * 10), rate, highPassHz = 1_000.0))
    }

    @Test
    fun finds_notes_that_ring_on_at_44100() {
        val r = 44_100
        val starts = List(20) { 20_000 + it * 22_050 }
        val audio = FloatArray(12 * r)
        for (s in starts) for (i in 0 until r) {
            if (s + i < audio.size) audio[s + i] += (0.3 * exp(-i / (0.15 * r)) * sin(2 * PI * 261.6 * i / r)).toFloat()
        }
        val hiss = Random(3)
        for (i in audio.indices) audio[i] += (hiss.nextGaussian() * 0.001).toFloat()

        val found = findOnsets(audio, r)

        assertEquals(20, found.size, "found $found")
        starts.zip(found).forEach { (e, f) -> assertTrue(abs(e - f) <= r / 1000, "note at $e was found at $f") }
    }

    /** Half a second apart, on a clock that has been running for a while. */
    private val sentNanos = List(20) { 9_000_000_000 + it * 500_000_000L }
    private fun ms(value: Double) = (value * 1e6).toLong()

    @Test
    fun delay_is_the_middle_of_the_clicks_that_agree() {
        for (truth in listOf(50.0, -30.0)) {
            val heard = sentNanos.mapIndexed { i, at -> at + ms(truth + (i % 3) * 0.2) }
            val someMissing = (heard.drop(2) + (sentNanos[0] + ms(187.0))).sorted() // two lost, one cough

            val delay = assertNotNull(measureDelay(sentNanos, someMissing, -100..400))

            assertEquals(18, delay.heard)
            assertEquals(20, delay.sent)
            assertEquals(listOf(1, 2), delay.missed)
            assertEquals(truth + 0.2, delay.medianMs, 0.2)
            assertTrue(delay.spreadMs < 1.0)
        }
    }

    @Test
    fun sounds_that_do_not_agree_give_no_delay() {
        val random = Random(5)
        val coughs = List(25) { 9_000_000_000 + ms(random.nextDouble() * 10_000) }.sorted()

        assertNull(measureDelay(sentNanos, coughs))
        assertNull(measureDelay(sentNanos, emptyList()))
        assertNull(measureDelay(emptyList(), coughs))
    }

    private companion object {
        const val CLICK_MS = 3
    }
}
