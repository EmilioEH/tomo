package com.emilioeh.tomo

import com.emilioeh.tomo.audio.EngineCommand
import com.emilioeh.tomo.audio.EngineSnapshot
import com.emilioeh.tomo.audio.HeardLevels
import com.emilioeh.tomo.audio.SetMetronome
import com.emilioeh.tomo.audio.SetPreviewAudible
import com.emilioeh.tomo.audio.SetRunning
import com.emilioeh.tomo.audio.SetSound
import com.emilioeh.tomo.audio.SetTempo
import com.emilioeh.tomo.audio.SoundCharacter
import com.emilioeh.tomo.audio.tape.FrozenTracks
import com.emilioeh.tomo.contracts.BeatClock
import com.emilioeh.tomo.contracts.Fm1Link
import com.emilioeh.tomo.contracts.LinkState
import com.emilioeh.tomo.contracts.PcmSource
import com.emilioeh.tomo.contracts.PlayGesture
import com.emilioeh.tomo.contracts.PlayTarget
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.map

/** Everything the phone sounds and records, as the screens see it. */
interface PhoneSound : PlayTarget {
    /** How it is right now. Any thread. */
    val now: EngineSnapshot
    val clock: BeatClock get() = now.clock

    /** The time that [clock] goes by. */
    val nanos: Long get() = System.nanoTime()

    /** How loud every track is when he hears it, and the same for the FM-1. Any thread. */
    val levels: HeardLevels
    val fm1Levels: HeardLevels

    /** Any thread, never waits. */
    fun post(command: EngineCommand): Boolean

    /** Both take a while, so not on the main thread. */
    fun freezeTracks(): FrozenTracks
    fun loadTrack(index: Int, source: PcmSource?, bars: Int, bpm: Double, volume: Float, muted: Boolean, times: Float, hasPhone: Boolean, hasFm1: Boolean): Boolean
    fun copyTrack(from: Int, to: Int): Boolean

    fun setTempo(bpm: Double) { post(SetTempo(bpm)) }
    fun setRunning(running: Boolean) { post(SetRunning(running)) }
    fun setMetronome(on: Boolean) { post(SetMetronome(on)) }
    fun setSound(sound: SoundCharacter) { post(SetSound(sound)) }

    /** False fades out whatever the phone's synth still plays. The metronome is not part of it. */
    fun setAudible(audible: Boolean) { post(SetPreviewAudible(audible)) }

    /** One-pass FM-1 stereo capture for sharing mixes when parts play on the FM-1. */
    fun startFm1Bounce(bars: Int, bpm: Double): Boolean = false
    fun fm1BounceProgress(): Float = -1f
    fun finishFm1Bounce(): PcmSource? = null
    fun stopFm1Bounce() = Unit
}

/** Sends every touch to the FM-1 once it is ready, and to the phone's own sound in every other state. */
class PlayRouter(
    private val link: Fm1Link,
    private val phone: PhoneSound,
    private val onSwitch: (LinkState.Ready?) -> Unit,
) : PlayTarget {
    val toFm1: Boolean get() = link.state.value is LinkState.Ready

    /** What the FM-1 cannot do stays undone, instead of coming out of the phone by surprise. */
    override fun perform(gesture: PlayGesture): Boolean = if (toFm1) link.perform(gesture) else phone.perform(gesture)

    /** Hands over between the two for as long as it runs. Both let go, so no note is left on either side. */
    suspend fun follow() = link.state.map { it as? LinkState.Ready }.distinctUntilChangedBy { it?.profile?.id }.collect { ready ->
        phone.setAudible(ready == null)
        phone.perform(PlayGesture.LetGoOfEverything)
        link.perform(PlayGesture.LetGoOfEverything)
        onSwitch(ready)
    }
}
