package com.emilioeh.tomo.audio

import com.emilioeh.tomo.audio.fx.Glide
import com.emilioeh.tomo.audio.tape.RecordBus
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.roundToInt

/**
 * Stereo sound on its way between the audio thread and one other thread, in either direction. Nobody ever waits: what does not
 * fit is refused, and what is not there yet is missing. All of its room is there from the start.
 */
class SoundRing(seconds: Int) {
    private val room = seconds * SAMPLE_RATE
    private val sound = ShortArray(room * 2)
    private val put = AtomicLong()
    private val taken = AtomicLong()

    /** Whoever puts sound in has put in all of it. */
    @Volatile var ended = false
        private set

    val waiting: Int get() = (put.get() - taken.get()).toInt()
    val free: Int get() = room - waiting

    /** All is heard, or nothing more comes. */
    val done: Boolean get() = ended && waiting == 0

    fun end() { ended = true }

    /** All of [frames] or, when there is no room for them, nothing. */
    fun put(from: ShortArray, frames: Int): Boolean {
        if (frames > free) return false
        val start = put.get()
        for (i in 0 until frames * 2) sound[((start * 2 + i) % sound.size).toInt()] = from[i]
        put.addAndGet(frames.toLong())
        return true
    }

    /** Gives the number of frames, which may be 0. */
    fun take(to: ShortArray): Int {
        val frames = minOf(waiting, to.size / 2)
        val start = taken.get()
        for (i in 0 until frames * 2) to[i] = sound[((start * 2 + i) % sound.size).toInt()]
        taken.addAndGet(frames.toLong())
        return frames
    }

    internal fun put(left: FloatArray, right: FloatArray, frames: Int): Boolean {
        if (frames > free) return false
        val start = put.get()
        for (i in 0 until frames) {
            val at = (((start + i) % room) * 2).toInt()
            sound[at] = (left[i] * 32_767).roundToInt().toShort()
            sound[at + 1] = (right[i] * 32_767).roundToInt().toShort()
        }
        put.addAndGet(frames.toLong())
        return true
    }

    internal fun addTo(left: FloatArray, right: FloatArray, frames: Int, loud: Glide) {
        val there = minOf(frames, waiting)
        val start = taken.get()
        for (i in 0 until frames) {
            val by = loud.next() / 32_767f
            if (i >= there) continue
            val at = (((start + i) % room) * 2).toInt()
            left[i] += sound[at] * by
            right[i] += sound[at + 1] * by
        }
        taken.addAndGet(there.toLong())
    }
}

/**
 * Everything he hears from now on goes into [ring] too, but for the click: a performance. The FM-1's own sound is in it, on the beat.
 * When the ring is full it ends, because a hole in the music is worse.
 */
class StartPerformance(val ring: SoundRing) : EngineCommand {
    // Made here, because the audio thread may not make anything.
    internal val taking = Performing(ring)
}

/** Lets out what is still on its way, and ends the ring. */
data object StopPerformance : EngineCommand

/** Plays what comes through [ring], beside everything else. Null stops it. */
class PlaySound(val ring: SoundRing?) : EngineCommand

/** Audio thread only. */
internal class Performing(private val ring: SoundRing) {
    private val limiter = Limiter()
    private val left = FloatArray(PIECE)
    private val right = FloatArray(PIECE)

    // The phone waits for the FM-1, whose sound of the same beat comes in later.
    private val waitingLeft = FloatArray(RecordBus.MOST_DELAY + 1)
    private val waitingRight = FloatArray(RecordBus.MOST_DELAY + 1)
    private var at = 0
    private var behind = 0
    private var leftToGo = -1
    private val fm1Loud = Glide(1f, .01)

    fun begin(fm1Behind: Int, monitor: Boolean) {
        behind = fm1Behind.coerceIn(0, RecordBus.MOST_DELAY)
        fm1Loud.target = if (monitor) 0f else 1f
        fm1Loud.jump()
    }

    fun stop() { if (leftToGo < 0) leftToGo = behind + limiter.delayFrames }

    /** What the phone makes, before the click is on it. */
    fun hear(fromLeft: FloatArray, fromRight: FloatArray, frames: Int) {
        fromLeft.copyInto(left, 0, 0, frames)
        fromRight.copyInto(right, 0, 0, frames)
    }

    fun loud(i: Int, by: Float) {
        left[i] *= by
        right[i] *= by
    }

    /** With [monitor] the FM-1 is in the phone's sound already. False when it is over. */
    fun keep(fm1Left: FloatArray, fm1Right: FloatArray, monitor: Boolean, frames: Int): Boolean {
        fm1Loud.target = if (monitor) 0f else 1f
        for (i in 0 until frames) {
            waitingLeft[at] = left[i]
            waitingRight[at] = right[i]
            var from = at - behind
            if (from < 0) from += waitingLeft.size
            val fm1 = fm1Loud.next()
            left[i] = waitingLeft[from] + fm1Left[i] * fm1
            right[i] = waitingRight[from] + fm1Right[i] * fm1
            if (++at == waitingLeft.size) at = 0
        }
        limiter.process(left, right, frames)
        val fits = ring.put(left, right, frames)
        if (leftToGo >= 0) leftToGo = maxOf(0, leftToGo - frames)
        if (fits && leftToGo != 0) return true
        ring.end()
        return false
    }
}
