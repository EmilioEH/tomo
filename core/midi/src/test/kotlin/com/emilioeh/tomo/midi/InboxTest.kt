package com.emilioeh.tomo.midi

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class InboxTest {
    private class RecordingSink : MidiSink {
        val shorts = mutableListOf<Int>()
        val sysEx = mutableListOf<ByteArray>()
        val lost = mutableListOf<Long>()

        override fun onShort(status: Int, data1: Int, data2: Int, nanos: Long) {
            shorts += status
        }

        override fun onSysEx(bytes: ByteArray, nanos: Long) {
            sysEx += bytes
        }

        override fun onLost(nanos: Long) {
            lost += nanos
        }
    }

    @Test
    fun inbox_overflow_marks_loss_and_never_joins_a_cut_sysex() {
        val inbox = Inbox(capacityMessages = 4)
        val sink = RecordingSink()
        val parser = MidiParser(sink)

        // Fill inbox with three short messages and the opening half of a SysEx frame.
        assertTrue(inbox.offer(hex("F8"), nanos = 1))
        assertTrue(inbox.offer(hex("F8"), nanos = 2))
        assertTrue(inbox.offer(hex("F8"), nanos = 3))
        assertTrue(inbox.offer(hex("F0 00 32 45"), nanos = 4))

        // Overflow with the closing half and an extra frame: only one Lost sentinel is recorded.
        assertFalse(inbox.offer(hex("00 00 40 7F F7"), nanos = 5))
        assertFalse(inbox.offer(hex("F0 7D 53 52 01 01 F7"), nanos = 6))

        // Drain the first three ticks so space opens after the Lost sentinel while leaving the cut SysEx queued.
        repeat(3) {
            val tick = inbox.poll()!! as Inbox.Entry.Data
            parser.feed(tick.bytes, 0, tick.bytes.size, tick.nanos)
        }

        // Feed a stray SysEx tail followed by a complete valid SysEx.
        assertTrue(inbox.offer(hex("7F F7"), nanos = 7))
        assertTrue(inbox.offer(hex("F0 7D 53 52 01 01 F7"), nanos = 8))

        inbox.drainTo(parser, sink)

        assertEquals(listOf(0xF8, 0xF8, 0xF8), sink.shorts)
        assertEquals(listOf(5L), sink.lost)
        assertEquals(1, sink.sysEx.size)
        assertContentEquals(hex("F0 7D 53 52 01 01 F7"), sink.sysEx[0])
    }
}
