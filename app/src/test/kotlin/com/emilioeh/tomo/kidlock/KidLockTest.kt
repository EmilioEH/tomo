package com.emilioeh.tomo.kidlock

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class KidLockTest {
    private val lock = HoldToLeave()

    /** The fingers as they are at [ms], and a frame at that moment. */
    private fun at(ms: Long, vararg fingers: Pair<Long, Boolean>): Boolean {
        lock.fingers(fingers.toMap())
        return lock.frame(ms * 1_000_000)
    }

    @Test
    fun two_second_hold_out() {
        assertFalse(at(0, 1L to true))
        assertFalse(at(1_900, 1L to true))
        assertEquals(0.95f, lock.progress, 0.001f)
        assertTrue(at(2_000, 1L to true))
    }

    @Test
    fun letting_go_early_starts_over() {
        at(0, 1L to true)
        assertFalse(at(1_900))
        assertEquals(0f, lock.progress)
        assertFalse(at(1_950, 1L to true))
        assertFalse(at(3_900, 1L to true))
        assertTrue(at(3_950, 1L to true))
    }

    @Test
    fun moving_off_the_button_starts_over() {
        at(0, 1L to true)
        assertFalse(at(1_000, 1L to false))
        assertFalse(at(1_100, 1L to true), "sliding back on does not count, only a new touch")
        assertFalse(at(9_000, 1L to true))
    }

    @Test
    fun a_second_finger_anywhere_starts_over() {
        at(0, 1L to true)
        assertFalse(at(1_500, 1L to true, 2L to false))
        assertFalse(at(2_500, 1L to true))
        assertFalse(at(9_000, 1L to true))
    }

    @Test
    fun slipping_off_and_back_between_two_frames_counts() {
        at(0, 1L to true)
        lock.fingers(mapOf(1L to false))
        lock.fingers(mapOf(1L to true))
        assertFalse(lock.frame(9_000_000_000))
    }

    @Test
    fun mashing_never_unlocks() {
        val random = Random(7)
        var now = 0L
        val down = mutableMapOf<Long, Boolean>()
        repeat(10_000) {
            now += random.nextLong(5, 250)
            val finger = random.nextLong(10)
            if (finger in down) down -= finger else down[finger] = random.nextInt(20) == 0 // the button is 1/20 of the glass
            lock.fingers(down.toMap())
            assertFalse(lock.frame(now * 1_000_000), "unlocked at $now ms with $down")
        }
    }
}
