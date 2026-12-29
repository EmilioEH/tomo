package com.emilioeh.tomo.data.audio

import com.emilioeh.tomo.contracts.OutputRoute.BLUETOOTH
import com.emilioeh.tomo.contracts.OutputRoute.FM1_RETURN
import com.emilioeh.tomo.contracts.OutputRoute.OTHER
import com.emilioeh.tomo.contracts.OutputRoute.SPEAKER
import android.media.AudioDeviceInfo
import com.emilioeh.tomo.contracts.OutputRoute
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class RoutePolicyTest {
    @Test
    fun the_right_place_is_never_muted() {
        for (route in OutputRoute.entries) assertEquals(RouteDecision(false, null), decideRoute(route, route))
    }

    @Test
    fun mutes_only_when_it_would_do_harm() {
        for (wanted in listOf(SPEAKER, BLUETOOTH, OTHER)) assertTrue(decideRoute(wanted, FM1_RETURN).mute)
        for (actual in listOf(SPEAKER, BLUETOOTH, OTHER)) assertTrue(decideRoute(FM1_RETURN, actual).mute)
        assertFalse(decideRoute(SPEAKER, BLUETOOTH).mute)
        assertNotNull(decideRoute(SPEAKER, BLUETOOTH).plainReason)
    }

    @Test
    fun devices_are_told_apart() {
        assertEquals(SPEAKER, routeOf(AudioDeviceInfo.TYPE_BUILTIN_SPEAKER, "Phone"))
        assertEquals(FM1_RETURN, routeOf(AudioDeviceInfo.TYPE_USB_DEVICE, "Melodee FM-1"))
        assertEquals(FM1_RETURN, routeOf(AudioDeviceInfo.TYPE_USB_HEADSET, "USB-Audio - Felucca"))
        assertEquals(FM1_RETURN, routeOf(AudioDeviceInfo.TYPE_USB_DEVICE, "Something new"), "a synth by default")
        assertEquals(OTHER, routeOf(AudioDeviceInfo.TYPE_USB_HEADSET, "USB-C Earphones"))
        assertEquals(BLUETOOTH, routeOf(AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, "Buds"))
        assertEquals(BLUETOOTH, routeOf(AudioDeviceInfo.TYPE_BLE_HEADSET, "Buds"))
        assertEquals(OTHER, routeOf(AudioDeviceInfo.TYPE_WIRED_HEADPHONES, "Phone"))
    }

    @Test
    fun frame_clock_smooths_small_jitter_and_follows_big_jumps() {
        val clock = FrameClock(48_000)
        clock.onStamp(0, 1_000_000_000)
        assertEquals(2_000_000_000, clock.nanosOf(48_000))

        clock.onStamp(48_000, 2_005_000_000)
        assertEquals(2_001_000_000, clock.nanosOf(48_000), "a fifth of 5 ms")

        clock.onStamp(96_000, 9_000_000_000)
        assertEquals(9_000_000_000, clock.nanosOf(96_000))
    }
}
