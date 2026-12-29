package com.emilioeh.tomo.audio

import com.emilioeh.tomo.audio.tape.FrozenTracks
import com.emilioeh.tomo.audio.tape.TapeSnapshot
import com.emilioeh.tomo.contracts.BeatClock
import com.emilioeh.tomo.contracts.PcmSource
import com.emilioeh.tomo.contracts.PlayTarget

/** Everything in Tomo that makes or changes sound. 48 kHz stereo. As a [PlayTarget] it plays Tomo's own synth and drums. */
interface TomoAudioEngine : PlayTarget {
    val fm1Input: PcmInput

    /** The latest copy. Any thread. */
    val snapshot: EngineSnapshot

    /** Any thread, never waits. False when too many are waiting already. */
    fun post(command: EngineCommand): Boolean

    /** The loops as they are now, to save them or to mix them down. Any thread but the audio thread. */
    fun freezeTracks(): FrozenTracks

    /**
     * Puts a saved loop back, or empties the track when [source] is null. Any thread but the audio thread, because it
     * copies the sound. False when there is no room for it.
     */
    fun loadTrack(index: Int, source: PcmSource?, bars: Int, bpm: Double, volume: Float, muted: Boolean, times: Float, hasPhone: Boolean, hasFm1: Boolean): Boolean

    /** Audio thread only. Fills [output] with [frames] of left and right; the first of them is heard at [heardAtNanos]. */
    fun renderBlock(output: FloatArray, frames: Int, heardAtNanos: Long)
}

interface PcmInput {
    fun open(sampleRate: Int, channels: Int)

    /** Capture thread only. The first of [samples] sounded at [soundedAtNanos]. Returns the frames taken. */
    fun write(samples: ShortArray, frames: Int, soundedAtNanos: Long): Int
    fun close()
}

data class EngineSnapshot(
    /** Its bar one is when the first beat was heard, or would have been at today's tempo. */
    val clock: BeatClock,
    val metronomeOn: Boolean,
    /** What the next note will sound like. */
    val sound: SoundCharacter,
    /** 0 to 3, the beat being made now. -1 while stopped. For what is heard now, ask [clock]. */
    val beat: Int,
    /** The loudest sample of the last block, 0 to 1. */
    val levelLeft: Float,
    val levelRight: Float,
    /** How long a sound waits inside the engine, because the limiter looks ahead. [clock] has it in already. */
    val outputDelayFrames: Int,
    val tape: TapeSnapshot,
    /** The phone's own drum beat is on. It ends by itself when a loop has it. */
    val beatOn: Boolean,
    /** One bit for each of his sounds that is playing now. */
    val soundsPlaying: Int,
    /** The FM-1's sound is coming in. */
    val fm1Heard: Boolean,
    /** What was measured for lining up recordings, in ms. Null while it is not known. */
    val outputDelayMs: Double?,
    val fm1DelayMs: Double?,
)
