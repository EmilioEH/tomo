package com.emilioeh.tomo.midi

import com.emilioeh.tomo.contracts.BeatClock
import com.emilioeh.tomo.contracts.Chord
import com.emilioeh.tomo.contracts.ChordQuality
import com.emilioeh.tomo.contracts.ChipSource
import com.emilioeh.tomo.contracts.DrumVoice
import com.emilioeh.tomo.contracts.FirmwareId
import com.emilioeh.tomo.contracts.LinkState
import com.emilioeh.tomo.contracts.PlayGesture
import com.emilioeh.tomo.contracts.TomoSettings
import com.emilioeh.tomo.fakes.InMemorySettingsStore
import com.emilioeh.tomo.fakes.RecordingKeyListener
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

@OptIn(ExperimentalCoroutinesApi::class)
class Fm1LinkCoreTest {
    private class ScriptedTransport(
        private val onSend: ScriptedTransport.(ByteArray, Long) -> Boolean = { _, _ -> true },
    ) : MidiTransport {
        val deviceFlow = MutableStateFlow<UsbMidiDevice?>(null)
        override val connected: StateFlow<UsbMidiDevice?> = deviceFlow
        override var sink: MidiSink? = null

        val sent = CopyOnWriteArrayList<ByteArray>()

        /** Screen Reader questions, kept apart from the music. */
        val asked = CopyOnWriteArrayList<ByteArray>()

        override fun send(message: GatedMessage, atNanos: Long): Boolean {
            val bytes = message.copyBytes()
            if (bytes.size == 7 && bytes[1] == 0x7D.toByte()) {
                asked += bytes
                return true
            }
            sent += bytes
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
    fun ready_only_after_identity_and_open_port() = runTest(UnconfinedTestDispatcher()) {
        val transport = ScriptedTransport() // stays silent until test replies
        val link = Fm1LinkCore(
            transport = transport,
            settings = InMemorySettingsStore(),
            scheduleAfter = { _, action -> action() },
            scope = backgroundScope,
        )
        val states = mutableListOf<LinkState>()
        backgroundScope.launch { link.state.collect { states += it } }

        link.start()
        transport.deviceFlow.value = UsbMidiDevice("Melodee FM-1")
        runCurrent()

        // Cable alone must never report Ready.
        assertEquals(LinkState.Unplugged, states[0])
        assertIs<LinkState.Connecting>(link.state.value)

        transport.replyIdentity("FM-1_91061")
        runCurrent()

        val ready = assertIs<LinkState.Ready>(link.state.value)
        assertEquals(FirmwareId.MELODEE, ready.profile.id)
        assertEquals("1.6.1", ready.version)
        assertEquals(listOf(LinkState.Unplugged, LinkState.Connecting("Melodee FM-1"), ready), states)
    }

    @Test
    fun ask_then_remember() = runTest(UnconfinedTestDispatcher()) {
        val settings = InMemorySettingsStore()
        val transport = ScriptedTransport { bytes, _ ->
            if (bytes.contentEquals(IdentityProtocol.shortQuery())) replyIdentity("FM-1_900")
            true
        }
        val link = Fm1LinkCore(
            transport = transport,
            settings = settings,
            scheduleAfter = { _, action -> action() },
            scope = backgroundScope,
        )
        link.start()

        transport.deviceFlow.value = UsbMidiDevice("Felucca")
        advanceTimeBy(501L)
        runCurrent()

        val ask = assertIs<LinkState.AskWhichFirmware>(link.state.value)
        assertEquals(listOf(FirmwareId.SLOOP, FirmwareId.ORBIT, FirmwareId.FELUCCA), ask.choices)

        link.chooseFirmware(FirmwareId.SLOOP)
        runCurrent()
        assertEquals(FirmwareId.SLOOP, assertIs<LinkState.Ready>(link.state.value).profile.id)
        assertEquals("SLOOP", settings.settings.first().firmwareByUsbName["Felucca"])

        // Unplug and replug: remembered choice opens Ready without asking.
        transport.deviceFlow.value = null
        runCurrent()
        transport.deviceFlow.value = UsbMidiDevice("Felucca")
        advanceTimeBy(501L)
        runCurrent()

        assertEquals(FirmwareId.SLOOP, assertIs<LinkState.Ready>(link.state.value).profile.id)
    }

    @Test
    fun chip_badge() = runTest(UnconfinedTestDispatcher()) {
        val settings = InMemorySettingsStore(TomoSettings(flashChip = "UC25HQ80"))
        val transport = ScriptedTransport { bytes, _ ->
            if (bytes.contentEquals(IdentityProtocol.shortQuery())) {
                replyIdentity("FM-1_91061", byteArrayOf(0, 0, 0))
            }
            true
        }
        val link = Fm1LinkCore(
            transport = transport,
            settings = settings,
            scheduleAfter = { _, action -> action() },
            scope = backgroundScope,
        )
        link.start()
        transport.deviceFlow.value = UsbMidiDevice("Melodee FM-1")
        runCurrent()

        val ready = assertIs<LinkState.Ready>(link.state.value)
        assertEquals("UC25HQ80", ready.chip)
        assertEquals(ChipSource.SET_BY_YOU, ready.chipSource)
    }

    @Test
    fun unplug_mid_chord() = runTest(UnconfinedTestDispatcher()) {
        val transport = ScriptedTransport { bytes, _ ->
            if (bytes.contentEquals(IdentityProtocol.shortQuery())) replyIdentity("FM-1_91061")
            true
        }
        val keys = RecordingKeyListener()
        val link = Fm1LinkCore(
            transport = transport,
            settings = InMemorySettingsStore(),
            scheduleAfter = { _, action -> action() },
            scope = backgroundScope,
        ).apply { keyListener = keys }
        link.start()

        transport.deviceFlow.value = UsbMidiDevice("Melodee FM-1")
        runCurrent()
        assertTrue(link.perform(PlayGesture.PlayChord(Chord(0, ChordQuality.MAJOR), 100)))
        transport.sink?.onShort(0x90, 60, 100, nanos = 10L)

        // Unplug twice: listener gets exactly one release-all.
        transport.deviceFlow.value = null
        transport.deviceFlow.value = null
        runCurrent()

        assertEquals(1, keys.releaseAllCount)
        assertEquals(emptySet(), keys.held)
        assertEquals(LinkState.Unplugged, link.state.value)

        // Plugging in again starts with nothing held.
        transport.sent.clear()
        transport.deviceFlow.value = UsbMidiDevice("Melodee FM-1")
        runCurrent()
        // The FM-1 has a battery, so the chord may still ring there: that is the first thing to end.
        assertContentEquals(hex("80 30 00 80 34 00 80 37 00 B0 7B 00"), transport.sent.last())
        assertTrue(link.perform(PlayGesture.LetGoOfEverything))
        assertContentEquals(hex("B0 7B 00"), transport.sent.last())
    }

    @Test
    fun lost_messages_release_all() = runTest(UnconfinedTestDispatcher()) {
        val transport = ScriptedTransport { bytes, _ ->
            if (bytes.contentEquals(IdentityProtocol.shortQuery())) replyIdentity("FM-1_91061")
            true
        }
        val keys = RecordingKeyListener()
        val link = Fm1LinkCore(
            transport = transport,
            settings = InMemorySettingsStore(),
            scheduleAfter = { _, action -> action() },
            scope = backgroundScope,
        ).apply { keyListener = keys }
        link.start()
        transport.deviceFlow.value = UsbMidiDevice("Melodee FM-1")
        runCurrent()

        transport.sink?.onShort(0x90, 64, 100, nanos = 10L)
        transport.sink?.onLost(nanos = 20L)

        assertEquals(1, keys.releaseAllCount)
        assertEquals(emptySet(), keys.held)
    }

    @Test
    fun let_go_of_everything() = runTest(UnconfinedTestDispatcher()) {
        // 1. Melodee sends note-offs plus CC 123.
        val melodeeTransport = ScriptedTransport { bytes, _ ->
            if (bytes.contentEquals(IdentityProtocol.shortQuery())) replyIdentity("FM-1_91061")
            true
        }
        val melodeeLink = Fm1LinkCore(
            transport = melodeeTransport,
            settings = InMemorySettingsStore(),
            scheduleAfter = { _, _ -> },
            scope = backgroundScope,
        )
        melodeeLink.start()
        melodeeTransport.deviceFlow.value = UsbMidiDevice("Melodee FM-1")
        runCurrent()
        melodeeTransport.sent.clear()
        assertTrue(melodeeLink.perform(PlayGesture.Pad(60, 100)))
        assertTrue(melodeeLink.perform(PlayGesture.LetGoOfEverything))
        assertContentEquals(hex("80 3C 00 B0 7B 00"), melodeeTransport.sent.last())

        // 2. FoMni-1 sends note-offs only, never CC 123.
        val fomniTransport = ScriptedTransport { bytes, _ ->
            when {
                bytes.contentEquals(IdentityProtocol.shortQuery()) -> replyIdentity("FM-1_800")
                bytes.contentEquals(IdentityProtocol.fullQuery()) -> replyIdentity("FM-1_8000501")
            }
            true
        }
        val fomniLink = Fm1LinkCore(
            transport = fomniTransport,
            settings = InMemorySettingsStore(),
            scheduleAfter = { _, _ -> },
            scope = backgroundScope,
        )
        fomniLink.start()
        fomniTransport.deviceFlow.value = UsbMidiDevice("FoMni FM-1")
        runCurrent()
        fomniTransport.sent.clear()
        assertTrue(fomniLink.perform(PlayGesture.PlayChord(Chord(0, ChordQuality.MAJOR), 100)))
        assertTrue(fomniLink.perform(PlayGesture.LetGoOfEverything))
        assertContentEquals(hex("81 30 00 81 34 00 81 37 00"), fomniTransport.sent.last())
        assertFalse(fomniTransport.sent.any { it.contains(123.toByte()) })
    }

    @Test
    fun perform_from_many_threads() = runTest(UnconfinedTestDispatcher()) {
        val scheduled = CopyOnWriteArrayList<() -> Unit>()
        val transport = ScriptedTransport { bytes, _ ->
            if (bytes.contentEquals(IdentityProtocol.shortQuery())) replyIdentity("FM-1_91061")
            true
        }
        val link = Fm1LinkCore(
            transport = transport,
            settings = InMemorySettingsStore(),
            scheduleAfter = { _, action -> scheduled += action },
            scope = backgroundScope,
        )
        link.start()
        transport.deviceFlow.value = UsbMidiDevice("Melodee FM-1")
        runCurrent()
        transport.sent.clear()

        val threads = 8
        val total = 10_000
        val perThread = total / threads
        val pool = Executors.newFixedThreadPool(threads)
        val latch = CountDownLatch(threads)
        try {
            repeat(threads) { t ->
                pool.execute {
                    try {
                        repeat(perThread) { i ->
                            val note = 48 + ((t * 13 + i) % 24)
                            if (i % 5 == 0) {
                                link.perform(PlayGesture.Drum(DrumVoice.KICK, 100))
                            } else {
                                link.perform(PlayGesture.Pad(note, 100))
                                link.perform(PlayGesture.Pad(note, 0))
                            }
                        }
                    } finally {
                        latch.countDown()
                    }
                }
            }
            assertTrue(latch.await(30, TimeUnit.SECONDS))
        } finally {
            pool.shutdownNow()
        }

        // Fire all delayed drum note-offs, then release anything still held.
        scheduled.forEach { it() }
        assertTrue(link.perform(PlayGesture.LetGoOfEverything))

        // Count final balance per (channel, note): zero stuck notes!
        val active = HashMap<Pair<Int, Int>, Int>()
        for (packet in transport.sent) {
            forEachChannelMessage(packet) { status, d1, d2 ->
                val ch = status and 0x0F
                val type = status and 0xF0
                val key = ch to d1
                if (type == 0x90 && d2 > 0) {
                    active[key] = (active[key] ?: 0) + 1
                } else if (type == 0x80 || (type == 0x90 && d2 == 0)) {
                    active[key] = ((active[key] ?: 0) - 1).coerceAtLeast(0)
                }
            }
        }
        assertTrue(active.values.all { it == 0 }, "Expected zero stuck notes, found $active")
        advanceTimeBy(1)
    }

    @Test
    fun stop_mid_chord_releases_notes() = runTest(UnconfinedTestDispatcher()) {
        // 1. Melodee: held chord + pending drum note-off are released before stopTransport().
        val delayedMelodee = mutableListOf<() -> Unit>()
        var melodeeTransportStopped = false
        val stoppedAtSend = mutableListOf<Boolean>()
        lateinit var melodeeTransport: ScriptedTransport
        melodeeTransport = ScriptedTransport { bytes, _ ->
            stoppedAtSend += melodeeTransportStopped
            if (bytes.contentEquals(IdentityProtocol.shortQuery())) replyIdentity("FM-1_91061")
            true
        }
        val melodeeLink = Fm1LinkCore(
            transport = melodeeTransport,
            settings = InMemorySettingsStore(),
            stopTransport = { melodeeTransportStopped = true },
            scheduleAfter = { _, action -> delayedMelodee += action },
            scope = backgroundScope,
        )
        melodeeLink.start()
        melodeeTransport.deviceFlow.value = UsbMidiDevice("Melodee FM-1")
        runCurrent()

        assertTrue(melodeeLink.perform(PlayGesture.PlayChord(Chord(0, ChordQuality.MAJOR), 100)))
        assertTrue(melodeeLink.perform(PlayGesture.Drum(DrumVoice.KICK, 100)))
        melodeeTransport.sent.clear()
        stoppedAtSend.clear()

        melodeeLink.stop()

        assertEquals(1, melodeeTransport.sent.size)
        assertContentEquals(
            hex("80 30 00 80 34 00 80 37 00 83 24 00 B0 7B 00 B3 7B 00"),
            melodeeTransport.sent.single(),
        )
        assertEquals(listOf(false), stoppedAtSend)
        assertTrue(melodeeTransportStopped)

        delayedMelodee.forEach { it() }
        assertEquals(1, melodeeTransport.sent.size)

        // 2. FoMni-1: releases chord note-offs without CC 123 before stopTransport().
        var fomniTransportStopped = false
        val fomniStoppedAtSend = mutableListOf<Boolean>()
        val fomniTransport = ScriptedTransport { bytes, _ ->
            fomniStoppedAtSend += fomniTransportStopped
            when {
                bytes.contentEquals(IdentityProtocol.shortQuery()) -> replyIdentity("FM-1_800")
                bytes.contentEquals(IdentityProtocol.fullQuery()) -> replyIdentity("FM-1_8000501")
            }
            true
        }
        val fomniLink = Fm1LinkCore(
            transport = fomniTransport,
            settings = InMemorySettingsStore(),
            stopTransport = { fomniTransportStopped = true },
            scheduleAfter = { _, _ -> },
            scope = backgroundScope,
        )
        fomniLink.start()
        fomniTransport.deviceFlow.value = UsbMidiDevice("FoMni FM-1")
        runCurrent()

        assertTrue(fomniLink.perform(PlayGesture.PlayChord(Chord(0, ChordQuality.MAJOR), 100)))
        fomniTransport.sent.clear()
        fomniStoppedAtSend.clear()

        fomniLink.stop()

        assertEquals(1, fomniTransport.sent.size)
        assertContentEquals(hex("81 30 00 81 34 00 81 37 00"), fomniTransport.sent.single())
        assertFalse(fomniTransport.sent.single().contains(123.toByte()))
        assertEquals(listOf(false), fomniStoppedAtSend)
        assertTrue(fomniTransportStopped)
    }

    @Test
    fun change_firmware_mid_chord_releases_notes() = runTest(UnconfinedTestDispatcher()) {
        val delayed = mutableListOf<() -> Unit>()
        val transport = ScriptedTransport { bytes, _ ->
            if (bytes.contentEquals(IdentityProtocol.shortQuery())) replyIdentity("FM-1_91061")
            true
        }
        val link = Fm1LinkCore(
            transport = transport,
            settings = InMemorySettingsStore(),
            scheduleAfter = { _, action -> delayed += action },
            scope = backgroundScope,
        )
        link.start()
        transport.deviceFlow.value = UsbMidiDevice("Melodee FM-1")
        runCurrent()

        // 1. Melodee -> FoMni-1 releases chord + pending snare note-off (plus CC 123).
        assertTrue(link.perform(PlayGesture.PlayChord(Chord(0, ChordQuality.MAJOR), 100)))
        assertTrue(link.perform(PlayGesture.Drum(DrumVoice.SNARE, 100)))
        transport.sent.clear()

        link.chooseFirmware(FirmwareId.FOMNI)
        runCurrent()

        assertEquals(1, transport.sent.size)
        assertContentEquals(
            hex("80 30 00 80 34 00 80 37 00 83 26 00 B0 7B 00 B3 7B 00"),
            transport.sent.single(),
        )
        assertEquals(FirmwareId.FOMNI, assertIs<LinkState.Ready>(link.state.value).profile.id)

        // Old generation delayed drum note-off must not double-send.
        delayed.forEach { it() }
        assertEquals(1, transport.sent.size)

        // New FoMni-1 session starts with nothing held.
        assertTrue(link.perform(PlayGesture.LetGoOfEverything))
        assertEquals(1, transport.sent.size)

        // 2. FoMni-1 -> Melodee releases FoMni-1 chord note-offs without CC 123.
        assertTrue(link.perform(PlayGesture.PlayChord(Chord(0, ChordQuality.MAJOR), 100)))
        transport.sent.clear()

        link.chooseFirmware(FirmwareId.MELODEE)
        runCurrent()

        assertEquals(1, transport.sent.size)
        assertContentEquals(hex("81 30 00 81 34 00 81 37 00"), transport.sent.single())
        assertFalse(transport.sent.single().contains(123.toByte()))
        assertEquals(FirmwareId.MELODEE, assertIs<LinkState.Ready>(link.state.value).profile.id)
    }

    @Test
    fun knobs_are_thinned_and_a_pressed_pedal_is_let_go() = runTest(UnconfinedTestDispatcher()) {
        val delayed = mutableListOf<() -> Unit>()
        val transport = ScriptedTransport { bytes, _ ->
            if (bytes.contentEquals(IdentityProtocol.shortQuery())) replyIdentity("FM-1_953")
            true
        }
        val link = Fm1LinkCore(
            transport = transport,
            settings = InMemorySettingsStore(),
            scheduleAfter = { _, action -> delayed += action },
            clock = { 1_000L },
            scope = backgroundScope,
        )
        link.start()
        transport.deviceFlow.value = UsbMidiDevice("Felucca")
        advanceTimeBy(501L) // a three-digit answer asks for the full one, which never comes
        runCurrent()
        transport.sent.clear()

        for (i in 0..127) assertTrue(link.perform(PlayGesture.Knob("cutoff", i / 127f)))
        assertEquals(1, transport.sent.size)
        assertEquals(1, delayed.size)
        delayed.removeAt(0)()
        assertContentEquals(hex("B0 4A 7F"), transport.sent.last())
        assertFalse(link.perform(PlayGesture.Knob("no such knob", 1f)))

        link.perform(PlayGesture.Knob("pedal", 1f))
        link.perform(PlayGesture.Pad(60, 100))
        link.perform(PlayGesture.LetGoOfEverything)
        assertContentEquals(hex("80 3C 00 B0 40 00 B0 7B 00"), transport.sent.last())

        // A move that still waits when the cable comes out must not reach the next FM-1.
        link.perform(PlayGesture.Knob("level", 0.1f))
        link.perform(PlayGesture.Knob("level", 0.9f))
        transport.deviceFlow.value = null
        runCurrent()
        val count = transport.sent.size
        delayed.forEach { it() }
        assertEquals(count, transport.sent.size)
    }

    @Test
    fun plug_in_while_playing_joins_on_the_next_bar() = runTest(UnconfinedTestDispatcher()) {
        val sentWithTime = CopyOnWriteArrayList<Pair<ByteArray, Long>>()
        val transport = object : MidiTransport {
            val deviceFlow = MutableStateFlow<UsbMidiDevice?>(null)
            override val connected: StateFlow<UsbMidiDevice?> = deviceFlow
            override var sink: MidiSink? = null

            override fun send(message: GatedMessage, atNanos: Long): Boolean {
                val bytes = message.copyBytes()
                sentWithTime += bytes to atNanos
                if (bytes.contentEquals(IdentityProtocol.shortQuery())) {
                    val payload = "FM-1_91061".encodeToByteArray().copyOf(27)
                    sink?.onSysEx(IdentityProtocol.buildReplyFrame(payload), nanos = 100L)
                }
                return true
            }
        }
        val link = Fm1LinkCore(
            transport = transport,
            settings = InMemorySettingsStore(),
            scheduleAfter = { _, _ -> },
            clock = { testScheduler.currentTime * 1_000_000L },
            scope = backgroundScope,
        )
        link.start()
        link.driveClock(BeatClock(running = true, bpm = 120.0, barOneNanos = 0L))

        advanceTimeBy(500L)
        runCurrent()
        assertTrue(sentWithTime.isEmpty())

        transport.deviceFlow.value = UsbMidiDevice("Melodee FM-1")
        runCurrent()

        advanceTimeBy(1440L) // t = 1940 ms, still > 50 ms before Bar 2 (2000 ms)
        runCurrent()
        assertTrue(sentWithTime.none { it.first.size == 1 && (it.first[0].toInt() and 0xFF) in listOf(0xFA, 0xF8) })

        advanceTimeBy(20L) // t = 1960 ms, within 50 ms lookahead of Bar 2 (2000 ms)
        runCurrent()
        val clockEvents = sentWithTime.filter { it.first.size == 1 && (it.first[0].toInt() and 0xFF) in listOf(0xFA, 0xF8) }
        assertEquals(2, clockEvents.size)
        assertEquals(0xFA, clockEvents[0].first[0].toInt() and 0xFF)
        assertEquals(2_000_000_000L, clockEvents[0].second)
        assertEquals(0xF8, clockEvents[1].first[0].toInt() and 0xFF)
        assertEquals(2_000_000_000L, clockEvents[1].second)

        link.stop()
    }

    @Test
    fun incoming_clock_ignored_while_leading() = runTest(UnconfinedTestDispatcher()) {
        val incomingClock = mutableListOf<Int>()
        val transport = ScriptedTransport { bytes, _ ->
            if (bytes.contentEquals(IdentityProtocol.shortQuery())) replyIdentity("FM-1_91061")
            true
        }
        val keys = RecordingKeyListener()
        val link = Fm1LinkCore(
            transport = transport,
            settings = InMemorySettingsStore(),
            scheduleAfter = { _, _ -> },
            clock = { testScheduler.currentTime * 1_000_000L },
            scope = backgroundScope,
            onIncomingClockMessage = { status, _, _, _ -> incomingClock += status },
        ).apply { keyListener = keys }
        link.start()
        transport.deviceFlow.value = UsbMidiDevice("Melodee FM-1")
        runCurrent()

        link.driveClock(BeatClock(running = true, bpm = 120.0, barOneNanos = 0L))
        advanceTimeBy(60L)
        runCurrent()
        val ticksBefore = transport.sent.count { it.size == 1 && (it[0].toInt() and 0xFF) == 0xF8 }
        assertTrue(ticksBefore > 0)

        // Inject incoming clock & transport messages while leading.
        listOf(0xFA, 0xF8, 0xFB, 0xFC, 0xF2).forEach { status ->
            val d1 = if (status == 0xF2) 4 else -1
            val d2 = if (status == 0xF2) 0 else -1
            transport.sink?.onShort(status, d1, d2, nanos = 100L)
        }
        assertTrue(incomingClock.isEmpty())
        assertEquals(null, link.externalClock.value)
        assertEquals(0, keys.releaseAllCount)
        assertTrue(keys.held.isEmpty())

        // Outgoing ticks keep flowing undisturbed.
        advanceTimeBy(100L)
        runCurrent()
        val ticksAfter = transport.sent.count { it.size == 1 && (it[0].toInt() and 0xFF) == 0xF8 }
        assertTrue(ticksAfter > ticksBefore)

        // Calling driveClock(null) sends 0xFC, stops ticks, and lets incoming clock through again.
        link.driveClock(null)
        assertEquals(0xFC, transport.sent.last()[0].toInt() and 0xFF)
        val countAtStop = transport.sent.size
        advanceTimeBy(100L)
        runCurrent()
        assertEquals(countAtStop, transport.sent.size)

        transport.sink?.onShort(0xF8, -1, -1, nanos = 200L)
        assertEquals(listOf(0xF8), incomingClock)

        link.stop()
    }

    @Test
    fun no_key_light_is_left_on() = runTest(UnconfinedTestDispatcher()) {
        val transport = ScriptedTransport { bytes, _ ->
            if (bytes.contentEquals(IdentityProtocol.shortQuery())) replyIdentity("FM-1_016")
            true
        }
        val link = Fm1LinkCore(
            transport = transport,
            settings = InMemorySettingsStore(),
            scheduleAfter = { _, _ -> },
            scope = backgroundScope,
        )
        link.start()
        transport.deviceFlow.value = UsbMidiDevice("FM-1")
        advanceTimeBy(501L)
        runCurrent()
        assertEquals(FirmwareId.STOCK_V16, assertIs<LinkState.Ready>(link.state.value).profile.id)

        // Letting go of the music leaves the lights alone.
        listOf(0, 4, 7).forEach { assertTrue(link.perform(PlayGesture.KeyLight(it, true))) }
        link.perform(PlayGesture.Pad(60, 100))
        link.perform(PlayGesture.LetGoOfEverything)
        assertContentEquals(hex("80 3C 00 B0 7B 00"), transport.sent.last())
        assertEquals(null, link.readout.value.chord)

        // The cable comes out with three lights on: the next plug-in turns every light off.
        transport.deviceFlow.value = null
        runCurrent()
        transport.sent.clear()
        transport.deviceFlow.value = UsbMidiDevice("FM-1")
        advanceTimeBy(501L)
        runCurrent()
        val off = transport.sent.last()
        assertEquals((0..26).flatMap { listOf(0x90, it, 0) }, off.map { it.toInt() and 0xFF })

        // And so does closing Tomo.
        link.perform(PlayGesture.KeyLight(26, true))
        link.stop()
        assertContentEquals(hex("80 1A 00 B0 7B 00"), transport.sent.last())
    }

    @Test
    fun fm1_clock_is_passed_on_until_it_goes_quiet_or_tomo_leads() = runTest(UnconfinedTestDispatcher()) {
        val transport = ScriptedTransport { bytes, _ ->
            if (bytes.contentEquals(IdentityProtocol.shortQuery())) replyIdentity("FM-1_91061")
            true
        }
        val link = Fm1LinkCore(
            transport = transport,
            settings = InMemorySettingsStore(),
            scheduleAfter = { _, _ -> },
            clock = { testScheduler.currentTime * 1_000_000L },
            scope = backgroundScope,
        )
        link.start()
        transport.deviceFlow.value = UsbMidiDevice("Melodee FM-1")
        runCurrent()
        fun ticks(count: Int) = repeat(count) {
            transport.sink?.onShort(0xF8, -1, -1, testScheduler.currentTime * 1_000_000L)
            advanceTimeBy(20) // 125 beats a minute
        }

        ticks(60)
        assertEquals(125.0, link.externalClock.value!!.bpm, 0.01)
        assertFalse(link.externalClock.value!!.running)
        transport.sink?.onShort(0xFA, -1, -1, testScheduler.currentTime * 1_000_000L)
        ticks(10)
        assertTrue(link.externalClock.value!!.running)
        advanceTimeBy(1_500)
        assertFalse(link.externalClock.value!!.running)

        link.driveClock(BeatClock(running = false, bpm = 90.0, barOneNanos = 0L))
        assertEquals(null, link.externalClock.value)
        ticks(60)
        assertEquals(null, link.externalClock.value)
        link.driveClock(null)
        ticks(60)
        assertEquals(125.0, link.externalClock.value!!.bpm, 0.01)
        transport.deviceFlow.value = null
        runCurrent()
        assertEquals(null, link.externalClock.value)
    }

}
