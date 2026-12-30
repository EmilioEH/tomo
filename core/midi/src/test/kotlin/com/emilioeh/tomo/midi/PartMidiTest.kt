package com.emilioeh.tomo.midi

import com.emilioeh.tomo.contracts.FirmwareId
import com.emilioeh.tomo.contracts.GroovePart
import com.emilioeh.tomo.contracts.LinkState
import com.emilioeh.tomo.fakes.InMemorySettingsStore
import com.emilioeh.tomo.fakes.RecordingKeyListener
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest

@OptIn(ExperimentalCoroutinesApi::class)
class PartMidiTest {
    private data class Sent(val bytes: ByteArray, val atNanos: Long)

    private class Rig(
        private val scope: TestScope,
        usbName: String,
        private val identity: String,
    ) : MidiTransport {
        val sent = CopyOnWriteArrayList<Sent>()
        val scheduled = ArrayList<Pair<Long, () -> Unit>>()
        val settings = InMemorySettingsStore()
        val partKeys = RecordingKeyListener()
        val device = MutableStateFlow<UsbMidiDevice?>(null)
        override val connected: StateFlow<UsbMidiDevice?> = device
        override var sink: MidiSink? = null
        val now get() = scope.testScheduler.currentTime * 1_000_000L

        val link = Fm1LinkCore(
            transport = this,
            settings = settings,
            scheduleAfter = { ms, action -> scheduled += ms to action },
            clock = { now },
            scope = scope.backgroundScope,
        )

        init {
            link.partKeyListener = partKeys
            link.start()
            device.value = UsbMidiDevice(usbName)
            scope.advanceTimeBy(600)
            assertIs<LinkState.Ready>(link.state.value)
            sent.clear()
        }

        override fun send(message: GatedMessage, atNanos: Long): Boolean {
            val bytes = message.copyBytes()
            if (bytes.contentEquals(IdentityProtocol.shortQuery())) {
                sink?.onSysEx(IdentityProtocol.buildReplyFrame(identity.encodeToByteArray().copyOf(27)), 0L)
                return true
            }
            sent += Sent(bytes, atNanos)
            return true
        }

        fun incoming(status: Int, d1: Int, d2: Int, nanos: Long = now) = sink!!.onShort(status, d1, d2, nanos)
        fun flushScheduled() {
            val copy = scheduled.toList()
            scheduled.clear()
            copy.forEach { it.second() }
        }
    }

    private fun test(body: suspend TestScope.() -> Unit) = runTest(UnconfinedTestDispatcher()) { body() }
    private fun TestScope.melodee() = Rig(this, "Melodee FM-1", "FM-1_91061")
    private fun TestScope.fomni() = Rig(this, "FoMni FM-1", "FM-1_8000501")

    @Test
    fun melodee_routes_four_parts_with_lookahead_timestamps() = test {
        val fm1 = melodee()
        val future = fm1.now + 50_000_000L

        assertTrue(fm1.link.playPartNote(GroovePart.RHYTHM, 60, 100, future))
        assertTrue(fm1.link.playPartNote(GroovePart.BASS, 36, 90, future))
        assertTrue(fm1.link.playPartNote(GroovePart.LEAD, 72, 110, future))
        assertTrue(fm1.link.playPartNote(GroovePart.DRUMS, 36, 120, future))
        assertTrue(fm1.link.playPartNote(GroovePart.BASS, 36, 0, future + 20_000_000L))

        assertEquals(5, fm1.sent.size)
        assertContentEquals(hex("90 3C 64"), fm1.sent[0].bytes)
        assertEquals(future, fm1.sent[0].atNanos)
        assertContentEquals(hex("91 24 5A"), fm1.sent[1].bytes)
        assertContentEquals(hex("92 48 6E"), fm1.sent[2].bytes)
        assertContentEquals(hex("93 24 78"), fm1.sent[3].bytes)
        assertContentEquals(hex("81 24 00"), fm1.sent[4].bytes)
        assertEquals(future + 20_000_000L, fm1.sent[4].atNanos)

        // Invalid note values rejected.
        assertFalse(fm1.link.playPartNote(GroovePart.BASS, -1, 90, 0L))
        assertFalse(fm1.link.playPartNote(GroovePart.BASS, 128, 90, 0L))
    }

    @Test
    fun fomni_rejects_separate_groove_parts() = test {
        val fm1 = fomni()
        assertFalse(fm1.link.playPartNote(GroovePart.BASS, 36, 100, 0L))
        assertFalse(fm1.link.setPartVolume(GroovePart.BASS, 0.5f))
        fm1.link.silenceParts()
        assertTrue(fm1.sent.isEmpty())
    }

