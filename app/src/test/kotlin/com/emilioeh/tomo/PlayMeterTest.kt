package com.emilioeh.tomo

import kotlin.test.Test
import kotlin.test.assertEquals

class PlayMeterTest {
    private var seconds = 0L
    private val meter = PlayMeter { seconds * 1_000_000_000 }

    @Test
    fun counts_minutes_and_gaps_while_the_sound_runs() {
        meter.sound(running = true, gaps = 0)
        seconds = 90
        meter.sound(running = true, gaps = 1)
        assertEquals(PlayedSoFar(seconds = 90, gaps = 1), meter.soFar())
        meter.sound(running = false, gaps = 1)
        seconds = 500
        assertEquals(PlayedSoFar(seconds = 90, gaps = 1), meter.soFar())
    }

    @Test
    fun a_check_in_between_does_not_count() {
        meter.sound(running = true, gaps = 2)
        seconds = 60
        meter.pause()
        seconds = 700
        meter.sound(running = true, gaps = 0)
        seconds = 760
        assertEquals(PlayedSoFar(seconds = 120, gaps = 2), meter.soFar())
    }

    @Test
    fun a_fresh_start_adds_to_what_was_there() {
        meter.sound(running = true, gaps = 0)
        seconds = 60
        meter.sound(running = true, gaps = 2)
        meter.sound(running = false, gaps = 2)
        seconds = 100
        meter.sound(running = true, gaps = 0) // the count starts at zero again
        seconds = 160
        meter.sound(running = true, gaps = 3)
        assertEquals(PlayedSoFar(seconds = 120, gaps = 5), meter.soFar())
    }
}
