package com.emilioeh.tomo.data.audio

import com.emilioeh.tomo.contracts.OutputRoute

data class RouteDecision(val mute: Boolean, val plainReason: String?)

/**
 * Android treats a chosen output as a wish. Silence is kept for the two cases that would do harm:
 * the FM-1 got sound nobody sent there, or the sound meant for the FM-1 would blast out of something else.
 */
fun decideRoute(wanted: OutputRoute, actual: OutputRoute): RouteDecision = when {
    wanted == actual -> RouteDecision(mute = false, plainReason = null)
    actual == OutputRoute.FM1_RETURN ->
        RouteDecision(mute = true, plainReason = "Android sent Tomo's sound to the FM-1, so Tomo went quiet. Unplug the FM-1 and plug it in again.")
    wanted == OutputRoute.FM1_RETURN ->
        RouteDecision(mute = true, plainReason = "The FM-1 stopped taking Tomo's sound, so Tomo went quiet.")
    else -> RouteDecision(mute = false, plainReason = "Tomo's sound is coming out of ${actual.plainName()}.")
}

private fun OutputRoute.plainName() = when (this) {
    OutputRoute.SPEAKER -> "the phone's speaker"
    OutputRoute.FM1_RETURN -> "the FM-1"
    OutputRoute.BLUETOOTH -> "a Bluetooth device"
    OutputRoute.OTHER -> "headphones or another device"
}

/** What Android says about something that can record. Empty lists mean it did not say. */
data class InputInfo(val name: String, val sampleRates: List<Int>, val channelCounts: List<Int>)

data class CapturePlan(val sampleRate: Int, val channels: Int, val warning: String?)

/** Listen at the FM-1's own rate, so Tomo's resampler sees how far its clock is off. */
fun planFm1Capture(device: InputInfo): CapturePlan {
    val most = device.channelCounts.maxOrNull() ?: 2
    return CapturePlan(
        sampleRate = if (device.sampleRates.isEmpty() || FM1_RATE in device.sampleRates) FM1_RATE else device.sampleRates.first(),
        channels = if (device.channelCounts.isEmpty() || 2 in device.channelCounts) 2 else device.channelCounts.min(),
        warning = when {
            most <= 2 -> null
            most <= 4 -> "The FM-1 sends $most sound channels and Tomo uses the first two. On Melodee, set USB INPUT to stereo instead of 4 TRACKS."
            else -> "The FM-1 sends $most sound channels and Tomo uses the first two. On LOOM-8, set USB AUDIO to Stereo."
        },
    )
}

private const val FM1_RATE = 44_100
