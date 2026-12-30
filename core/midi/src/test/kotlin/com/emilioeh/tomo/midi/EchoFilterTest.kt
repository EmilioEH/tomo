package com.emilioeh.tomo.midi

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class EchoFilterTest {
    @Test
    fun plain_echo_dropped_within_200ms() {
        val filter = EchoFilter()
        filter.recordOutgoing(hex("90 3C 64"), nanos = 1_000_000_000L)

        assertFalse(filter.shouldAcceptIncoming(0x90, 0x3C, 0x64, nanos = 1_000_000_000L))
        assertFalse(filter.shouldAcceptIncoming(0x90, 0x3C, 0x64, nanos = 1_200_000_000L)) // exactly 200 ms
        assertTrue(filter.shouldAcceptIncoming(0x90, 0x3C, 0x64, nanos = 1_201_000_000L))  // 201 ms
    }

    @Test
    fun fomni_echo_windows() {
        val filter = EchoFilter().apply { fomniMode = true }

        // Strum on Ch 3 white key (53) suppresses Ch 1 note-ons (even different notes) for 200 ms.
        filter.recordOutgoing(hex("92 35 64"), nanos = 0L)
        assertFalse(filter.shouldAcceptIncoming(0x90, 0x45, 0x50, nanos = 100_000_000L))
        assertFalse(filter.shouldAcceptIncoming(0x90, 0x45, 0x50, nanos = 200_000_000L))
        assertTrue(filter.shouldAcceptIncoming(0x90, 0x45, 0x50, nanos = 201_000_000L))

        // Chord write on Ch 2 suppresses Ch 2 note-ons for 200 ms.
        filter.recordOutgoing(hex("91 39 64 91 3C 64 91 40 64"), nanos = 300_000_000L)
        assertFalse(filter.shouldAcceptIncoming(0x91, 0x3E, 0x60, nanos = 400_000_000L))
        assertTrue(filter.shouldAcceptIncoming(0x91, 0x3E, 0x60, nanos = 501_000_000L))

        // Channel 10 is never ignored during echo windows.
        assertTrue(filter.shouldAcceptIncoming(0x99, 36, 100, nanos = 350_000_000L))
        assertTrue(filter.shouldAcceptIncoming(0x89, 36, 0, nanos = 360_000_000L))

        // Note-off with no sounding note is ignored.
        assertFalse(filter.shouldAcceptIncoming(0x80, 72, 0, nanos = 600_000_000L))
        assertFalse(filter.shouldAcceptIncoming(0x90, 72, 0, nanos = 600_000_000L))

        // Matching note-off for a sounding note is accepted once, then ignored.
        assertTrue(filter.shouldAcceptIncoming(0x90, 72, 100, nanos = 600_000_000L))
        assertTrue(filter.shouldAcceptIncoming(0x80, 72, 0, nanos = 610_000_000L))
        assertFalse(filter.shouldAcceptIncoming(0x80, 72, 0, nanos = 620_000_000L))
    }

    @Test
    fun letting_go_of_a_held_key_always_gets_through() {
        for (fomni in listOf(false, true)) {
            val filter = EchoFilter().apply { fomniMode = fomni }
            assertTrue(filter.shouldAcceptIncoming(0x90, 60, 90, 0L))
            // Tomo lets go of the same note just before he does.
            filter.recordOutgoing(byteArrayOf(0x80.toByte(), 60, 0), 1_000_000L)
            assertTrue(filter.shouldAcceptIncoming(0x80, 60, 0, 2_000_000L))
            assertFalse(filter.shouldAcceptIncoming(0x80, 60, 0, 3_000_000L))
        }
    }

    @Test
    fun lookahead_outgoing_echo_is_suppressed_across_schedule_window() {
        val filter = EchoFilter()
        val now = 1_000_000_000L
        val scheduledAt = now + 50_000_000L // 50 ms ahead
        filter.recordOutgoing(hex("91 24 64"), nanos = scheduledAt)

        // Too early (outside 100 ms look-ahead tolerance) is accepted as distinct input.
        assertTrue(filter.shouldAcceptIncoming(0x91, 0x24, 0x64, nanos = scheduledAt - 101_000_000L))
        // Inside [-100 ms, +200 ms] around scheduledAt is suppressed.
        assertFalse(filter.shouldAcceptIncoming(0x91, 0x24, 0x64, nanos = now))
        assertFalse(filter.shouldAcceptIncoming(0x91, 0x24, 0x64, nanos = scheduledAt))
        assertFalse(filter.shouldAcceptIncoming(0x91, 0x24, 0x64, nanos = scheduledAt + 200_000_000L))
        // Past 200 ms after scheduledAt is accepted again.
        assertTrue(filter.shouldAcceptIncoming(0x91, 0x24, 0x64, nanos = scheduledAt + 201_000_000L))
    }
}
