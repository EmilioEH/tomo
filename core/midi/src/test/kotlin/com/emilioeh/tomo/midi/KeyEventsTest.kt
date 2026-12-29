package com.emilioeh.tomo.midi

import com.emilioeh.tomo.contracts.DrumVoice
import com.emilioeh.tomo.contracts.Fm1KeyListener
import com.emilioeh.tomo.contracts.LinkState
import com.emilioeh.tomo.contracts.PlayGesture
import com.emilioeh.tomo.contracts.TomoSettings
import com.emilioeh.tomo.fakes.InMemorySettingsStore
import com.emilioeh.tomo.fakes.RecordingKeyListener
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest

@OptIn(ExperimentalCoroutinesApi::class)
class KeyEventsTest {
    private class Rig(private val scope: TestScope, usbName: String, private val identity: String) : MidiTransport {
        val settings = InMemorySettingsStore()
        val keys = RecordingKeyListener()
        val device = MutableStateFlow<UsbMidiDevice?>(null)
        override val connected: StateFlow<UsbMidiDevice?> = device
        override var sink: MidiSink? = null
        val link = Fm1LinkCore(
            transport = this,
            settings = settings,
            scheduleAfter = { _, _ -> },
            clock = { now },
            scope = scope.backgroundScope,
        )
        private val now get() = scope.testScheduler.currentTime * 1_000_000L

        init {
            link.keyListener = keys
            link.start()
            device.value = UsbMidiDevice(usbName)
            scope.advanceTimeBy(600)
            assertIs<LinkState.Ready>(link.state.value)
        }

        override fun send(message: GatedMessage, atNanos: Long): Boolean {
            if (message.copyBytes().contentEquals(IdentityProtocol.shortQuery())) {
                sink?.onSysEx(IdentityProtocol.buildReplyFrame(identity.encodeToByteArray().copyOf(27)), 0)
            }
            return true
        }

        fun plays(channel: Int, note: Int, velocity: Int = 90) = sink!!.onShort(0x8F + channel, note, velocity, now)
        fun letsGo(channel: Int, note: Int) = sink!!.onShort(0x7F + channel, note, 0, now)
        val heard get() = keys.notes.map { it.channel to it.note }
    }

    private fun test(body: suspend TestScope.() -> Unit) = runTest(UnconfinedTestDispatcher()) { body() }
    private fun TestScope.melodee() = Rig(this, "Melodee FM-1", "FM-1_91061")
    private fun TestScope.fomni() = Rig(this, "FoMni FM-1", "FM-1_8000501")

    @Test
    fun only_the_chosen_channel() = test {
        val fm1 = melodee()
        for (channel in 1..16) {
            fm1.plays(channel, 60)
            fm1.letsGo(channel, 60)
        }
        assertEquals(listOf(1 to 60, 1 to 60), fm1.heard)

        // Changing the channel with a key down lets that key go.
        fm1.plays(1, 64)
        fm1.settings.update { it.copy(sampleKeysChannel = 3) }
        assertEquals(1, fm1.keys.releaseAllCount)
        fm1.letsGo(1, 64)
        fm1.plays(1, 65)
        fm1.plays(3, 66)
        assertEquals(3 to 66, fm1.heard.last())
        assertEquals(4, fm1.heard.size)
    }

    @Test
    fun fomni_strum_events() = test {
        val fm1 = fomni()
        fm1.settings.update { TomoSettings(sampleKeysChannel = 2) } // no use on FoMni-1: 2 is the chord
        fm1.plays(1, 67)
        fm1.plays(2, 55)
        fm1.plays(3, 43)
        fm1.plays(10, 36)
        assertEquals(listOf(1 to 67), fm1.heard)
        fm1.letsGo(1, 67)
        assertTrue(fm1.keys.held.isEmpty())

        // Tomo's own ribbon comes back as a string of the chord, not as the note Tomo sent.
        fm1.link.perform(PlayGesture.Strum(4))
        advanceTimeBy(15)
        fm1.plays(1, 72)
        advanceTimeBy(100)
        fm1.letsGo(1, 72)
        assertEquals(2, fm1.heard.size)

        advanceTimeBy(100)
        fm1.plays(1, 72)
        assertEquals(1 to 72, fm1.heard.last())
    }

    @Test
    fun unplug_or_disarm_releases() = test {
        val fm1 = melodee()
        fm1.plays(1, 60)
        fm1.link.keyListener = null
        assertEquals(1, fm1.keys.releaseAllCount)
        fm1.letsGo(1, 60)
        assertEquals(1, fm1.heard.size)

        val again = RecordingKeyListener()
        fm1.link.keyListener = again
        fm1.plays(1, 62)
        fm1.device.value = null
        assertEquals(1, again.releaseAllCount)
        assertTrue(again.held.isEmpty())

        // Nothing held: nothing to let go.
        fm1.link.keyListener = null
        assertEquals(1, again.releaseAllCount)
    }

    @Test
    fun key_to_listener_under_2_ms() = runBlocking<Unit> {
        // The way on the phone: one thread writes to the inbox, one reads, parses and passes on.
        val inbox = Inbox()
        val waits = ArrayList<Long>()
        val events = KeyEvents().apply {
            listener = object : Fm1KeyListener {
                override fun onNote(channel: Int, note: Int, velocity: Int, nanos: Long) {
                    waits += System.nanoTime() - nanos
                }
                override fun onReleaseAll() = Unit
            }
        }
        val sink = object : MidiSink {
            val echo = EchoFilter()
            override fun onShort(status: Int, data1: Int, data2: Int, nanos: Long) {
                if (status in 0x80..0x9F && echo.shouldAcceptIncoming(status, data1, data2, nanos)) {
                    events.onNote((status and 0x0F) + 1, data1, if (status < 0x90) 0 else data2, nanos)
                }
            }
            override fun onSysEx(bytes: ByteArray, nanos: Long) = Unit
            override fun onLost(nanos: Long) = error("lost messages at a speed no cable reaches")
        }
        val reader = thread {
            val parser = MidiParser(sink)
            while (true) {
                when (val entry = inbox.pollWait(500) ?: break) {
                    is Inbox.Entry.Data -> parser.feed(entry.bytes, 0, entry.bytes.size, entry.nanos)
                    is Inbox.Entry.Lost -> sink.onLost(entry.nanos)
                }
            }
        }
        // Eight tracks playing at once and a clock, every millisecond for 3 seconds. USB MIDI cannot carry more.
        val others = ByteArray(8 * 3 + 1) { if (it == 24) 0xF8.toByte() else byteArrayOf((0x91 + it / 3).toByte(), 50, 90)[it % 3] }
        repeat(3_000) { i ->
            val note = (48 + i / 2 % 27).toByte()
            val key = byteArrayOf(if (i % 2 == 0) 0x90.toByte() else 0x80.toByte(), note, if (i % 2 == 0) 90 else 0)
            inbox.offer(others + key, nanos = System.nanoTime())
            TimeUnit.MICROSECONDS.sleep(900)
        }
        reader.join()
        assertEquals(3_000, waits.size)
        waits.sort()
        assertTrue(waits[waits.size * 95 / 100] < 2_000_000, "95 of 100 within ${waits[waits.size * 95 / 100] / 1e6} ms")
    }
}
