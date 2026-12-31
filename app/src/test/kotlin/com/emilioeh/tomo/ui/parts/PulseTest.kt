package com.emilioeh.tomo.ui.parts

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.emilioeh.tomo.contracts.BeatClock
import com.emilioeh.tomo.ui.theme.Tomo
import com.emilioeh.tomo.ui.theme.mix
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PulseTest {
    private val tempos = listOf(40, 60, 96, 120, 160, 180, 200, 240)

    @Test
    fun it_is_fullest_right_on_the_beat_and_strongest_on_one() {
        for (bpm in tempos) {
            val at = (0 until 400).map { pulseAt(it / 100.0, bpm.toDouble()) }
            for (beat in 0..3) {
                val here = at[beat * 100]
                assertEquals(at.subList((beat * 100 - 40).coerceAtLeast(0), beat * 100 + 40).max(), here, "beat $beat at $bpm")
                assertTrue(at.subList(beat * 100, minOf(beat * 100 + 100, 400)).min() < here * .2f, "it lets go in between, at $bpm")
            }
            assertTrue(at[0] > 1.6f * at[100], "bar 1 stands out at $bpm")
            assertEquals(at[100], at[300])
        }
        assertEquals(pulseAt(0.0, 90.0), pulseAt(-4.0, 90.0), "the count-in has it too")
    }

    /** No jump between two pictures, at any tempo. */
    @Test
    fun it_rises_and_falls_softly() {
        for (bpm in tempos) {
            var before = pulseAt(0.0, bpm.toDouble())
            for (picture in 1..600) {
                val now = pulseAt(picture / 60.0 * bpm / 60, bpm.toDouble())
                assertTrue(abs(now - before) < .26f, "$before to $now at $bpm")
                before = now
            }
        }
    }

    /**
     * Light that comes and goes more than three times a second must not change by a tenth of all brightness
     * (WCAG 2.3.1). So where the beat is that fast, even the brightest edge in the brightest color stays below that.
     */
    @Test
    fun fast_music_never_flashes() {
        fun change(color: Color, pulse: Float) = mix(Tomo.Night, color, PULSE_LIGHT * pulse).luminance() - Tomo.Night.luminance()
        for (color in listOf(Tomo.Drums, Tomo.Bass, Tomo.Rhythm, Tomo.Lead, Tomo.Sounds, Tomo.Mint)) for (bpm in 180..300) {
            assertTrue(change(color, pulseAt(1.0, bpm.toDouble())) < .1f, "$color at $bpm: ${change(color, pulseAt(1.0, bpm.toDouble()))}")
        }
    }

    private val clock = BeatClock(true, 120.0, 0)
    private fun nanos(beats: Double) = (beats * 5e8).toLong()

    @Test
    fun it_comes_when_he_hears_it() {
        val time = SongTime()
        time.follow(clock, nanos(4.0) + 150_000_000, lateNanos = 150_000_000)
        assertEquals(pulseAt(4.0, 120.0), time.pulse.floatValue, .01f)
        assertEquals(0f, time.beat.floatValue, .01f)
    }

    @Test
    fun bar_1_is_where_the_jam_began() {
        val time = SongTime()
        time.follow(clock, nanos(6.0), zero = 2.0)
        assertEquals(pulseAt(0.0, 120.0), time.pulse.floatValue, .01f)
    }

    @Test
    fun a_tape_that_stands_still_has_none_and_the_end_is_soft() {
        val time = SongTime()
        for (i in 0..60) time.follow(clock, nanos(8 + i / 30.0))
        assertTrue(time.pulse.floatValue > .4f)
        // From here on the tape stands still, right on a beat.
        for (i in 1..60) time.follow(clock, nanos(10 + i / 30.0), behind = i / 30.0)
        assertEquals(0f, time.pulse.floatValue)

        for (i in 0..30) time.follow(clock, nanos(12 + i / 30.0 * 4))
        assertTrue(time.pulse.floatValue > .5f)
        val before = time.pulse.floatValue
        assertTrue(time.quiet())
        assertTrue(time.pulse.floatValue > before * .7f)
        repeat(60) { time.quiet() }
        assertEquals(0f, time.pulse.floatValue)
    }
}
