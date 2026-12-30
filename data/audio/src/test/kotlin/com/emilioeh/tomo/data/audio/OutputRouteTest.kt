package com.emilioeh.tomo.data.audio

import com.emilioeh.tomo.contracts.FirmwareId
import com.emilioeh.tomo.contracts.FirmwareProfile
import com.emilioeh.tomo.contracts.KeyStyle
import com.emilioeh.tomo.contracts.OutputRoute
import com.emilioeh.tomo.contracts.PlaySurface
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class OutputRouteTest {
    private fun profile(id: FirmwareId, duplex: Boolean, tips: Map<String, String> = emptyMap()) = FirmwareProfile(
        id = id,
        displayName = id.name,
        keyStyle = KeyStyle.PIANO,
        playSurface = PlaySurface.SCALE_AND_DRUMS,
        pages = emptyList(),
        knobs = emptyList(),
        buttons = emptyList(),
        whiteKeyLabels = List(16) { "C" },
        blackKeyLabels = List(11) { "C#" },
        hasScreenReader = false,
        canPlayPhoneAudio = duplex,
        hasKeyLights = false,
        tips = tips,
    )

    @Test
    fun live_monitor_is_off_at_every_start() {
        val state = initialOutputPolicy()
        assertEquals(OutputRoute.SPEAKER, state.wantedRoute)
        assertFalse(state.liveMonitorOn)

        val enabled = setLiveMonitor(state, on = true, actualRoute = OutputRoute.SPEAKER)
        assertTrue(enabled.liveMonitorOn)
    }

    @Test
    fun fm1_return_forces_live_monitor_off() {
        var state = setLiveMonitor(initialOutputPolicy(), on = true, actualRoute = OutputRoute.SPEAKER)
        assertTrue(state.liveMonitorOn)

        // Switching to FM1_RETURN forces monitor off, and attempting to re-enable stays off.
        state = selectOutputRoute(state, OutputRoute.FM1_RETURN, canUseFm1Return = true)
        assertEquals(OutputRoute.FM1_RETURN, state.wantedRoute)
        assertFalse(state.liveMonitorOn)
        state = setLiveMonitor(state, on = true, actualRoute = OutputRoute.FM1_RETURN)
        assertFalse(state.liveMonitorOn)

        // Switching back to SPEAKER never automatically turns monitor back on.
        state = selectOutputRoute(state, OutputRoute.SPEAKER, canUseFm1Return = true)
        assertFalse(state.liveMonitorOn)

        // Same interlock for Bluetooth.
        state = setLiveMonitor(state, on = true, actualRoute = OutputRoute.SPEAKER)
        assertTrue(state.liveMonitorOn)
        state = selectOutputRoute(state, OutputRoute.BLUETOOTH, canUseFm1Return = true)
        assertFalse(state.liveMonitorOn)
        state = setLiveMonitor(state, on = true, actualRoute = OutputRoute.BLUETOOTH)
        assertFalse(state.liveMonitorOn)
        state = selectOutputRoute(state, OutputRoute.SPEAKER, canUseFm1Return = true)
        assertFalse(state.liveMonitorOn)
    }

    @Test
    fun return_sends_tomo_sound_only() {
        val state = selectOutputRoute(initialOutputPolicy(), OutputRoute.FM1_RETURN, canUseFm1Return = true)
        assertFalse(state.liveMonitorOn)
        // Even if Android tries to enable monitor on FM1_RETURN, it stays forced off (no FM-1 input echoed back).
        val forced = setLiveMonitor(state, on = true, actualRoute = OutputRoute.FM1_RETURN)
        assertFalse(forced.liveMonitorOn)
        assertNotNull(forced.notice)
    }

    @Test
    fun return_offered_only_when_the_profile_allows() {
        val fomni = profile(FirmwareId.FOMNI, duplex = false)
        val melodee = profile(FirmwareId.MELODEE, duplex = true, tips = mapOf("USB VOLUME" to "Turn up USB VOLUME on Melodee."))

        assertFalse(canOfferFm1Return(null))
        assertFalse(canOfferFm1Return(fomni))
        assertTrue(canOfferFm1Return(melodee))
        assertEquals("Turn up USB VOLUME on Melodee.", fm1ReturnTip(melodee))
        assertNull(fm1ReturnTip(fomni))

        val refused = selectOutputRoute(initialOutputPolicy(), OutputRoute.FM1_RETURN, canUseFm1Return = false)
        assertEquals(OutputRoute.SPEAKER, refused.wantedRoute)
    }

    @Test
    fun route_disappears() {
        val backend = FakeBackend()
        val control = FakeControl()
        val threads = FakeThreads()
        val host = AndroidAudioHost(backend, control, threads)

        backend.route = OutputRoute.BLUETOOTH
        host.start { _, _, _ -> }
        host.setWantedRoute(OutputRoute.BLUETOOTH)
        assertEquals(OutputRoute.BLUETOOTH, host.status.value.wantedRoute)

        // Device vanishes -> host falls back to SPEAKER and flags routeDisappeared.
        backend.route = OutputRoute.SPEAKER
        backend.onChanged()
        assertEquals(OutputRoute.SPEAKER, host.status.value.wantedRoute)
        assertTrue(host.status.value.routeDisappeared)

        val policy = onActualRouteChanged(
            OutputPolicyState(wantedRoute = OutputRoute.BLUETOOTH, liveMonitorOn = true),
            actualRoute = OutputRoute.SPEAKER,
            routeLost = true,
        )
        assertEquals(OutputRoute.SPEAKER, policy.wantedRoute)
        assertFalse(policy.liveMonitorOn)
        assertTrue(policy.stopTapeNow)
    }

    @Test
    fun bluetooth_warns_once_about_delay() {
        val first = selectOutputRoute(initialOutputPolicy(), OutputRoute.BLUETOOTH, canUseFm1Return = false)
        assertTrue(first.showBluetoothWarning)
        assertTrue(first.bluetoothWarnedOnce)

        val back = selectOutputRoute(first, OutputRoute.SPEAKER, canUseFm1Return = false)
        val second = selectOutputRoute(back, OutputRoute.BLUETOOTH, canUseFm1Return = false)
        assertFalse(second.showBluetoothWarning)
        assertTrue(second.bluetoothWarnedOnce)
    }
}
