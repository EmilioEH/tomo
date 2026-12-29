package com.emilioeh.tomo.play

import kotlin.test.Test
import kotlin.test.assertEquals

class StringTouchTest {
    private val touch = StringTouch(16)

    private fun slide(finger: Long, vararg at: Float) = at.flatMap { touch.at(finger, it) }

    @Test
    fun ribbon_slide_plays_each_zone_once() {
        assertEquals((0..15).toList(), slide(1, *FloatArray(321) { it / 20f }))
    }

    @Test
    fun even_in_one_fast_swipe() {
        assertEquals((0..15).toList(), slide(1, 0.2f, 15.7f))
        assertEquals((14 downTo 3).toList(), slide(1, 3.1f))
    }

    @Test
    fun resting_on_the_edge_between_two_strings_does_not_flutter() {
        assertEquals(listOf(3), slide(1, 3.98f, 4.02f, 3.98f, 4.03f, 3.97f))
        assertEquals(listOf(4), slide(1, 4.3f))
    }

    @Test
    fun every_finger_has_its_own_string() {
        assertEquals(listOf(2), slide(1, 2.5f))
        assertEquals(listOf(9), slide(2, 9.5f))
        assertEquals(listOf(3), slide(1, 3.5f))
        touch.up(1)
        assertEquals(listOf(3), slide(1, 3.5f))
    }

    @Test
    fun past_the_ends_stays_on_the_last_string() {
        assertEquals(listOf(0), slide(1, -4f))
        assertEquals(listOf(15), slide(2, 40f))
    }
}
