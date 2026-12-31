package com.emilioeh.tomo.audio.sampler

import com.emilioeh.tomo.audio.SAMPLE_RATE
import java.nio.ShortBuffer
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame
import kotlin.test.assertTrue

class SplitterTest {
    private val noise = Random(4)

    /** Each sound starts at its second, and dies away over [fade] seconds. */
    private fun recording(seconds: Double, starts: List<Double>, fade: Double, hz: Double = 220.0, floor: Double = .002, channels: Int = 1, soft: Set<Int> = emptySet()): SampleEdits {
        val frames = (seconds * SAMPLE_RATE).toInt()
        val pcm = ShortBuffer.allocate(frames * channels)
        for (f in 0 until frames) {
            val t = f.toDouble() / SAMPLE_RATE
            var value = floor * (noise.nextDouble() * 2 - 1)
            starts.forEachIndexed { i, at ->
                if (t >= at) value += (if (i in soft) .1 else .6) * minOf(1.0, (t - at) / .004) * exp(-(t - at) / fade) * sin(2 * PI * hz * (1 + i * .3) * (t - at))
            }
            repeat(channels) { pcm.put((value.coerceIn(-1.0, 1.0) * 32_767).toInt().toShort()) }
        }
        return SampleEdits(Sound(pcm, channels, frames))
    }

    private fun assertNear(wanted: List<Double>, cuts: List<Int>) {
        assertEquals(wanted.size, cuts.size, "wanted $wanted, cut at ${cuts.map { it / 48_000.0 }}")
        wanted.zip(cuts).forEach { (at, cut) -> assertTrue(cut / 48_000.0 - at in -.02..(.004), "$at was cut at ${cut / 48_000.0}") }
    }

    @Test
    fun a_cut_lies_right_before_every_sound() {
        for (channels in 1..2) assertNear(listOf(1.1, 2.4, 3.05), recording(4.0, listOf(.05, 1.1, 2.4, 3.05), .12, channels = channels).cutsAtSounds(15))
    }

    @Test
    fun drums_that_ring_into_each_other_are_told_apart_and_soft_ones_too() {
        val starts = List(8) { .01 + it * .25 }
        assertNear(starts.drop(1), recording(2.0, starts, .06, hz = 90.0, soft = setOf(1, 3, 5, 7)).cutsAtSounds(15))
    }

    @Test
    fun one_wave_of_a_low_voice_or_bass_is_no_sound_of_its_own() {
        fun string(hz: Double, begins: List<Double>): SampleEdits {
            val pcm = ShortBuffer.allocate(96_000)
            for (f in 0 until 96_000) {
                val t = f / 48_000.0
                val since = t - (begins.lastOrNull { it <= t } ?: 0.0)
                pcm.put((exp(-since * 1.5) * (1..8).sumOf { k -> sin(2 * PI * hz * k * since + k) / k } * 5_000).toInt().toShort())
            }
            return SampleEdits(Sound(pcm, 1, 96_000))
        }
        for (hz in listOf(41.2, 55.0, 82.4, 110.0)) {
            assertEquals(emptyList(), string(hz, listOf(0.0)).cutsAtSounds(15), "$hz")
        }
    }

    @Test
    fun one_long_note_and_silence_stay_whole() {
        assertEquals(emptyList(), recording(3.0, listOf(.02), 5.0).cutsAtSounds(15))
        assertEquals(emptyList(), recording(3.0, emptyList(), 1.0, floor = 0.0).cutsAtSounds(15))
        assertEquals(emptyList(), recording(3.0, emptyList(), 1.0, floor = .0005).cutsAtSounds(15))
    }

    @Test
    fun with_little_room_the_clearest_sounds_win() {
        val starts = listOf(.05, .5, 1.0, 1.5)
        assertNear(listOf(.5, 1.5), recording(2.0, starts, .05, soft = setOf(2)).cutsAtSounds(2))
        assertEquals(emptyList(), recording(2.0, starts, .05).cutsAtSounds(0))
    }

    @Test
    fun no_cut_clicks_and_all_pieces_together_are_the_whole_recording() {
        val whole = recording(2.0, List(4) { .01 + it * .5 }, .2).copy(start = 200, end = 95_000, reversed = true, normalized = true)
        for (cuts in listOf(whole.cutsAtSounds(15), whole.evenCuts(4))) {
            assertEquals(3, cuts.size)
            val pieces = whole.pieces(cuts)
            assertEquals(4, pieces.size)
            assertEquals(200, pieces.first().start)
            assertEquals(95_000, pieces.last().end)
            pieces.zipWithNext().forEach { (a, b) -> assertEquals(a.end, b.start) }
            pieces.forEach { assertSame(whole.sound, it.sound); assertTrue(it.reversed && it.normalized) }
            cuts.forEach { assertTrue(abs(whole.sound.pcm.get(it).toInt()) < 1_400, "${whole.sound.pcm.get(it)}") }
        }
    }

    @Test
    fun even_pieces_keep_the_beat() {
        val whole = recording(2.0, listOf(.0), 5.0)
        for (n in listOf(2, 4, 8)) whole.evenCuts(n).forEachIndexed { i, cut -> assertTrue(abs(cut - 96_000.0 * (i + 1) / n) <= 48, "$n pieces: $cut") }
        val short = recording(.12, listOf(.0), 1.0)
        assertEquals(1, short.evenCuts(8).size, "not into crumbs")
    }
}
