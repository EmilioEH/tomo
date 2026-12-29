package com.emilioeh.tomo.data.audio

import com.emilioeh.tomo.audio.sampler.Sound
import com.emilioeh.tomo.audio.sampler.SoundRecorder
import kotlin.math.abs

/** Records something new for one of his sounds. The FM-1 is not listened to meanwhile, and comes back after. */
class SoundCatcher(private val host: AudioHost) {
    /** What is being recorded, for the screen to look at. Null while nothing is. */
    @Volatile var recorder: SoundRecorder? = null
        private set
    private var owner = CaptureOwner.IDLE

    /** False when the phone has no memory left for it. */
    fun start(owner: CaptureOwner): Boolean {
        require(owner == CaptureOwner.FOLD_MIC || owner == CaptureOwner.APP_PLAYBACK) { "$owner is no source for a sound" }
        stop()
        val recorder = SoundRecorder(channels = if (owner == CaptureOwner.FOLD_MIC) 1 else 2)
        if (!recorder.hasRoom) return false
        this.recorder = recorder
        this.owner = owner
        // He still has to press play in the other app, so what counts there begins with the first sound.
        val waits = owner == CaptureOwner.APP_PLAYBACK
        host.setCapture(owner) { samples, frames, channels, sampleRate, _ ->
            if (waits && recorder.frames == 0 && isSilent(samples, frames * channels)) recorder.silence(frames, sampleRate)
            else recorder.write(samples, frames, channels, sampleRate)
        }
        return true
    }

    /** What was recorded, or null when that was nothing. */
    fun stop(): Sound? {
        val recorder = recorder ?: return null
        host.setCapture(CaptureOwner.IDLE)
        this.recorder = null
        owner = CaptureOwner.IDLE
        return recorder.finish()
    }

    private fun isSilent(samples: ShortArray, count: Int): Boolean {
        for (i in 0 until count) if (abs(samples[i].toInt()) > 8) return false
        return true
    }
}
