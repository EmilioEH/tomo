package com.emilioeh.tomo.midi

import kotlin.test.Test
import kotlin.test.assertEquals

class SendTailTest {
    private var now = 1_000_000_000L
    private val slept = mutableListOf<Long>()
    private val tail = SendTail(clock = { now }, sleep = { ms -> slept += ms; now += ms * 1_000_000 })

    private fun ms(count: Long) = count * 1_000_000

    @Test
    fun nothing_sent_means_no_wait() {
        tail.waitUntilOut()
        assertEquals(emptyList(), slept)
    }

    @Test
    fun a_note_off_sent_just_now_gets_time_to_leave() {
        tail.sent(atNanos = 0)
        now += ms(5)
        tail.waitUntilOut()
        assertEquals(listOf(75L), slept)
    }

    @Test
    fun a_note_off_planned_for_later_is_waited_for() {
        tail.sent(atNanos = now + ms(100))
        tail.sent(atNanos = now + ms(200))
        tail.sent(atNanos = 0) // sent last, but due first
        tail.waitUntilOut()
        assertEquals(listOf(280L), slept)
    }

    @Test
    fun something_sent_long_ago_costs_nothing() {
        tail.sent(atNanos = 0)
        now += ms(5_000)
        tail.waitUntilOut()
        assertEquals(emptyList(), slept)
    }

    @Test
    fun a_moment_far_away_cannot_hold_up_closing() {
        tail.sent(atNanos = now + ms(60_000))
        tail.waitUntilOut()
        assertEquals(listOf(SendTail.LONGEST_WAIT_MS), slept)
    }

    @Test
    fun a_new_connection_starts_fresh() {
        tail.sent(atNanos = now + ms(300))
        tail.forget()
        tail.waitUntilOut()
        assertEquals(emptyList(), slept)
    }
}
