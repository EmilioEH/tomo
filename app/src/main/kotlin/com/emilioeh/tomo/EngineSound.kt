package com.emilioeh.tomo

import com.emilioeh.tomo.audio.EngineCommand
import com.emilioeh.tomo.audio.EngineSnapshot
import com.emilioeh.tomo.audio.TomoAudioEngine
import com.emilioeh.tomo.contracts.PcmSource
import com.emilioeh.tomo.contracts.PlayTarget

/** The real engine as the screens see it. */
class EngineSound(private val engine: TomoAudioEngine) : PhoneSound, PlayTarget by engine {
    override val now: EngineSnapshot get() = engine.snapshot
    override val levels get() = engine.levels
    override val fm1Levels get() = engine.fm1Levels
    override fun post(command: EngineCommand) = engine.post(command)
    override fun freezeTracks() = engine.freezeTracks()
    override fun copyTrack(from: Int, to: Int) = engine.copyTrack(from, to)
    override fun loadTrack(index: Int, source: PcmSource?, bars: Int, bpm: Double, volume: Float, muted: Boolean, times: Float, hasPhone: Boolean, hasFm1: Boolean) =
        engine.loadTrack(index, source, bars, bpm, volume, muted, times, hasPhone, hasFm1)
    override fun startFm1Bounce(bars: Int, bpm: Double): Boolean = engine.startFm1Bounce(bars, bpm)
    override fun fm1BounceProgress(): Float = engine.fm1BounceProgress()
    override fun finishFm1Bounce(): PcmSource? = engine.finishFm1Bounce()
    override fun stopFm1Bounce() = engine.stopFm1Bounce()
}
