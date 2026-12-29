package com.emilioeh.tomo

import com.emilioeh.tomo.contracts.Chord
import com.emilioeh.tomo.contracts.ChordQuality
import com.emilioeh.tomo.contracts.FirmwareId
import com.emilioeh.tomo.contracts.PlayGesture
import com.emilioeh.tomo.contracts.PlayGesture.LetGoOfEverything
import com.emilioeh.tomo.contracts.PlayGesture.PlayChord
import com.emilioeh.tomo.contracts.PlayGesture.Strum
import com.emilioeh.tomo.fakes.FakeFm1Link
import com.emilioeh.tomo.profiles.Profiles
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest

@OptIn(ExperimentalCoroutinesApi::class)
class PlayRouterTest {
    private val link = FakeFm1Link().apply { start() }
    private val phone = FakePhoneSound()
    private var switches = 0
    private val router = PlayRouter(link, phone) { switches++ }
    private val am = PlayChord(Chord(9, ChordQuality.MINOR))

    @Test
    fun router_sends_to_fm1_only_when_ready() = runTest(UnconfinedTestDispatcher()) {
        backgroundScope.launch { router.follow() }
        phone.performed.clear()

        assertTrue(router.perform(am))
        link.plugInUnknown(listOf(FirmwareId.SLOOP, FirmwareId.ORBIT))
        assertTrue(router.perform(am), "still the phone while Tomo asks which firmware it is")
        assertEquals(2, phone.performed.count { it == am })
        assertTrue(phone.audible)

        link.plugIn(Profiles.of(FirmwareId.FOMNI))
        assertFalse(phone.audible)
        assertTrue(router.perform(am))
        assertEquals(1, link.performed.count { it == am })
        assertEquals(2, phone.performed.count { it == am })

        link.unplug()
        assertTrue(phone.audible)
        assertTrue(router.perform(am))
        assertEquals(3, phone.performed.count { it == am })
    }

    @Test
    fun switching_target_lets_go_on_both_sides() = runTest(UnconfinedTestDispatcher()) {
        backgroundScope.launch { router.follow() }
        router.perform(am)
        phone.performed.clear()
        switches = 0

        link.plugIn(Profiles.of(FirmwareId.FOMNI))
        assertEquals(listOf<PlayGesture>(LetGoOfEverything), phone.performed)
        assertEquals(LetGoOfEverything, link.performed.last())
        assertEquals(1, switches)

        router.perform(am)
        phone.performed.clear()
        link.unplug()
        assertEquals(listOf<PlayGesture>(LetGoOfEverything), phone.performed)
        assertEquals(2, switches)
    }

    @Test
    fun what_the_fm1_cannot_do_does_not_come_out_of_the_phone() = runTest(UnconfinedTestDispatcher()) {
        backgroundScope.launch(start = CoroutineStart.UNDISPATCHED) { router.follow() }
        link.plugIn(Profiles.of(FirmwareId.MELODEE))
        phone.performed.clear()
        assertFalse(router.perform(Strum(3)))
        assertEquals(emptyList<PlayGesture>(), phone.performed)
    }
}
