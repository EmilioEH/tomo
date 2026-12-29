package com.emilioeh.tomo.midi

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals

class MidiParserTest {
    private class RecordingSink : MidiSink {
        data class ShortEvent(val status: Int, val data1: Int, val data2: Int, val nanos: Long)
        data class SysExEvent(val bytes: ByteArray, val nanos: Long)

        val shorts = mutableListOf<ShortEvent>()
        val sysEx = mutableListOf<SysExEvent>()
        val lost = mutableListOf<Long>()

        override fun onShort(status: Int, data1: Int, data2: Int, nanos: Long) {
            shorts += ShortEvent(status, data1, data2, nanos)
        }

        override fun onSysEx(bytes: ByteArray, nanos: Long) {
            sysEx += SysExEvent(bytes, nanos)
        }

        override fun onLost(nanos: Long) {
            lost += nanos
        }
    }

    @Test
    fun parser_handles_running_status_split_messages_and_realtime_inside_sysex() {
        val sink = RecordingSink()
        val parser = MidiParser(sink)

        // Running status note-ons with a split second note and clock tick inside.
        val first = hex("90 3C 64 40")
        val second = hex("F8 50")
        parser.feed(first, 0, first.size, nanos = 10)
        parser.feed(second, 0, second.size, nanos = 20)

        // SysEx split across three feeds with realtime clock inside it.
        val sx1 = hex("F0 7D 53")
        val sx2 = hex("F8 52 10")
        val sx3 = hex("01 48 69 F7")
        parser.feed(sx1, 0, sx1.size, nanos = 30)
        parser.feed(sx2, 0, sx2.size, nanos = 40)
        parser.feed(sx3, 0, sx3.size, nanos = 50)

        // 1-data-byte program change with running status, followed by system common clearing running status.
        val pc = hex("C2 05 07 F6 09")
        parser.feed(pc, 0, pc.size, nanos = 60)

        assertEquals(
            listOf(
                RecordingSink.ShortEvent(0x90, 0x3C, 0x64, 10),
                RecordingSink.ShortEvent(0xF8, -1, -1, 20),
                RecordingSink.ShortEvent(0x90, 0x40, 0x50, 20),
                RecordingSink.ShortEvent(0xF8, -1, -1, 40),
                RecordingSink.ShortEvent(0xC2, 0x05, -1, 60),
                RecordingSink.ShortEvent(0xC2, 0x07, -1, 60),
                RecordingSink.ShortEvent(0xF6, -1, -1, 60),
            ),
            sink.shorts,
        )
        assertEquals(1, sink.sysEx.size)
        assertContentEquals(hex("F0 7D 53 52 10 01 48 69 F7"), sink.sysEx[0].bytes)
        assertEquals(50L, sink.sysEx[0].nanos)
    }

    @Test
    fun oversized_and_aborted_sysex_do_not_corrupt_following_messages() {
        val sink = RecordingSink()
        val parser = MidiParser(sink, maxSysExBytes = 8)

        // Oversized SysEx is dropped cleanly.
        val tooLong = hex("F0 01 02 03 04 05 06 07 08 F7")
        parser.feed(tooLong, 0, tooLong.size, nanos = 1)

        // Aborted SysEx followed immediately by a note-on.
        val aborted = hex("F0 01 02 90 3C 64")
        parser.feed(aborted, 0, aborted.size, nanos = 2)

        // Next valid SysEx arrives intact.
        val valid = hex("F0 01 02 F7")
        parser.feed(valid, 0, valid.size, nanos = 3)

        assertEquals(listOf(RecordingSink.ShortEvent(0x90, 0x3C, 0x64, 2)), sink.shorts)
        assertEquals(1, sink.sysEx.size)
        assertContentEquals(valid, sink.sysEx[0].bytes)
    }
}
