package com.emilioeh.tomo.audio

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.log2
import kotlin.math.sin
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Plays a tone into [RingInput] as the FM-1 would, from a clock that is a little off, and listens to what comes out. */
private class Cable(val rate: Int, ppm: Double, val channels: Int = 2, val hz: Double = 1_000.0, val blockFrames: Int = rate / 100) {
    val input = RingInput().apply { open(rate, channels) }
    private val real = rate * (1 + ppm / 1e6)
    private val block = ShortArray(blockFrames * channels)
    private var sent = 0L
    private var made = 0L
    var refused = 0
    var silent = 0
    val left = FloatArray(PIECE)
    val right = FloatArray(PIECE)

    /** How late the block that starts at this time arrives, in seconds. */
    var late: (Double) -> Double = { 0.0 }

    fun run(seconds: Double, onPiece: (Double) -> Unit = {}) {
        val end = made + (seconds * SAMPLE_RATE).toLong()
        while (made < end) {
            val now = made.toDouble() / SAMPLE_RATE
            while (true) {
                val ends = (sent + blockFrames) / real
                if (ends + late(sent / real) > now) break
                for (i in 0 until blockFrames) {
                    val v = (sin(2 * PI * hz * (sent + i) / rate) * 16_000).toInt().toShort()
                    for (c in 0 until channels) block[i * channels + c] = if (c < 2) v else 32_767
                }
                refused += blockFrames - input.write(block, blockFrames, 1_000_000_000L + (sent / real * 1e9).toLong())
                sent += blockFrames
            }
            if (!input.render(left, right, 128)) silent += 128
            onPiece(now)
            made += 128
        }
    }
}

class RingInputTest {
    /** The pitch from the times at which the wave goes up through zero. */
    private class Pitch {
        private var last = 0f
        private var first = -1.0
        private var latest = 0.0
        private var count = 0
        private var frame = 0L
        fun add(sound: FloatArray, frames: Int) {
            for (i in 0 until frames) {
                if (last < 0 && sound[i] >= 0) {
                    val at = frame + i - sound[i] / (sound[i] - last).toDouble()
                    if (first < 0) first = at else count++
                    latest = at
                }
                last = sound[i]
            }
            frame += frames
        }
        fun take(): Double = (count * SAMPLE_RATE / (latest - first)).also { first = latest; count = 0 }
    }

    @Test
    fun thirty_minutes_at_plus_and_minus_1500_ppm() {
        for (ppm in listOf(1_500.0, -1_500.0)) {
            val cable = Cable(44_100, ppm)
            cable.run(1.0)
            cable.silent = 0
            cable.run(1_800.0)
            assertEquals(0, cable.silent, "never empty at $ppm")
            assertEquals(0, cable.refused, "never full at $ppm")
        }
    }

    @Test
    fun pitch_stays_steady() {
        for (ppm in listOf(1_500.0, -1_500.0, 445.0)) {
            val cable = Cable(44_100, ppm)
            val pitch = Pitch()
            cable.run(1.0)
            val heard = ArrayList<Double>()
            repeat(120) {
                cable.run(1.0) { pitch.add(cable.left, 128) }
                heard += pitch.take()
            }
            val cents = 1_200 * log2(heard.max() / heard.min())
            assertTrue(cents < 3, "$ppm ppm moves the pitch by $cents cents")
            assertTrue(abs(heard.last() / (1_000 * (1 + ppm / 1e6)) - 1) < 1e-4, "and ends on the right one")
        }
    }

    @Test
    fun late_blocks_of_up_to_40_ms_are_hidden() {
        val random = Random(4)
        val cable = Cable(44_100, 445.0)
        cable.run(20.0)
        cable.silent = 0
        var most = 0f
        cable.run(.1)
        var last = cable.left[127]
        cable.late = { if (random.nextInt(20) == 0) .040 else random.nextDouble() * .008 }
        cable.run(60.0) {
            for (i in 0 until 128) {
                most = maxOf(most, abs(cable.left[i] - last))
                last = cable.left[i]
            }
        }
        assertEquals(0, cable.silent)
        assertEquals(1, cable.input.starts)
        assertTrue(most < .5f * 2 * PI.toFloat() * 1_000 / SAMPLE_RATE * 1.05f, "no step between two samples is bigger than the tone's own: $most")
    }

    @Test
    fun a_longer_gap_fades_instead_of_clicking() {
        val cable = Cable(44_100, 0.0, hz = 200.0)
        val out = ArrayList<Float>()
        cable.late = { if (it in 2.0..2.3) 2.3 - it + .01 else 0.0 }
        cable.run(4.0) { for (i in 0 until 128) out += cable.left[i] }
        assertTrue(cable.silent > 1_000)
        val sound = out.toFloatArray()
        val usual = (SAMPLE_RATE until SAMPLE_RATE + 9_600).maxOf { abs(sound[it] - sound[it - 1]) }
        val worst = (SAMPLE_RATE until sound.size).maxOf { abs(sound[it] - sound[it - 1]) }
        assertTrue(worst < usual * 1.6f, "$worst against $usual")
        assertTrue(sound.peak(sound.size - 9_600) > .4f, "and it comes back")
    }

    @Test
    fun `48_kHz_input_works`() {
        val cable = Cable(48_000, 300.0)
        cable.run(3.0)
        cable.silent = 0
        cable.run(60.0)
        assertEquals(0, cable.silent)
        assertTrue(cable.left.peak(0, 128) > .4f)
    }

    @Test
    fun four_and_ten_channels_use_the_first_two() {
        for (channels in listOf(4, 10)) {
            val cable = Cable(44_100, 0.0, channels)
            var loudest = 0f
            cable.run(2.0) { loudest = maxOf(loudest, cable.left.peak(0, 128), cable.right.peak(0, 128)) }
            assertTrue(loudest in .45f..0.5f, "the loud other channels stay out: $loudest")
        }
        val mono = Cable(48_000, 0.0, 1)
        mono.run(1.0)
        assertTrue(mono.left.contentEquals(mono.right) && mono.left.peak(0, 128) > .4f)
    }

    @Test
    fun knows_when_its_sound_happened() {
        val cable = Cable(44_100, 445.0)
        var worst = 0.0
        cable.run(5.0)
        // The tone itself tells which moment is being heard: a wave a millisecond.
        cable.run(30.0) { now ->
            val sounded = (cable.input.soundedAtNanos - 1_000_000_000L) / 1e9
            assertTrue(now - sounded in .03..0.09, "$now $sounded")
            worst = maxOf(worst, now - sounded)
        }
        assertTrue(worst < .08)
    }

    @Test
    fun closing_and_opening_again_starts_clean() {
        val cable = Cable(44_100, 0.0)
        cable.run(1.0)
        cable.input.close()
        repeat(3) { cable.input.render(cable.left, cable.right, 128) }
        assertEquals(0f, cable.left.peak(0, 128))
        assertEquals(0, cable.input.write(ShortArray(200), 100, 0))
        cable.input.open(44_100, 2)
        cable.run(1.0)
        assertTrue(cable.left.peak(0, 128) > .4f)
    }
}
