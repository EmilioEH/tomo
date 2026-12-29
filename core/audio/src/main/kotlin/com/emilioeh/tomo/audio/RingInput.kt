package com.emilioeh.tomo.audio

import kotlin.math.abs

/**
 * Sound from outside on its way to the audio thread. One thread writes, the audio thread reads, nobody waits.
 * It hides blocks that come up to 40 ms late, and fades out and in around longer gaps.
 */
internal class RingInput : PcmInput {
    private val ring = ShortArray(CAPACITY * 2)

    @Volatile private var written = 0L
    @Volatile private var readUpTo = 0L

    /** Counts openings and closings, so the reader notices each. Zero rate means closed. */
    @Volatile private var opened = 0
    @Volatile private var rate = 0
    @Volatile private var firstFrame = 0L
    private var channels = 2

    /** When frame 0 sounded, or would have. Moves along with the other clock. */
    @Volatile private var zeroNanos = 0L
    private var zeroKnown = false

    override fun open(sampleRate: Int, channels: Int) {
        this.channels = channels.coerceAtLeast(1)
        zeroKnown = false
        firstFrame = written
        rate = sampleRate
        opened++
    }

    override fun close() {
        rate = 0
        opened++
    }

    override fun write(samples: ShortArray, frames: Int, soundedAtNanos: Long): Int {
        val rate = rate
        if (rate == 0) return 0
        val from = written
        val zero = soundedAtNanos - (from * 1e9 / rate).toLong()
        zeroNanos = if (!zeroKnown || abs(zero - zeroNanos) > STEP_NANOS) zero else zeroNanos + (zero - zeroNanos) / 32
        zeroKnown = true
        val take = minOf(frames, (CAPACITY - (from - readUpTo)).toInt())
        val second = if (channels > 1) 1 else 0
        for (i in 0 until take) {
            val at = ((from + i).toInt() and MASK) * 2
            ring[at] = samples[i * channels]
            ring[at + 1] = samples[i * channels + second]
        }
        written = from + take
        return take
    }

    // ---- the audio thread's side

    private val pace = AdaptiveResampler()
    private var seen = 0
    private var seenRate = 0
    private var position = 0.0
    private var playing = false

    /** Goes up whenever the sound comes back, because it may be a little older or younger than before. */
    var starts = 0
        private set

    /** When the sound that [render] gives next sounded, or 0 while there is none. */
    val soundedAtNanos: Long
        get() = if (playing) zeroNanos + (position * 1e9 / seenRate).toLong() else 0

    /** Fills both with [frames] at 48 kHz. False when there is only silence. */
    fun render(left: FloatArray, right: FloatArray, frames: Int): Boolean {
        val now = opened
        if (now != seen) {
            if (playing) {
                // What was there before ends softly, whatever comes next.
                read(left, right, frames, from = 1f, to = 0f, step = seenRate.toDouble() / SAMPLE_RATE)
                playing = false
                return true
            }
            seen = now
            seenRate = rate
            position = firstFrame.toDouble()
            readUpTo = firstFrame
            pace.reset()
        }
        if (seenRate == 0) return silence(left, right, frames)
        val wanted = seenRate * WANTED_SECONDS
        val there = written - position
        if (!playing) {
            if (there < wanted) return silence(left, right, frames)
            position += there.toLong() - wanted.toLong() // after a gap, no older sound than usual
            pace.reset()
            playing = true
            starts++
            val step = seenRate.toDouble() / SAMPLE_RATE
            read(left, right, frames, from = 0f, to = 1f, step)
            return true
        }
        pace.follow(there / seenRate, frames.toDouble() / SAMPLE_RATE)
        val step = seenRate.toDouble() / SAMPLE_RATE * (1 + pace.bend)
        val after = there - frames * step
        if (after < SPARE || there > wanted * 5) {
            read(left, right, frames, from = 1f, to = 0f, step)
            playing = false
            return true
        }
        read(left, right, frames, from = 1f, to = 1f, step)
        return true
    }

    private fun silence(left: FloatArray, right: FloatArray, frames: Int): Boolean {
        left.fill(0f, 0, frames)
        right.fill(0f, 0, frames)
        return false
    }

    private fun read(left: FloatArray, right: FloatArray, frames: Int, from: Float, to: Float, step: Double) {
        val change = (to - from) / frames
        val oldest = written - CAPACITY
        for (i in 0 until frames) {
            val whole = position.toLong()
            val t = (position - whole).toFloat()
            val loud = (from + change * (i + 1)) / 32_768f
            val a = maxOf(whole - 1, oldest, 0L)
            left[i] = loud * curve(at(a, 0), at(whole, 0), at(whole + 1, 0), at(whole + 2, 0), t)
            right[i] = loud * curve(at(a, 1), at(whole, 1), at(whole + 1, 1), at(whole + 2, 1), t)
            position += step
        }
        readUpTo = position.toLong() - 2
    }

    private fun at(frame: Long, side: Int): Float = ring[(frame.toInt() and MASK) * 2 + side].toFloat()

    companion object {
        private const val CAPACITY = 1 shl 15
        private const val MASK = CAPACITY - 1
        private const val WANTED_SECONDS = 0.066

        /** Never read closer than this to the newest sound, so there is always enough left to fade out. */
        private const val SPARE = 300
        private const val STEP_NANOS = 8_000_000L
    }
}
