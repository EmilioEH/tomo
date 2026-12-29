package com.emilioeh.tomo.midi

import com.emilioeh.tomo.contracts.Chord
import com.emilioeh.tomo.contracts.ChordQuality
import com.emilioeh.tomo.contracts.DrumVoice
import com.emilioeh.tomo.contracts.FirmwareId
import com.emilioeh.tomo.contracts.Fm1Readout
import com.emilioeh.tomo.contracts.LinkState
import com.emilioeh.tomo.contracts.PlayGesture
import com.emilioeh.tomo.fakes.InMemorySettingsStore
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

/** The FM-1's screen, chord and ticker, through the real link in test time. */
@OptIn(ExperimentalCoroutinesApi::class)
class ScreenReaderLinkTest {
    private class Rig(private val scope: TestScope, usbName: String, private val identity: String) : MidiTransport {
        val device = MutableStateFlow<UsbMidiDevice?>(null)
        override val connected: StateFlow<UsbMidiDevice?> = device
        override var sink: MidiSink? = null
        val questions = mutableListOf<Pair<Long, String>>()
        val readouts = mutableListOf<Fm1Readout>()

        val link = Fm1LinkCore(
            transport = this,
            settings = InMemorySettingsStore(),
            scheduleAfter = { ms, action -> scope.backgroundScope.launch { delay(ms); action() } },
            clock = { scope.testScheduler.currentTime * 1_000_000L },
            scope = scope.backgroundScope,
        )

        init {
            link.start()
            device.value = UsbMidiDevice(usbName)
            scope.advanceTimeBy(600)
            assertIs<LinkState.Ready>(link.state.value)
            scope.backgroundScope.launch { link.readout.collect { readouts += it } }
            readouts.clear()
        }

        override fun send(message: GatedMessage, atNanos: Long): Boolean {
            val bytes = message.copyBytes()
            if (bytes.contentEquals(IdentityProtocol.shortQuery())) {
                sink?.onSysEx(IdentityProtocol.buildReplyFrame(identity.encodeToByteArray().copyOf(27)), 0)
            } else if (bytes[0] == 0xF0.toByte() && bytes[1] == 0x7D.toByte()) {
                questions += scope.testScheduler.currentTime to when (bytes[4].toInt()) {
                    1 -> "HELLO"
                    2 -> "BYE"
                    3 -> "WHERE"
                    else -> "?"
                }
            }
            return true
        }

        fun says(text: String, flags: Int) = sink!!.onSysEx(say(text, flags), 0)
        fun key(status: Int, note: Int, velocity: Int) =
            sink!!.onShort(status, note, velocity, scope.testScheduler.currentTime * 1_000_000L)
        val shown get() = link.readout.value
    }

    private fun test(body: TestScope.() -> Unit) = runTest(UnconfinedTestDispatcher()) { body() }
    private fun TestScope.fomni() = Rig(this, "FoMni FM-1", "FM-1_8000501")
    private fun TestScope.melodee() = Rig(this, "Melodee FM-1", "FM-1_91061")

    @Test
    fun hello_every_2_seconds_only_when_ready_and_supported() = test {
        val fomni = fomni()
        val from = fomni.questions.first().first
        advanceTimeBy(10_001)
        assertEquals((0L..5L).map { from + it * 2_000 }, fomni.questions.filter { it.second == "HELLO" }.map { it.first })

        fomni.device.value = null
        val asked = fomni.questions.size
        advanceTimeBy(10_000)
        assertEquals(asked, fomni.questions.size)

        val melodee = melodee()
        advanceTimeBy(10_000)
        assertEquals(emptyList(), melodee.questions)
        melodee.link.stop()
        assertEquals(emptyList(), melodee.questions)

        val loom = Rig(this, "LOOM-8 FM-1", "FM-1_10010203")
        assertTrue(loom.questions.any { it.second == "HELLO" })
    }

    @Test
    fun bye_on_stop() = test {
        val fomni = fomni()
        fomni.link.stop()
        assertEquals("BYE", fomni.questions.last().second)
        val asked = fomni.questions.size
        advanceTimeBy(10_000)
        assertEquals(asked, fomni.questions.size)
    }

