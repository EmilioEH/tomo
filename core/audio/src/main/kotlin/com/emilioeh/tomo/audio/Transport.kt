package com.emilioeh.tomo.audio

import com.emilioeh.tomo.contracts.BeatClock
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.round
import kotlin.math.roundToLong

/** What a beat lasts at [bpm]: always a whole number of frames, so loops fit exactly. At most 0.0035% off. */
internal fun framesPerBeatAt(bpm: Double): Int = round(60.0 * SAMPLE_RATE / bpm.coerceIn(60.0, 200.0)).toInt()

internal fun bpmOf(framesPerBeat: Double): Double = 60.0 * SAMPLE_RATE / framesPerBeat

/** Where the beat is, counted in frames. Audio thread only. */
internal class Transport {
    var running = false
        private set
    var framesPerBeat = 24_000.0
        private set
    val bpm: Double get() = bpmOf(framesPerBeat)

    /** 0 to 3, or -1 while stopped. */
    val beat: Int get() = if (running) ((nextBeat - 1) and 3).toInt() else -1

    // Beats are always worked out from the last change, so rounding never adds up.
    private var frame = 0L
    private var changeFrame = 0L
    private var changeBeat = 0.0
    private var nextBeat = 0L

    /** Beats since bar 1, with a fraction. Below zero while counting in. */
    val beatsIn: Double get() = changeBeat + (frame - changeFrame) / framesPerBeat

    fun setTempo(bpm: Double) {
        if (bpm.isNaN()) return
        setFramesPerBeat(framesPerBeatAt(bpm).toDouble())
    }

    /** For following another clock, which keeps no whole frames. */
    private fun setFramesPerBeat(frames: Double) {
        if (frames == framesPerBeat) return
        changeBeat = beatsIn
        changeFrame = frame
        framesPerBeat = frames
    }

    /** Starts [countIn] beats before bar 1. */
    fun start(countIn: Int = 0) = place(-countIn.toDouble())

    /** Starts in the middle of things, or a little before bar 1 when [beat] is below zero. */
    fun startAt(beat: Double) = place(beat)

    fun stop() {
        if (!running) return
        place(0.0)
        running = false
    }

    private fun place(beat: Double) {
        running = true
        changeBeat = beat
        changeFrame = frame
        nextBeat = ceil(beat - 1e-9).toLong()
    }

    /**
     * Stays with another clock. [heardAtNanos] is when the next frame is heard. Small errors are bent away with at
     * most half a percent of speed; bigger ones, or any when [atOnce], are a jump, and true tells that one was made.
     */
    fun chase(clock: BeatClock, heardAtNanos: Long, atOnce: Boolean = false): Boolean {
        val pace = 60.0 * SAMPLE_RATE / clock.bpm.coerceIn(20.0, 400.0)
        val there = (heardAtNanos - clock.barOneNanos) * clock.bpm / 60e9
        val lateFrames = (there - beatsIn) * pace
        if (!running || atOnce || abs(lateFrames) > JUMP_FRAMES) {
            setFramesPerBeat(pace)
            place(there)
            return true
        }
        setFramesPerBeat(pace / (1 + (lateFrames / CATCH_UP_FRAMES).coerceIn(-MOST_BEND, MOST_BEND)))
        return false
    }

    /** How many frames from now the next beat falls, if that is less than [frames] away, and -1 if not. Each beat is given once. */
    fun takeBeat(frames: Int): Int {
        if (!running) return -1
        val due = dueFrame(nextBeat.toDouble())
        if (due >= frame + frames) return -1
        nextBeat++
        return maxOf(0, due - frame).toInt()
    }

    /** How many frames from now [beat] falls, counted from bar 1. Zero or less when it is already here. */
    fun framesUntil(beat: Double): Int = (dueFrame(beat) - frame).coerceIn(-1, Int.MAX_VALUE.toLong()).toInt()

    /** How many frames may be made before the next beat falls: at least one. */
    fun framesToNextBeat(): Int {
        if (!running) return Int.MAX_VALUE
        var next = floor(beatsIn + 0.5 / framesPerBeat) + 1
        var wait = framesUntil(next)
        while (wait <= 0) wait = framesUntil(++next)
        return wait
    }

    private fun dueFrame(beat: Double) = changeFrame + ((beat - changeBeat) * framesPerBeat).roundToLong()

    fun advance(frames: Int) {
        frame += frames
    }

    private companion object {
        const val JUMP_FRAMES = SAMPLE_RATE * 0.04
        const val CATCH_UP_FRAMES = SAMPLE_RATE * 1.0
        const val MOST_BEND = 0.005
    }
}
