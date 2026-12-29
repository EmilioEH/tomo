package com.emilioeh.tomo.data.audio

import com.emilioeh.tomo.contracts.OutputRoute

// The thin line between Tomo's rules, which run in plain tests, and Android's sound classes, which do not.

internal interface AudioBackend {
    /** Called from any thread when devices or routes change. */
    var onChanged: () -> Unit

    fun mayRecord(): Boolean

    /** False when something more important, like a call, has the sound. [onLost] comes at most once per grant. */
    fun takeFocus(onLost: () -> Unit): Boolean
    fun giveUpFocus()
    fun openOutput(wanted: OutputRoute): OutputPort?

    /** What is there to play through now. */
    fun outputs(): Set<OutputRoute>
    fun openInput(owner: CaptureOwner): OpenInput
}

internal sealed interface OpenInput {
    class Opened(val port: InputPort, val warning: String?) : OpenInput
    data object NotThere : OpenInput
    data class Failed(val plainReason: String) : OpenInput
}

/** Closing goes: tell the loop to stop, [halt] so nothing waits, wait for the loop, [release]. */
internal interface OutputPort {
    val blockFrames: Int
    val route: OutputRoute?
    val delayMs: Double?
    val dropouts: Int

    fun play()
    fun heardAtNanos(frame: Long): Long

    /** Waits until there is room. False when the device is gone. */
    fun write(block: FloatArray, frames: Int): Boolean
    fun halt()
    fun release()
}

internal interface InputPort {
    val name: String
    val sampleRate: Int
    val channels: Int
    val blockFrames: Int
    val delayMs: Double?

    /** False when Android records from something else than asked. Null until it says. */
    val fromRightDevice: Boolean?

    fun record()
    fun soundedAtNanos(frame: Long): Long

    /** Waits for sound and gives the number of frames, or -1 when the device is gone. */
    fun read(block: ShortArray): Int
    fun halt()
    fun release()
}

/** One thread for every decision, so nothing here needs a lock. */
internal interface ControlThread {
    fun run(task: () -> Unit)

    /** Four times a second. */
    fun repeat(task: () -> Unit)
}

internal interface AudioThreads {
    /** Calls [step] over and over until it gives false or the loop is stopped. */
    fun start(name: String, step: () -> Boolean): Loop

    interface Loop {
        fun askToStop()

        /** False when it is still busy after half a second. */
        fun waitUntilStopped(): Boolean
    }
}

/**
 * Turns frame numbers into moments, from the stamps Android gives now and then. Small jitter is smoothed out.
 * Three stamps in a row that are off the same way are not jitter: some sound was lost, so it moves there at once.
 */
internal class FrameClock(private val sampleRate: Int) {
    private var stampFrame = 0L
    private var stampNanos = 0L
    private var lateInARow = 0
    private var earlyInARow = 0
    var known = false
        private set

    fun onStamp(frame: Long, nanos: Long) {
        val error = nanos - nanosOf(frame)
        lateInARow = if (error > STEP_NANOS) lateInARow + 1 else 0
        earlyInARow = if (error < -STEP_NANOS) earlyInARow + 1 else 0
        val moved = lateInARow == 3 || earlyInARow == 3
        val jump = !known || moved || error > JUMP_NANOS || error < -JUMP_NANOS
        stampNanos = if (jump) nanos else nanos - error + error / 5
        stampFrame = frame
        known = true
        if (jump) {
            lateInARow = 0
            earlyInARow = 0
        }
    }

    fun nanosOf(frame: Long): Long = stampNanos + (frame - stampFrame) * 1_000_000_000L / sampleRate

    private companion object {
        const val JUMP_NANOS = 20_000_000L
        const val STEP_NANOS = 3_000_000L
    }
}
