package com.emilioeh.tomo

import com.emilioeh.tomo.audio.EngineCommand
import com.emilioeh.tomo.audio.EngineSnapshot
import com.emilioeh.tomo.audio.TomoAudioEngine
import com.emilioeh.tomo.contracts.PcmSource
import com.emilioeh.tomo.contracts.PlayTarget

/** The real engine as the screens see it. */
class EngineSound(private val engine: TomoAudioEngine) : PhoneSound, PlayTarget by engine {
    override val now: EngineSnapshot get() = engine.snapshot
    override fun post(command: EngineCommand) = engine.post(command)
    override fun freezeTracks() = engine.freezeTracks()
    override fun loadTrack(index: Int, source: PcmSource?, bars: Int, bpm: Double, volume: Float, muted: Boolean, times: Float, hasPhone: Boolean, hasFm1: Boolean) =
        engine.loadTrack(index, source, bars, bpm, volume, muted, times, hasPhone, hasFm1)
}
