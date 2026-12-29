package com.emilioeh.tomo.audio

import kotlin.math.roundToLong

/** Where the beat is, counted in frames. Audio thread only. */
internal class Transport {
    var running = false
        private set
    var bpm = 120.0
        private set

    /** 0 to 3, or -1 while stopped. */
    val beat: Int get() = if (running) ((nextBeat - 1) and 3).toInt() else -1

    // Beats are always worked out from the last change, so rounding never adds up.
    private var frame = 0L
    private var changeFrame = 0L
    private var changeBeat = 0.0
    private var nextBeat = 0L

    /** Beats since bar 1, with a fraction. */
    val beatsIn: Double get() = changeBeat + (frame - changeFrame) / framesPerBeat
    private val framesPerBeat get() = 60.0 * SAMPLE_RATE / bpm

    fun setTempo(bpm: Double) {
        if (bpm.isNaN()) return
        changeBeat = beatsIn
        changeFrame = frame
        this.bpm = bpm.coerceIn(60.0, 200.0)
    }

    fun setRunning(run: Boolean) {
        if (run == running) return
        running = run
        changeBeat = 0.0
        changeFrame = frame
        nextBeat = 0
    }

    /** How many frames from now the next beat falls, if that is less than [frames] away, and -1 if not. Each beat is given once. */
    fun takeBeat(frames: Int): Int {
        if (!running) return -1
        val due = changeFrame + ((nextBeat - changeBeat) * framesPerBeat).roundToLong()
        if (due >= frame + frames) return -1
        nextBeat++
        return maxOf(0, due - frame).toInt()
    }

    /** How many frames from now [beat] falls, counted from bar 1. Zero or less when it is already here. */
    fun framesUntil(beat: Double): Int =
        (changeFrame + ((beat - changeBeat) * framesPerBeat).roundToLong() - frame).coerceIn(-1, Int.MAX_VALUE.toLong()).toInt()

    fun advance(frames: Int) {
        frame += frames
    }
}
