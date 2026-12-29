package com.emilioeh.tomo.data.audio

import com.emilioeh.tomo.audio.PcmInput
import com.emilioeh.tomo.audio.check.GapMeter

/** Passes the FM-1's sound on to the engine and watches it for gaps, so that nobody has to run a test for that. */
class Fm1Listener(private val engine: PcmInput, private val now: () -> Long = System::nanoTime) : CaptureSink {
    private var rate = 0
    private var channels = 0
    @Volatile private var open = false
    @Volatile private var meter: GapMeter? = null
    @Volatile private var earlierGaps = 0

    /** How many times sound went missing since Tomo was opened. */
    val gaps: Int get() = earlierGaps + (meter?.result()?.gaps ?: 0)

    override fun onAudio(samples: ShortArray, frames: Int, channels: Int, sampleRate: Int, soundedAtNanos: Long) {
        if (!open || sampleRate != rate || channels != this.channels) {
            earlierGaps = gaps
            rate = sampleRate
            this.channels = channels
            meter = GapMeter(sampleRate, HOUR)
            engine.open(sampleRate, channels)
            open = true
        }
        engine.write(samples, frames, soundedAtNanos)
        meter?.add(frames, soundedAtNanos, now())
    }

    /** It was unplugged, or something else is listened to. */
    fun gone() {
        if (!open) return
        open = false
        engine.close()
    }

    private companion object {
        const val HOUR = 3_600
    }
}
