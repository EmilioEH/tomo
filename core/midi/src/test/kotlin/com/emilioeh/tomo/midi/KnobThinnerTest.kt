package com.emilioeh.tomo.midi

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class KnobThinnerTest {
    private var now = 0L
    private val sent = mutableListOf<Pair<Long, List<Int>>>()
    private val booked = mutableListOf<Pair<Long, () -> Unit>>()
    private val thinner = KnobThinner(
        send = { bytes -> sent += now to bytes.map { it.toInt() and 0xFF } },
        callMeIn = { ms, action -> booked += (now + ms * MS) to action },
    )

    private fun goTo(nanos: Long) {
        while (true) {
            val next = booked.filter { it.first <= nanos }.minByOrNull { it.first } ?: break
            booked.remove(next)
            now = next.first
            next.second()
        }
        now = nanos
    }

    private fun move(cc: Int, value: Int) = thinner.move(byteArrayOf(0xB0.toByte(), cc.toByte(), value.toByte()), now)

    @Test
    fun repeats_are_not_sent() {
        move(74, 50)
        move(74, 50)
        goTo(20 * MS)
        move(74, 50)
        goTo(40 * MS)
        assertEquals(listOf(listOf(0xB0, 74, 50)), sent.map { it.second })

        // The real knob may have moved since, so a later touch does send it.
        goTo(1_100 * MS)
        move(74, 50)
        assertEquals(2, sent.size)
    }

    @Test
    fun fast_drag_keeps_the_last_value() {
        repeat(1_000) { i ->
            goTo(i * MS / 10)
            move(74, i * 127 / 999)
        }
        goTo(200 * MS)
        assertTrue(sent.size in 8..30, "${sent.size} messages")
        assertEquals(listOf(0xB0, 74, 127), sent.last().second)
        assertTrue(sent.last().first <= 110 * MS)
        assertEquals(sent.map { it.second[2] }.sorted(), sent.map { it.second[2] })
    }

    @Test
    fun a_drag_that_ends_where_it_was_sends_nothing_more() {
        move(74, 10)
        move(74, 90)
        move(74, 10)
        goTo(50 * MS)
        assertEquals(1, sent.size)
        assertTrue(booked.isEmpty())
    }

    @Test
    fun two_knobs_do_not_wait_for_each_other() {
        move(74, 1)
        move(71, 1)
        assertEquals(listOf(74, 71), sent.map { it.second[1] })
    }

    private companion object {
        const val MS = 1_000_000L
    }
}
