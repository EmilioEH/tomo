package com.emilioeh.tomo.audio

import com.emilioeh.tomo.contracts.BeatClock
import com.emilioeh.tomo.contracts.PlayTarget

/** Everything in Tomo that makes or changes sound. 48 kHz stereo. As a [PlayTarget] it plays Tomo's own synth and drums. */
interface TomoAudioEngine : PlayTarget {
    val fm1Input: PcmInput

    /** The mic or another app's sound, for the sampler. */
    val captureInput: PcmInput

    /** The latest copy. Any thread. */
    val snapshot: EngineSnapshot

    /** Any thread, never waits. False when too many are waiting already. */
    fun post(command: EngineCommand): Boolean

    /** Audio thread only. Fills [output] with [frames] of left and right; the first of them is heard at [heardAtNanos]. */
    fun renderBlock(output: FloatArray, frames: Int, heardAtNanos: Long)
}

interface PcmInput {
    fun open(sampleRate: Int, channels: Int)

    /** Capture thread only. Returns the frames taken. */
    fun write(samples: ShortArray, frames: Int): Int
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
)
