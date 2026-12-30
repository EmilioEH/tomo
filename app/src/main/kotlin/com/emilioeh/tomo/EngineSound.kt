package com.emilioeh.tomo

import com.emilioeh.tomo.audio.EngineCommand
import com.emilioeh.tomo.audio.EngineSnapshot
import com.emilioeh.tomo.audio.SetMetronome
import com.emilioeh.tomo.audio.SetPreviewAudible
import com.emilioeh.tomo.audio.SetRunning
import com.emilioeh.tomo.audio.SetSound
import com.emilioeh.tomo.audio.SetTempo
import com.emilioeh.tomo.audio.SoundCharacter
import com.emilioeh.tomo.audio.TomoAudioEngine
import com.emilioeh.tomo.audio.tape.FrozenTracks
import com.emilioeh.tomo.contracts.BeatClock
import com.emilioeh.tomo.contracts.PcmSource
import com.emilioeh.tomo.contracts.PlayTarget

/** The real engine as the screens see it. */
class EngineSound(private val engine: TomoAudioEngine) : PhoneSound, PlayTarget by engine {
    override val clock: BeatClock get() = engine.snapshot.clock
    override val snapshot: EngineSnapshot get() = engine.snapshot

    override fun setTempo(bpm: Int) { engine.post(SetTempo(bpm.toDouble())) }
    override fun setRunning(running: Boolean) { engine.post(SetRunning(running)) }
    override fun setMetronome(on: Boolean) { engine.post(SetMetronome(on)) }
    override fun setSound(sound: SoundCharacter) { engine.post(SetSound(sound)) }
    override fun setAudible(audible: Boolean) { engine.post(SetPreviewAudible(audible)) }
    override fun post(command: EngineCommand): Boolean = engine.post(command)
    override fun freezeTracks(): FrozenTracks = engine.freezeTracks()
    override fun loadTrack(
        index: Int,
        source: PcmSource?,
        bars: Int,
        bpm: Double,
        volume: Float,
        muted: Boolean,
        times: Float,
        hasPhone: Boolean,
        hasFm1: Boolean,
    ): Boolean = engine.loadTrack(index, source, bars, bpm, volume, muted, times, hasPhone, hasFm1)
}