    @Test
    fun bye_when_he_says_it_is_another_firmware() = test {
        val fomni = fomni()
        fomni.says("Reverb 40", flags = 1)
        fomni.link.chooseFirmware(FirmwareId.MELODEE)
        assertEquals("BYE", fomni.questions.last().second)
        assertEquals("", fomni.shown.text)
    }

    @Test
    fun where_once_on_connect() = test {
        val fomni = fomni()
        advanceTimeBy(10_000)
        assertEquals(1, fomni.questions.count { it.second == "WHERE" })
    }

    @Test
    fun a_warning_steps_aside_by_itself() = test {
        val fomni = fomni()
        fomni.says("Reverb 40", flags = 1)
        advanceTimeBy(100)
        fomni.says("Not saved", flags = 2)
        advanceTimeBy(100)
        assertEquals("Not saved", fomni.shown.text)
        fomni.says("Reverb 41", flags = 1)
        advanceTimeBy(4_000)
        assertEquals("Not saved", fomni.shown.text)
        advanceTimeBy(1_100)
        assertEquals("Reverb 41", fomni.shown.text)
    }

    @Test
    fun readout_updates_at_most_30_times_a_second() = test {
        val fomni = fomni()
        advanceTimeBy(100)
        fomni.readouts.clear()
        for (i in 1..1_000) {
            fomni.says("Tempo $i", flags = 1)
            advanceTimeBy(1)
        }
        advanceTimeBy(100)
        assertTrue(fomni.readouts.size in 20..31, "${fomni.readouts.size} updates")
        assertEquals("Tempo 1000", fomni.shown.text)
    }

    @Test
    fun chord_from_the_keys_and_from_tomo() = test {
        val melodee = melodee()
        melodee.key(0x90, 60, 90)
        melodee.key(0x90, 64, 90)
        advanceTimeBy(50)
        assertEquals(null, melodee.shown.chord)
        melodee.key(0x90, 67, 90)
        melodee.key(0x99, 38, 90) // a drum changes no chord
        advanceTimeBy(50)
        assertEquals("C", melodee.shown.chord)
        melodee.key(0x80, 67, 0)
        advanceTimeBy(50)
        assertEquals(null, melodee.shown.chord)
        melodee.key(0x80, 60, 0)
        melodee.key(0x80, 64, 0)

        melodee.link.perform(PlayGesture.PlayChord(Chord(9, ChordQuality.MINOR)))
        advanceTimeBy(50)
        assertEquals("Am", melodee.shown.chord)
        melodee.device.value = null
        advanceTimeBy(50)
        assertEquals(Fm1Readout(), melodee.shown)
    }

    @Test
    fun fomni_strings_and_bass_do_not_rename_the_chord() = test {
        val fomni = fomni()
        listOf(55, 59, 62).forEach { fomni.key(0x91, it, 90) }
        listOf(65, 69).forEach { fomni.key(0x90, it, 90) }
        fomni.key(0x92, 36, 90)
        fomni.link.perform(PlayGesture.Strum(0)) // key 53, not the note F
        advanceTimeBy(50)
        assertEquals("G", fomni.shown.chord)
    }

    @Test
    fun ticker_says_what_went_in_and_out() = test {
        val melodee = melodee()
        melodee.link.perform(PlayGesture.Drum(DrumVoice.SNARE))
        advanceTimeBy(50)
        assertEquals("Snare", melodee.shown.lastOut)
        melodee.link.perform(PlayGesture.PlayChord(Chord(0, ChordQuality.MAJOR)))
        advanceTimeBy(50)
        assertEquals("C3 E3 G3", melodee.shown.lastOut)
        melodee.link.perform(PlayGesture.PlayChord(null))
        melodee.link.perform(PlayGesture.Knob("cutoff", 1f))
        advanceTimeBy(50)
        assertEquals("Knob 74: 127", melodee.shown.lastOut)
        melodee.key(0x90, 69, 90)
        melodee.key(0x80, 69, 0)
        advanceTimeBy(50)
        assertEquals("A4", melodee.shown.lastIn)
    }
}
