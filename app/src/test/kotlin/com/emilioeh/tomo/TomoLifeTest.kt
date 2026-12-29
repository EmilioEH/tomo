package com.emilioeh.tomo

import com.emilioeh.tomo.contracts.FirmwareId
import com.emilioeh.tomo.contracts.Fm1Link
import com.emilioeh.tomo.contracts.LinkState
import com.emilioeh.tomo.contracts.PlayGesture
import com.emilioeh.tomo.data.audio.AudioHost
import com.emilioeh.tomo.data.audio.CaptureOwner
import com.emilioeh.tomo.data.audio.CaptureSink
import com.emilioeh.tomo.data.audio.HostStatus
import com.emilioeh.tomo.data.audio.RenderCall
import com.emilioeh.tomo.fakes.FakeFm1Link
import com.emilioeh.tomo.fakes.InMemorySettingsStore
import com.emilioeh.tomo.play.CHORD_PADS
import com.emilioeh.tomo.profiles.Profiles
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest

class FakeAudioHost(private val log: (String) -> Unit = {}) : AudioHost {
    override val status = MutableStateFlow(HostStatus())
    var startsWith = 0
    override fun start(render: RenderCall) { log("sound on"); status.value = HostStatus(running = true, outputDropouts = startsWith) }
    override fun stop() { log("sound off"); status.value = status.value.copy(running = false) }
    override fun setCapture(owner: CaptureOwner, sink: CaptureSink) = Unit
    override fun permissionChanged() = Unit
}

@OptIn(ExperimentalCoroutinesApi::class)
class TomoLifeTest {
    private val log = mutableListOf<String>()
    private val fm1 = FakeFm1Link()
    private val link = object : Fm1Link by fm1 {
        override fun start() { log += "FM-1 on"; fm1.start() }
        override fun stop() { log += "FM-1 off"; fm1.stop() }
        override fun perform(gesture: PlayGesture): Boolean {
            if (gesture == PlayGesture.LetGoOfEverything && fm1.state.value is LinkState.Ready) log += "FM-1 lets go"
            return fm1.perform(gesture)
        }
    }
    private val audio = FakeAudioHost { log += it }
    private val phone = FakePhoneSound()
    private val checkEnds = CompletableDeferred<Unit>()
    private var seconds = 0L
    private lateinit var tomo: TomoModel

    private fun TestScope.life(): TomoLife {
        tomo = TomoModel(link, phone, InMemorySettingsStore(), audio.status, {}, backgroundScope)
        return TomoLife(
            backgroundScope, tomo, link, audio, { _, _, _ -> }, { log += if (it) "awake" else "asleep" }, { checkEnds.await() },
            settle = { log += "wait" }, meter = PlayMeter { seconds * 1_000_000_000 },
        )
    }

    private fun test(body: suspend TestScope.(TomoLife) -> Unit) = runTest(UnconfinedTestDispatcher()) { body(life()) }

    @Test
    fun opening_tomo_turns_everything_on_once() = test { life ->
        life.shown()
        life.hidden()
        life.shown()
        assertEquals(listOf("awake", "sound on", "FM-1 on"), log)
    }

    @Test
    fun closing_tomo_while_a_chord_is_held_leaves_nothing_ringing() = test { life ->
        life.shown()
        fm1.plugIn(Profiles.of(FirmwareId.MELODEE))
        tomo.play.padDown(1, 0)
        log.clear()
        life.hidden()
        life.swipedAway()
        // The FM-1 needs a moment to get the message before the cable's connection closes.
        assertEquals(listOf("FM-1 lets go", "wait", "FM-1 off", "sound off", "asleep"), log)
        assertTrue(tomo.play.state.value.pads.isEmpty())
    }

    @Test
    fun going_to_another_app_lets_go_of_a_held_chord() = test { life ->
        life.shown()
        tomo.play.setHold(true)
        tomo.play.chordDown(1, CHORD_PADS[0])
        life.hidden()
        testScheduler.advanceTimeBy(4_000)
        assertEquals(PlayGesture.LetGoOfEverything, phone.performed.last())
        assertFalse("sound off" in log)
        testScheduler.advanceTimeBy(60_000)
        assertTrue("sound off" in log)
    }

    @Test
    fun a_beat_goes_on_in_another_app() = test { life ->
        life.shown()
        tomo.setMetronome(true)
        life.hidden()
        testScheduler.advanceTimeBy(600_000)
        assertFalse("sound off" in log)
        life.swipedAway()
        assertTrue("sound off" in log)
        assertFalse(phone.metronome)
    }

    @Test
    fun the_check_has_the_phone_to_itself() = test { life ->
        life.shown()
        log.clear()
        life.openCheck()
        assertTrue(life.checking.value)
        assertEquals(listOf("FM-1 off", "sound off", "asleep"), log)
        life.hidden()
        life.shown() // folding
        assertEquals(3, log.size)

        life.closeCheck()
        assertFalse(life.checking.value)
        assertEquals(3, log.size, "it waits until the check has let go")
        checkEnds.complete(Unit)
        assertEquals(listOf("awake", "sound on", "FM-1 on"), log.drop(3))
    }

    @Test
    fun sound_that_starts_with_a_gap_is_counted_too() = runTest(UnconfinedTestDispatcher()) {
        audio.startsWith = 3
        val life = life()
        life.shown()
        seconds = 240
        assertEquals(PlayedSoFar(240, 3), life.played())
    }

    @Test
    fun normal_playing_is_counted_and_the_check_is_not() = test { life ->
        life.shown()
        seconds = 120
        audio.status.value = HostStatus(running = true, outputDropouts = 1)
        life.openCheck()
        audio.status.value = HostStatus(running = true, outputDropouts = 40)
        seconds = 700
        life.closeCheck()
        checkEnds.complete(Unit)
        audio.status.value = HostStatus(running = true, outputDropouts = 0)
        seconds = 760
        assertEquals(PlayedSoFar(180, 1), life.played())
    }
}
