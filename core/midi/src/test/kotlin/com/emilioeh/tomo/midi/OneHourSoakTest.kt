package com.emilioeh.tomo.midi

import com.emilioeh.tomo.contracts.BeatClock
import com.emilioeh.tomo.contracts.Chord
import com.emilioeh.tomo.contracts.ChordQuality
import com.emilioeh.tomo.contracts.DrumVoice
import com.emilioeh.tomo.contracts.Fm1KeyListener
import com.emilioeh.tomo.contracts.GroovePart
import com.emilioeh.tomo.contracts.LinkState
import com.emilioeh.tomo.contracts.PlayGesture
import com.emilioeh.tomo.fakes.InMemorySettingsStore
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest

/**
 * One hour in test time against a pretend FM-1 that remembers what sounds on it. The cable goes in and out
 * every 30 seconds, each time with another firmware, while both sides play as fast as they can.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class OneHourSoakTest {
    private class PretendFm1(private val nanos: () -> Long) : MidiTransport {
        val device = MutableStateFlow<UsbMidiDevice?>(null)
        override val connected: StateFlow<UsbMidiDevice?> = device
        override var sink: MidiSink? = null
        var identity = ""
        val sounding = HashSet<Int>()
        val pedals = HashSet<Int>()
        var messages = 0L
        var starts = 0
        private val asParser = MidiParser(object : MidiSink {
            override fun onShort(status: Int, data1: Int, data2: Int, nanos: Long) {
                messages++
                val channel = status and 0x0F
                when (status and 0xF0) {
                    0x90 -> if (data2 > 0) sounding += channel * 128 + data1 else sounding -= channel * 128 + data1
                    0x80 -> sounding -= channel * 128 + data1
                    0xB0 -> if (data1 == 64) if (data2 >= 64) pedals += channel else pedals -= channel
                    0xF0 -> if (status == 0xFA) starts++
                }
            }

            override fun onSysEx(bytes: ByteArray, nanos: Long) {
                if (bytes.contentEquals(IdentityProtocol.shortQuery())) {
                    sink?.onSysEx(IdentityProtocol.buildReplyFrame(identity.encodeToByteArray().copyOf(27)), nanos())
                }
            }

            override fun onLost(nanos: Long) = Unit
        })

        override fun send(message: GatedMessage, atNanos: Long): Boolean {
            if (device.value == null) return false
            val bytes = message.copyBytes()
            asParser.feed(bytes, 0, bytes.size, 0)
            return true
        }
    }

    /** Counts without keeping: a list of an hour of notes would look like a leak. */
    private class Held : Fm1KeyListener {
        val keys = HashSet<Int>()
        var notes = 0
        override fun onNote(channel: Int, note: Int, velocity: Int, nanos: Long) {
            notes++
            if (velocity > 0) keys += note else keys -= note
        }
        override fun onReleaseAll() = keys.clear()
    }

    private val firmwares = listOf(
        "Melodee FM-1" to "FM-1_91061",
        "FoMni FM-1" to "FM-1_8000501",
        "LOOM-8 FM-1" to "FM-1_10010203",
        "FM-1" to "FM-1_016",
        "Felucca" to "FM-1_953",
    )

    private fun usedMemory(): Long {
        repeat(3) {
            System.gc()
            Thread.sleep(30)
        }
        return Runtime.getRuntime().run { totalMemory() - freeMemory() }
    }

    @Test
    fun one_hour_soak() = runTest(UnconfinedTestDispatcher()) {
        val now = { testScheduler.currentTime * 1_000_000L }
        val fm1 = PretendFm1(now)
        val keys = Held()
        val jobs = Job(backgroundScope.coroutineContext.job)
        val linkScope = CoroutineScope(backgroundScope.coroutineContext + jobs)
        val link = Fm1LinkCore(
            transport = fm1,
            settings = InMemorySettingsStore(),
            scheduleAfter = { ms, action -> backgroundScope.launch { delay(ms); action() } },
            clock = now,
            scope = linkScope,
        )
        link.keyListener = keys
        link.start()

        val random = Random(1)
        val gestures: List<() -> PlayGesture> = listOf(
            { PlayGesture.PlayChord(if (random.nextInt(4) == 0) null else Chord(random.nextInt(12), ChordQuality.entries.random(random))) },
            { PlayGesture.Strum(random.nextInt(16)) },
            { PlayGesture.Pad(random.nextInt(128), random.nextInt(2) * 100) },
            { PlayGesture.Drum(DrumVoice.entries.random(random)) },
            { PlayGesture.Throw(random.nextInt(72, 96), random.nextBoolean()) },
            { PlayGesture.KeyLight(random.nextInt(27), random.nextBoolean()) },
            { PlayGesture.Knob(listOf("cutoff", "pedal", "filter_q", "page_1", "level").random(random), random.nextFloat()) },
            { if (random.nextInt(20) == 0) PlayGesture.LetGoOfEverything else PlayGesture.Scene(random.nextInt(8)) },
        )
        var memoryEarly = 0L
        var jobsEarly = 0
        repeat(120) { turn ->
            val (usb, identity) = firmwares[turn % firmwares.size]
            val tomoLeads = turn % 2 == 0
            fm1.identity = identity
            fm1.sounding.clear() // it has been unplugged; what rings on it is its own business
            fm1.pedals.clear()
            link.driveClock(if (tomoLeads) BeatClock(true, 90.0 + turn, now()) else null)
            fm1.device.value = UsbMidiDevice(usb)
            advanceTimeBy(1_000)
            val ready = assertIs<LinkState.Ready>(link.state.value, "turn $turn")
            assertTrue(keys.keys.isEmpty())

            if (!tomoLeads) fm1.sink!!.onShort(0xFA, -1, -1, now())
            // 28 more seconds: a tick every 20 ms, 200 keys and 200 touches a second.
            for (step in 0 until 28_000 / 5) {
                val nanos = now()
                if (step % 4 == 0) fm1.sink!!.onShort(0xF8, -1, -1, nanos)
                val channel = listOf(0, 0, 0, 1, 2, 9).random(random)
                val note = random.nextInt(48, 75)
                fm1.sink!!.onShort((if (random.nextBoolean()) 0x90 else 0x80) + channel, note, 90, nanos)
                link.perform(gestures.random(random)())
                if (step % 12 == 0) {
                    val part = GroovePart.entries[random.nextInt(GroovePart.entries.size)]
                    val partVel = if (random.nextBoolean()) 90 else 0
                    link.playPartNote(part, random.nextInt(36, 84), partVel, nanos + 50_000_000L)
                }
                if (step % 80 == 0) link.setPartVolume(GroovePart.entries[random.nextInt(4)], random.nextFloat())
                if (step % 400 == 0) link.silenceParts()
                if (step % 500 == 0 && ready.profile.hasScreenReader) fm1.sink!!.onSysEx(say("Tempo $step", step / 500 % 4), nanos)
                advanceTimeBy(5)
            }

            if (tomoLeads) {
                assertNull(link.externalClock.value)
            } else {
                assertEquals(125.0, link.externalClock.value!!.bpm, 0.1)
                assertTrue(link.externalClock.value!!.running)
            }

            // Every other time he lets go before pulling the cable. Then nothing may ring on the FM-1.
            if (turn % 4 < 2) {
                link.perform(PlayGesture.LetGoOfEverything)
                advanceTimeBy(100)
                val lights = if (ready.profile.hasKeyLights) 0..26 else IntRange.EMPTY
                assertEquals(emptySet(), fm1.sounding.filter { it !in lights }.toSet(), "stuck on ${ready.profile.displayName}")
                assertEquals(emptySet(), fm1.pedals)
            }
            fm1.device.value = null
            assertEquals(LinkState.Unplugged, link.state.value)
            assertEquals(emptySet(), keys.keys)
            advanceTimeBy(900)

            if (turn == 19) {
                memoryEarly = usedMemory()
                jobsEarly = jobs.children.count()
            }
        }
        val grown = usedMemory() - memoryEarly
        assertTrue(grown < 1_000_000, "memory grew by $grown bytes in 50 minutes")
        assertEquals(jobsEarly, jobs.children.count())
        assertTrue(testScheduler.currentTime >= 3_550_000)
        println("soak: ${testScheduler.currentTime / 1000} s, ${fm1.messages} messages out, ${keys.notes} keys in, ${fm1.starts} starts, memory $grown bytes")

        // The last goodbye: closing Tomo in the middle of it all.
        fm1.identity = "FM-1_91061"
        fm1.sounding.clear()
        fm1.device.value = UsbMidiDevice("Melodee FM-1")
        advanceTimeBy(1_000)
        link.perform(PlayGesture.PlayChord(Chord(0, ChordQuality.MAJOR)))
        link.perform(PlayGesture.Drum(DrumVoice.KICK))
        link.stop()
        assertEquals(emptySet(), fm1.sounding)
        linkScope.cancel()
    }
}
