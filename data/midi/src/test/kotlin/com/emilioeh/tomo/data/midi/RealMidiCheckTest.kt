package com.emilioeh.tomo.data.midi

import com.emilioeh.tomo.midi.GatedMessage
import com.emilioeh.tomo.midi.IdentityProtocol
import com.emilioeh.tomo.midi.MidiSink
import com.emilioeh.tomo.midi.MidiTransport
import com.emilioeh.tomo.midi.UsbMidiDevice
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.runTest

class RealMidiCheckTest {
    private class ScriptedTransport(
        device: UsbMidiDevice? = null,
        private val onSend: ScriptedTransport.(ByteArray, Long) -> Boolean = { _, _ -> true },
    ) : MidiTransport {
        val deviceFlow = MutableStateFlow(device)
        override val connected: StateFlow<UsbMidiDevice?> = deviceFlow
        override var sink: MidiSink? = null

        val sent = mutableListOf<Pair<ByteArray, Long>>()

        override fun send(message: GatedMessage, atNanos: Long): Boolean {
            val bytes = message.copyBytes()
            sent += bytes to atNanos
            return onSend(bytes, atNanos)
        }

        fun replyIdentity(text: String, chip: ByteArray = byteArrayOf(0, 0, 0)) {
            val payload = text.encodeToByteArray().copyOf(27).also {
                it[24] = chip[0]
                it[25] = chip[1]
                it[26] = chip[2]
            }
            sink?.onSysEx(IdentityProtocol.buildReplyFrame(payload), nanos = 100L)
        }
    }

    @Test
    fun short_answer_with_three_digits_asks_for_full() = runTest {
        val fomniTransport = ScriptedTransport(UsbMidiDevice("FoMni FM-1")) { bytes, _ ->
            when {
                bytes.contentEquals(IdentityProtocol.shortQuery()) -> replyIdentity("FM-1_800")
                bytes.contentEquals(IdentityProtocol.fullQuery()) -> replyIdentity("FM-1_8000501")
            }
            true
        }
        val fomniCheck = RealMidiCheck(
            transport = fomniTransport,
            portOpenMsProvider = { 42L },
            clock = { 0L },
            delayMs = {},
            jitterSampleCount = 4,
        )
        val fomniReport = fomniCheck.run()
        assertEquals("FM-1_800", fomniReport.shortIdentity)
        assertEquals("FM-1_8000501", fomniReport.fullIdentity)
        assertTrue(fomniTransport.sent.any { it.first.contentEquals(IdentityProtocol.fullQuery()) })

        val melodeeTransport = ScriptedTransport(UsbMidiDevice("Melodee FM-1")) { bytes, _ ->
            if (bytes.contentEquals(IdentityProtocol.shortQuery())) replyIdentity("FM-1_91061")
            true
        }
        val melodeeCheck = RealMidiCheck(
            transport = melodeeTransport,
            portOpenMsProvider = { 35L },
            clock = { 0L },
            delayMs = {},
            jitterSampleCount = 4,
        )
        val melodeeReport = melodeeCheck.run()
        assertEquals("FM-1_91061", melodeeReport.shortIdentity)
        assertNull(melodeeReport.fullIdentity)
        assertFalse(melodeeTransport.sent.any { it.first.contentEquals(IdentityProtocol.fullQuery()) })
    }

    @Test
    fun silence_after_full_query_keeps_short_answer() = runTest {
        val transport = ScriptedTransport(UsbMidiDevice("FoMni FM-1")) { bytes, _ ->
            if (bytes.contentEquals(IdentityProtocol.shortQuery())) replyIdentity("FM-1_800")
            true
        }
        val check = RealMidiCheck(
            transport = transport,
            portOpenMsProvider = { 28L },
            clock = { 0L },
            delayMs = {},
            shortTimeoutMs = 1000L,
            fullTimeoutMs = 500L,
            jitterSampleCount = 4,
        )

        val report = check.run()
        assertEquals("FM-1_800", report.shortIdentity)
        assertNull(report.fullIdentity)
        assertTrue(transport.sent.any { it.first.contentEquals(IdentityProtocol.fullQuery()) })
        assertTrue(report.notes.any { it.contains("500 ms") })
    }

