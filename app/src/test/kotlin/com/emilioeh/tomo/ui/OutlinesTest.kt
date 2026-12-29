package com.emilioeh.tomo.ui

import com.emilioeh.tomo.ui.theme.Side
import com.emilioeh.tomo.ui.theme.iconOutline
import com.emilioeh.tomo.ui.theme.iconPair
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertSame
import kotlin.test.assertTrue

class OutlinesTest {
    @Test
    fun a_pebble_fills_exactly_the_box_it_gets() {
        val pebble = iconOutline(Side.LEFT, 5.3f).into(100f, 50f, 116f, 138f)
        assertEquals(116f, pebble.width, .01f)
        assertEquals(138f, pebble.height, .01f)
        assertEquals(42f, pebble.left, .01f)
        assertEquals(-19f, pebble.top, .01f)
    }

    @Test
    fun neighbors_do_not_look_identical() {
        val shapes = List(8) { iconOutline(if (it % 2 == 0) Side.LEFT else Side.RIGHT, it * 4.3f + 1).into(0f, 0f, 1f, 1f) }
        for (i in 1..7) {
            val apart = shapes[i].x.indices.maxOf { abs(shapes[i].x[it] - shapes[i - 1].x[it]) }
            assertTrue(apart > .03f, "pads ${i - 1} and $i")
        }
    }

    @Test
    fun each_moment_is_worked_out_once() {
        assertSame(iconOutline(Side.RIGHT, 9.6f), iconOutline(Side.RIGHT, 9.6f))
        assertNotEquals(iconOutline(Side.RIGHT, 9.6f), iconOutline(Side.LEFT, 9.6f))
    }

    @Test
    fun the_pair_overlaps_in_the_middle_and_comes_apart() {
        val together = iconPair().into(0f, 0f, 200f, 200f)
        assertTrue(together.left.contains(0f, 0f) && together.right.contains(0f, 0f))
        assertTrue(together.left.contains(-70f, 0f) && !together.right.contains(-70f, 0f))
        val apart = iconPair(gap = 1.05f).into(0f, 0f, 200f, 200f)
        assertFalse(apart.left.contains(0f, 0f) || apart.right.contains(0f, 0f))
    }
}
