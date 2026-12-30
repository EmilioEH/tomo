package com.emilioeh.tomo.data.audio

import com.emilioeh.tomo.contracts.FirmwareProfile
import com.emilioeh.tomo.contracts.OutputRoute

/**
 * Pure state machine enforcing Tomo's output routing and live-monitor feedback interlocks (C22).
 *
 * - `liveMonitorOn` starts OFF on every app launch.
 * - `FM1_RETURN` and `BLUETOOTH` hard-interlock `liveMonitorOn = false`.
 * - Leaving `FM1_RETURN` or `BLUETOOTH` never re-enables `liveMonitorOn`.
 * - Losing a non-speaker route falls back to `SPEAKER`, turns monitor off, and pauses tape.
 */
data class OutputPolicyState(
    val wantedRoute: OutputRoute = OutputRoute.SPEAKER,
    val liveMonitorOn: Boolean = false,
    val bluetoothWarnedOnce: Boolean = false,
    val showBluetoothWarning: Boolean = false,
    val stopTapeNow: Boolean = false,
    val notice: String? = null,
)

fun initialOutputPolicy(): OutputPolicyState = OutputPolicyState()

fun selectOutputRoute(
    state: OutputPolicyState,
    route: OutputRoute,
    canUseFm1Return: Boolean,
): OutputPolicyState {
    if (route == OutputRoute.FM1_RETURN && !canUseFm1Return) return state
    val forcesMonitorOff = route == OutputRoute.FM1_RETURN || route == OutputRoute.BLUETOOTH
    val warnBt = route == OutputRoute.BLUETOOTH && !state.bluetoothWarnedOnce
    return state.copy(
        wantedRoute = route,
        liveMonitorOn = if (forcesMonitorOff) false else state.liveMonitorOn,
        bluetoothWarnedOnce = state.bluetoothWarnedOnce || warnBt,
        showBluetoothWarning = warnBt,
        stopTapeNow = false,
        notice = if (warnBt) BLUETOOTH_DELAY_WARNING else null,
    )
}

fun setLiveMonitor(
    state: OutputPolicyState,
    on: Boolean,
    actualRoute: OutputRoute?,
): OutputPolicyState {
    val effective = actualRoute ?: state.wantedRoute
    if (on && (effective == OutputRoute.FM1_RETURN || effective == OutputRoute.BLUETOOTH)) {
        return state.copy(
            liveMonitorOn = false,
            notice = "Live monitor stays off while sending to the FM-1 or Bluetooth.",
        )
    }
    return state.copy(liveMonitorOn = on, notice = null)
}

fun onActualRouteChanged(
    state: OutputPolicyState,
    actualRoute: OutputRoute?,
    routeLost: Boolean,
): OutputPolicyState {
    if (routeLost && state.wantedRoute != OutputRoute.SPEAKER) {
        return state.copy(
            wantedRoute = OutputRoute.SPEAKER,
            liveMonitorOn = false,
            stopTapeNow = true,
            showBluetoothWarning = false,
            notice = "Output disconnected, so Tomo paused instead of playing out loud.",
        )
    }
    val forcesMonitorOff = actualRoute == OutputRoute.FM1_RETURN || actualRoute == OutputRoute.BLUETOOTH
    val warnBt = actualRoute == OutputRoute.BLUETOOTH && !state.bluetoothWarnedOnce
    return state.copy(
        liveMonitorOn = if (forcesMonitorOff) false else state.liveMonitorOn,
        bluetoothWarnedOnce = state.bluetoothWarnedOnce || warnBt,
        showBluetoothWarning = warnBt,
        stopTapeNow = false,
        notice = if (warnBt) BLUETOOTH_DELAY_WARNING else state.notice,
    )
}

fun canOfferFm1Return(profile: FirmwareProfile?): Boolean = profile?.canPlayPhoneAudio == true

fun fm1ReturnTip(profile: FirmwareProfile?): String? = profile?.tips?.get("USB VOLUME")

private const val BLUETOOTH_DELAY_WARNING = "Bluetooth adds noticeable delay when recording."