    @Test
    fun unplugged_no_answer_and_full_fomni_answer_fill_report() = runTest {
        // 1. Unplugged
        val unplugged = RealMidiCheck(transport = ScriptedTransport(null))
        val unpluggedReport = unplugged.run()
        assertNull(unpluggedReport.usbName)
        assertNull(unpluggedReport.shortIdentity)
        assertNull(unpluggedReport.fullIdentity)
        assertNull(unpluggedReport.portOpenMs)
        assertNull(unpluggedReport.clockSendJitterMsP95)
        assertTrue(unpluggedReport.notes.isNotEmpty())

        // 2. Plugged, no answer
        val silent = RealMidiCheck(
            transport = ScriptedTransport(UsbMidiDevice("Unknown USB MIDI")),
            portOpenMsProvider = { 51L },
            clock = { 0L },
            delayMs = {},
            shortTimeoutMs = 200L,
            jitterSampleCount = 4,
        )
        val silentReport = silent.run()
        assertEquals("Unknown USB MIDI", silentReport.usbName)
        assertNull(silentReport.shortIdentity)
        assertNull(silentReport.fullIdentity)
        assertEquals(51L, silentReport.portOpenMs)
        assertNotNull(silentReport.clockSendJitterMsP95)
        assertTrue(silentReport.notes.any { it.contains("No identity reply") })

        // 3. Full FoMni-1 answer
        var tickIndex = 0L
        val full = RealMidiCheck(
            transport = ScriptedTransport(UsbMidiDevice("FoMni FM-1")) { bytes, _ ->
                when {
                    bytes.contentEquals(IdentityProtocol.shortQuery()) -> replyIdentity("FM-1_800")
                    bytes.contentEquals(IdentityProtocol.fullQuery()) -> replyIdentity("FM-1_8000501")
                }
                true
            },
            portOpenMsProvider = { 37L },
            clock = { tickIndex++ * 20_000_000L },
            delayMs = {},
            jitterSampleCount = 5,
            jitterSpacingMs = 20L,
        )
        val fullReport = full.run()
        assertEquals("FoMni FM-1", fullReport.usbName)
        assertEquals("FM-1_800", fullReport.shortIdentity)
        assertEquals("FM-1_8000501", fullReport.fullIdentity)
        assertEquals(37L, fullReport.portOpenMs)
        assertNotNull(fullReport.clockSendJitterMsP95)
    }

    @Test
    fun play_test_note_sends_ch1_note60_vel100_and_releases_after_100ms() {
        val unplugged = RealMidiCheck(transport = ScriptedTransport(null))
        assertFalse(unplugged.playTestNote(1_000_000L))

        val transport = ScriptedTransport(UsbMidiDevice("FoMni FM-1"))
        val scheduled = mutableListOf<Pair<Long, () -> Unit>>()
        val check = RealMidiCheck(
            transport = transport,
            scheduleNoteOff = { delay, action -> scheduled += delay to action },
        )

        assertTrue(check.playTestNote(atNanos = 5_000_000L))
        assertEquals(2, transport.sent.size)
        assertContentEquals(byteArrayOf(0x90.toByte(), 60, 100), transport.sent[0].first)
        assertEquals(5_000_000L, transport.sent[0].second)
        assertContentEquals(byteArrayOf(0x80.toByte(), 60, 0), transport.sent[1].first)
        assertEquals(105_000_000L, transport.sent[1].second)

        transport.sent.clear()
        assertTrue(check.playTestNote(atNanos = 0L))
        assertEquals(1, transport.sent.size)
        assertContentEquals(byteArrayOf(0x90.toByte(), 60, 100), transport.sent[0].first)
        assertEquals(100L, scheduled.single().first)
        scheduled.single().second.invoke()
        assertEquals(2, transport.sent.size)
        assertContentEquals(byteArrayOf(0x80.toByte(), 60, 0), transport.sent[1].first)
    }

    @Test
    fun close_lets_go_of_the_fm1_and_the_next_check_starts_again() = runTest {
        val log = mutableListOf<String>()
        val check = RealMidiCheck(
            transport = ScriptedTransport(UsbMidiDevice("Melodee FM-1")) { bytes, _ ->
                if (bytes.contentEquals(IdentityProtocol.shortQuery())) replyIdentity("FM-1_91061")
                true
            },
            ensureStarted = { log += "start" },
            stopTransport = { log += "stop" },
            clock = { 0L },
            delayMs = {},
            jitterSampleCount = 0,
        )
        check.run()
        check.close()
        assertEquals(listOf("start", "stop"), log)

        assertEquals("FM-1_91061", check.run().shortIdentity)
        assertEquals(listOf("start", "stop", "start"), log)
    }

    @Test
    fun close_ends_a_test_note_that_still_sounds() {
        val order = mutableListOf<String>()
        val scheduled = mutableListOf<() -> Unit>()
        val transport = ScriptedTransport(UsbMidiDevice("Melodee FM-1")) { bytes, _ ->
            order += if (bytes[0] == 0x80.toByte()) "note off" else "note on"
            true
        }
        val check = RealMidiCheck(
            transport = transport,
            stopTransport = { order += "stop" },
            scheduleNoteOff = { _, action -> scheduled += action },
        )
        check.playTestNote(atNanos = 0L)
        check.close()
        assertEquals(listOf("note on", "note off", "stop"), order)

        // The late note-off finds the note already ended.
        scheduled.single().invoke()
        assertEquals(listOf("note on", "note off", "stop"), order)
    }
}
