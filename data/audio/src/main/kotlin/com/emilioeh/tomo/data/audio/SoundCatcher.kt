package com.emilioeh.tomo.data.audio

import com.emilioeh.tomo.audio.sampler.FirstSound
import com.emilioeh.tomo.audio.sampler.Sound
import com.emilioeh.tomo.audio.sampler.SoundRecorder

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
        // Both begin with the first sound. He has to reach for his guitar, or press play in the other app.
        val first = if (owner == CaptureOwner.FOLD_MIC) FirstSound.throughTheMic() else FirstSound.fromAnApp()
        val recorder = SoundRecorder(channels = if (owner == CaptureOwner.FOLD_MIC) 1 else 2, first = first)
        if (!recorder.hasRoom) return false
        this.recorder = recorder
        this.owner = owner
        host.setCapture(owner) { samples, frames, channels, sampleRate, _ -> recorder.write(samples, frames, channels, sampleRate) }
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
}
