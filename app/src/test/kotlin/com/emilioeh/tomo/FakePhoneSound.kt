package com.emilioeh.tomo

import com.emilioeh.tomo.audio.EngineCommand
import com.emilioeh.tomo.audio.EngineSnapshot
import com.emilioeh.tomo.audio.KotlinDspEngine
import com.emilioeh.tomo.audio.SoundCharacter
import com.emilioeh.tomo.audio.fx.FxKnob
import com.emilioeh.tomo.audio.fx.SetFx
import com.emilioeh.tomo.audio.sampler.SampleOff
import com.emilioeh.tomo.audio.sampler.SampleOn
import com.emilioeh.tomo.audio.sampler.SilenceSamples
import com.emilioeh.tomo.audio.tape.ClearTrack
import com.emilioeh.tomo.audio.tape.FrozenTracks
import com.emilioeh.tomo.audio.tape.LoopSnapshot
import com.emilioeh.tomo.audio.tape.LoopState
import com.emilioeh.tomo.audio.tape.RecordSource
import com.emilioeh.tomo.audio.tape.SetLoopBars
import com.emilioeh.tomo.audio.tape.SetOverdub
import com.emilioeh.tomo.audio.tape.SetRecordSource
import com.emilioeh.tomo.audio.tape.SetTapePlaying
import com.emilioeh.tomo.audio.tape.SetTapeStop
import com.emilioeh.tomo.audio.tape.SetTrack
import com.emilioeh.tomo.audio.tape.SetTrackLength
import com.emilioeh.tomo.audio.tape.TRACKS
import com.emilioeh.tomo.audio.tape.TapTrack
import com.emilioeh.tomo.audio.tape.TapeSnapshot
import com.emilioeh.tomo.audio.tape.Undo
import com.emilioeh.tomo.contracts.BeatClock
import com.emilioeh.tomo.contracts.PcmSource
import com.emilioeh.tomo.contracts.PlayGesture

/** The phone's own sound, without the sound. */
class FakePhoneSound : PhoneSound {
    val performed = mutableListOf<PlayGesture>()
    val posted = mutableListOf<EngineCommand>()
    val fx = FxKnob.entries.associateWith { it.start }.toMutableMap()

    var audible = true
        private set
    var metronome = false
        private set
    override var clock = BeatClock(running = false, bpm = 96.0, barOneNanos = 0)
        private set

    var sound = SoundCharacter.SOFT_PIANO
        private set

    var testSnapshot: EngineSnapshot? = null

    private var playing = false
    private var loopBars = 4
    private var braking = false
    private var source = RecordSource.FM1_AND_SAMPLER
    private var changes = 0
    private var soundsPlaying = 0
    private var loops = MutableList(TRACKS) { emptyLoop() }

    private val lazyEngine by lazy { KotlinDspEngine() }
    private var usedLazyEngine = false

    override val snapshot: EngineSnapshot
        get() = testSnapshot ?: EngineSnapshot(
            clock = clock,
            metronomeOn = metronome,
            sound = sound,
            beat = if (clock.running) 0 else -1,
            levelLeft = 0f,
            levelRight = 0f,
            outputDelayFrames = 96,
            tape = TapeSnapshot(playing, loopBars, 0.0, braking, source, loops.toList(), changes),
            beatOn = false,
            soundsPlaying = soundsPlaying,
            fm1Heard = false,
            outputDelayMs = 12.0,
            fm1DelayMs = null,
        )

    override fun perform(gesture: PlayGesture): Boolean = performed.add(gesture)
    override fun setTempo(bpm: Int) { clock = clock.copy(bpm = bpm.toDouble()) }
    override fun setRunning(running: Boolean) { clock = clock.copy(running = running) }
    override fun setMetronome(on: Boolean) { metronome = on }
    override fun setSound(sound: SoundCharacter) { this.sound = sound }
    override fun setAudible(audible: Boolean) { this.audible = audible }

