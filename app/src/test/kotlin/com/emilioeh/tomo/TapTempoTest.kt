package com.emilioeh.tomo

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class TapTempoTest {
    private val taps = TapTempo()
    private fun tap(ms: Long) = taps.tap(ms * 1_000_000)

    @Test
    fun four_taps_500_ms_apart_give_120() {
        assertNull(tap(0))
        assertEquals(120, tap(500))
        assertEquals(120, tap(1_000))
        assertEquals(120, tap(1_500))
    }

    @Test
    fun an_uneven_hand_is_evened_out() {
        tap(0); tap(480); tap(1_020)
        assertEquals(120, tap(1_500))
    }

    @Test
    fun a_long_wait_starts_over() {
        tap(0); tap(500)
        assertNull(tap(5_000))
        assertEquals(100, tap(5_600))
    }

    @Test
    fun only_the_last_taps_count() {
        for (i in 0..7) tap(i * 1_000L)
        var last: Int? = null
        for (i in 1..5) last = tap(7_000L + i * 500)
        assertEquals(120, last)
    }

    @Test
    fun stays_between_60_and_200() {
        tap(0)
        assertEquals(60, tap(1_900))
        assertNull(tap(10_000))
        assertEquals(200, tap(10_100))
    }
}