    @Test
    fun part_volume_sends_cc7_through_knob_thinner() = test {
        val fm1 = melodee()
        assertFalse(fm1.link.setPartVolume(GroovePart.BASS, Float.NaN))
        assertTrue(fm1.link.setPartVolume(GroovePart.BASS, 0.5f))
        assertTrue(fm1.link.setPartVolume(GroovePart.BASS, 0.75f)) // thinned
        assertTrue(fm1.link.setPartVolume(GroovePart.BASS, 1.0f)) // replaces pending

        assertEquals(1, fm1.sent.size)
        assertContentEquals(hex("B1 07 40"), fm1.sent[0].bytes)
        fm1.flushScheduled()
        assertEquals(2, fm1.sent.size)
        assertContentEquals(hex("B1 07 7F"), fm1.sent[1].bytes)
    }

    @Test
    fun silence_parts_releases_held_and_queues_safety_release_after_lookahead() = test {
        val fm1 = melodee()
        val future = fm1.now + 50_000_000L
        assertTrue(fm1.link.playPartNote(GroovePart.BASS, 36, 100, future))
        assertTrue(fm1.link.playPartNote(GroovePart.DRUMS, 38, 110, future + 10_000_000L))
        fm1.sent.clear()

        fm1.link.silenceParts()

        assertEquals(2, fm1.sent.size)
        // Immediate release of held notes on Ch 2 and Ch 4.
        assertEquals(0L, fm1.sent[0].atNanos)
        assertContentEquals(hex("81 24 00 83 26 00 B1 7B 00 B3 7B 00"), fm1.sent[0].bytes)
        // Safety release scheduled 1 ms after the latest queued note-on, covering all four Melodee part channels.
        assertEquals(future + 11_000_000L, fm1.sent[1].atNanos)
        assertContentEquals(hex("81 24 00 83 26 00 B0 7B 00 B1 7B 00 B2 7B 00 B3 7B 00"), fm1.sent[1].bytes)
    }

    @Test
    fun stop_and_choose_firmware_safety_release_queued_part_notes() = test {
        val fm1 = melodee()
        val future = fm1.now + 50_000_000L
        assertTrue(fm1.link.playPartNote(GroovePart.LEAD, 64, 100, future))
        fm1.sent.clear()

        fm1.link.chooseFirmware(FirmwareId.MELODEE)
        assertTrue(fm1.sent.any { it.atNanos == 0L && it.bytes.contentEquals(hex("82 40 00 B2 7B 00")) })
        assertTrue(fm1.sent.any { it.atNanos == future + 1_000_000L })

        val future2 = fm1.now + 40_000_000L
        assertTrue(fm1.link.playPartNote(GroovePart.RHYTHM, 60, 100, future2))
        fm1.sent.clear()
        fm1.link.stop()
        assertTrue(fm1.sent.any { it.atNanos == future2 + 1_000_000L })
        assertEquals(1, fm1.partKeys.releaseAllCount)
    }

    @Test
    fun lookahead_echoes_are_suppressed_and_real_four_channel_keys_arrive() = test {
        val fm1 = melodee()
        val future = fm1.now + 50_000_000L
        assertTrue(fm1.link.playPartNote(GroovePart.BASS, 36, 100, future))

        // Echo coming back before/at/shortly after scheduled time is dropped.
        fm1.incoming(0x91, 36, 100, fm1.now)
        fm1.incoming(0x91, 36, 100, future)
        fm1.incoming(0x91, 36, 100, future + 150_000_000L)
        assertTrue(fm1.partKeys.notes.isEmpty())

        // Genuine keys on CH1-4 arrive, CH10 does not.
        fm1.incoming(0x90, 60, 90, fm1.now)
        fm1.incoming(0x92, 67, 88, fm1.now)
        fm1.incoming(0x93, 38, 100, fm1.now)
        fm1.incoming(0x99, 36, 100, fm1.now)
        assertEquals(listOf(1 to 60, 3 to 67, 4 to 38), fm1.partKeys.notes.map { it.channel to it.note })

        // Unplug releases part keys and prepares leftRinging note-offs on replug.
        fm1.device.value = null
        assertEquals(1, fm1.partKeys.releaseAllCount)
        fm1.sent.clear()
        fm1.device.value = UsbMidiDevice("Melodee FM-1")
        advanceTimeBy(600)
        assertTrue(fm1.sent.any { it.bytes.contentEquals(hex("81 24 00 B1 7B 00")) })
    }
}