    override fun post(command: EngineCommand): Boolean {
        posted += command
        if (usedLazyEngine) lazyEngine.post(command)
        when (command) {
            is SetFx -> fx[command.knob] = command.value
            is SetLoopBars -> loopBars = command.bars
            is SetRecordSource -> source = command.source
            is SetTapePlaying -> playing = command.playing
            is SetTapeStop -> braking = command.held
            is TapTrack -> {
                val cur = loops[command.track]
                loops[command.track] = when (cur.state) {
                    LoopState.EMPTY, LoopState.NO_ROOM -> {
                        changes++
                        playing = true
                        cur.copyLoop(
                            state = LoopState.PLAYING,
                            bars = loopBars,
                            hasPhone = source != RecordSource.FM1_ONLY,
                            hasFm1 = source != RecordSource.SAMPLER_ONLY,
                            peaks = FloatArray(16) { 0.4f },
                        )
                    }
                    LoopState.WAITING, LoopState.RECORDING -> {
                        changes++
                        cur.copyLoop(state = LoopState.PLAYING, bars = loopBars, overdub = false)
                    }
                    LoopState.PLAYING -> cur.copyLoop(state = LoopState.MUTED, muted = true)
                    LoopState.MUTED -> cur.copyLoop(state = LoopState.PLAYING, muted = false)
                    LoopState.SAVING -> cur
                }
            }
            is SetOverdub -> {
                val cur = loops[command.track]
                if (cur.bars > 0) {
                    loops[command.track] = cur.copyLoop(
                        state = if (command.on) LoopState.RECORDING else LoopState.PLAYING,
                        overdub = command.on,
                    )
                }
            }
            is ClearTrack -> {
                loops[command.track] = emptyLoop()
                changes++
            }
            is Undo -> changes++
            is SetTrack -> {
                val cur = loops[command.track]
                loops[command.track] = cur.copyLoop(
                    volume = command.volume,
                    muted = command.muted,
                    state = if (cur.bars == 0) cur.state else if (command.muted) LoopState.MUTED else LoopState.PLAYING,
                )
            }
            is SetTrackLength -> {
                val cur = loops[command.track]
                loops[command.track] = cur.copyLoop(times = command.times)
            }
            is SampleOn -> soundsPlaying = soundsPlaying or (1 shl command.slot)
            is SampleOff -> soundsPlaying = soundsPlaying and (1 shl command.slot).inv()
            SilenceSamples -> soundsPlaying = 0
        }
        return true
    }

    override fun freezeTracks(): FrozenTracks {
        usedLazyEngine = true
        return lazyEngine.freezeTracks()
    }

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
    ): Boolean {
        usedLazyEngine = true
        val ok = lazyEngine.loadTrack(index, source, bars, bpm, volume, muted, times, hasPhone, hasFm1)
        if (!ok) return false
        loops[index] = if (source == null) {
            emptyLoop()
        } else {
            LoopSnapshot(
                state = if (muted) LoopState.MUTED else LoopState.PLAYING,
                bars = bars,
                times = times,
                volume = volume,
                muted = muted,
                overdub = false,
                canUndo = false,
                hasPhone = hasPhone,
                hasFm1 = hasFm1,
                peaks = FloatArray(16) { 0.5f },
                fromBeat = 0.0,
                untilBeat = 0.0,
            )
        }
        return true
    }

    fun setLoopForTest(index: Int, loop: LoopSnapshot) {
        loops[index] = loop
    }

    private fun emptyLoop() = LoopSnapshot(
        state = LoopState.EMPTY,
        bars = 0,
        times = 1f,
        volume = 0.8f,
        muted = false,
        overdub = false,
        canUndo = false,
        hasPhone = false,
        hasFm1 = false,
        peaks = null,
        fromBeat = 0.0,
        untilBeat = 0.0,
    )

    private fun LoopSnapshot.copyLoop(
        state: LoopState = this.state,
        bars: Int = this.bars,
        times: Float = this.times,
        volume: Float = this.volume,
        muted: Boolean = this.muted,
        overdub: Boolean = this.overdub,
        canUndo: Boolean = this.canUndo,
        hasPhone: Boolean = this.hasPhone,
        hasFm1: Boolean = this.hasFm1,
        peaks: FloatArray? = this.peaks,
    ) = LoopSnapshot(state, bars, times, volume, muted, overdub, canUndo, hasPhone, hasFm1, peaks, fromBeat, untilBeat)
}
