package com.emilioeh.tomo.data.audio

import com.emilioeh.tomo.audio.sampler.Sound
import com.emilioeh.tomo.audio.sampler.SoundRecorder
import com.emilioeh.tomo.contracts.OutputRoute

/**
 * Mono microphone sampler (C16) using [AudioHost]'s single-owner handoff (`CaptureOwner.FOLD_MIC`).
 *
 * Entering capture automatically pauses `USB_FM1` in `CaptureManager`; stopping hands capture back
 * to `USB_FM1` via `CaptureOwner.IDLE`.
 */
class MicSampler(private val audio: AudioHost) {
    @Volatile
    private var recorder: SoundRecorder? = null

    @Volatile
    var isRecording: Boolean = false
        private set

    @Volatile
    var monitorMutedForMic: Boolean = false
        private set

    val seconds: Float
        get() = recorder?.seconds ?: 0f

    fun recent(): FloatArray = recorder?.recent() ?: FloatArray(SoundRecorder.RECENT)

    /**
     * Starts mono mic recording. Returns `true` when speaker monitoring must be muted
     * (everything except headphones on [OutputRoute.OTHER]).
     */
    fun start(
        currentRoute: OutputRoute?,
        onAutoStop: (Sound?) -> Unit = {},
    ): Boolean {
        val muteMonitor = currentRoute != OutputRoute.OTHER
        val rec = SoundRecorder(channels = 1)
        recorder = rec
        isRecording = true
        monitorMutedForMic = muteMonitor
        audio.setCapture(CaptureOwner.FOLD_MIC) { samples, frames, channels, sampleRate, _ ->
            if (!isRecording) return@setCapture
            val keepGoing = rec.write(samples, frames, channels, sampleRate)
            if (!keepGoing && isRecording) {
                val finished = stop()
                onAutoStop(finished)
            }
        }
        return muteMonitor
    }

    /** Stops recording, restores FM-1 USB capture via [CaptureOwner.IDLE], and returns the mono [Sound]. */
    fun stop(): Sound? {
        if (!isRecording && recorder == null) return null
        isRecording = false
        monitorMutedForMic = false
        audio.setCapture(CaptureOwner.IDLE)
        val finished = recorder?.finish()
        recorder = null
        return finished
    }
}
