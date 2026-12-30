package com.emilioeh.tomo.data.audio

import com.emilioeh.tomo.contracts.OutputRoute
import kotlinx.coroutines.flow.StateFlow

enum class CaptureOwner { IDLE, USB_FM1, FOLD_MIC, APP_PLAYBACK }

// fun interfaces with plain numbers, because Kotlin lambdas would box them on the audio thread.

/** Fill [output] with [frames] of 48 kHz stereo. The first of them is heard at [heardAtNanos]. */
fun interface RenderCall { fun render(output: FloatArray, frames: Int, heardAtNanos: Long) }

/** [samples] is interleaved and reused, so copy what you keep. Its first frame sounded at [soundedAtNanos]. */
fun interface CaptureSink {
    fun onAudio(samples: ShortArray, frames: Int, channels: Int, sampleRate: Int, soundedAtNanos: Long)
}

/** Sound out of the phone and into Tomo. Every call returns at once; watch [status] for what came of it. */
interface AudioHost {
    val status: StateFlow<HostStatus>

    /** Starts the sound, or starts it again after [HostStatus.stoppedReason]. */
    fun start(render: RenderCall)

    /** Where the sound should go. When that disappears, see [HostStatus.lostOutput]. */
    fun useOutput(route: OutputRoute)

    /** Ends sound in and out. */
    fun stop()

    /**
     * One owner listens at a time. The mic or another app's sound pauses the FM-1; [CaptureOwner.IDLE] ends the
     * current owner, and if the FM-1 was paused it comes back. The FM-1 may be plugged in later: Tomo waits for it.
     */
    fun setCapture(owner: CaptureOwner, sink: CaptureSink = CaptureSink { _, _, _, _, _ -> })

    /** Call after he answered Android's microphone question. */
    fun permissionChanged()
}

data class HostStatus(
    val running: Boolean = false,
    /** Where he wants it. */
    val wanted: OutputRoute = OutputRoute.SPEAKER,
    /** What is there to choose from. */
    val outputs: Set<OutputRoute> = setOf(OutputRoute.SPEAKER),
    /** What he wanted is gone. Tomo stays silent until [AudioHost.useOutput], so that nothing blasts out loud. */
    val lostOutput: OutputRoute? = null,
    /** Where Android really sends the sound. Null until it says. */
    val route: OutputRoute? = null,
    val outputRate: Int = 48_000,
    /** From making a sound to hearing it, by Android's own estimate. */
    val outputDelayMs: Double? = null,
    val outputDropouts: Int = 0,
    /** Set while the sound runs but is kept silent. */
    val mutedReason: String? = null,
    /** Set when the sound stopped by itself. It waits for a tap. */
    val stoppedReason: String? = null,
    val capture: CaptureStatus = CaptureStatus(),
)

data class CaptureStatus(
    val owner: CaptureOwner = CaptureOwner.IDLE,
    val listening: Boolean = false,
    val deviceName: String? = null,
    val sampleRate: Int? = null,
    val channels: Int? = null,
    /** From a sound happening to Tomo having it, by Android's own estimate. */
    val delayMs: Double? = null,
    /** What stands in the way of listening, in plain words. */
    val missing: String? = null,
    /** It works, but something should be changed. */
    val warning: String? = null,
)
