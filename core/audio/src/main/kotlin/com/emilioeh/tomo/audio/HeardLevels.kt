package com.emilioeh.tomo.audio

import com.emilioeh.tomo.audio.tape.TRACKS
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sqrt

/**
 * How loud each of a few sounds is, low, in the middle and high, about 90 times a second, and when that is heard. The audio thread
 * writes it, and whoever draws reads what is due by now. Nobody waits and nothing is made. It remembers some three seconds,
 * which is far longer than any sound is on its way to his ears.
 */
class HeardLevels internal constructor(val sounds: Int) {
    private val times = LongArray(ROOM)
    private val levels = FloatArray(ROOM * sounds * RANGES)

    /** How many moments there have been. */
    @Volatile var written = 0L
        private set

    internal fun put(heardAtNanos: Long, from: FloatArray) {
        val slot = (written % ROOM).toInt()
        times[slot] = heardAtNanos
        from.copyInto(levels, slot * sounds * RANGES)
        written++ // only the audio thread writes
    }

    /** When moment [at] is heard, or null when it is not made yet or already forgotten. */
    fun heardAt(at: Long): Long? {
        if (at < oldest || at >= written) return null
        val time = times[(at % ROOM).toInt()]
        return time.takeIf { at >= oldest }
    }

    /** The first moment that is still remembered. */
    val oldest: Long get() = (written - ROOM + SPARE).coerceAtLeast(0)

    /** Copies moment [at] to [into], which has [RANGES] numbers for each sound, from 0 to 1. False when it was overwritten meanwhile. */
    fun copy(at: Long, into: FloatArray): Boolean {
        if (at < oldest || at >= written) return false
        val slot = (at % ROOM).toInt() * sounds * RANGES
        levels.copyInto(into, 0, slot, slot + sounds * RANGES)
        return at >= oldest
    }

    companion object {
        const val LOW = 0
        const val MIDDLE = 1
        const val HIGH = 2
        const val RANGES = 3

        /** What comes out of the phone but belongs to no track: a performance he listens to. */
        const val NO_TRACK = TRACKS
        private const val ROOM = 256
        private const val SPARE = 8
    }
}

/** Measures for [HeardLevels] while the sound is made. Audio thread only. */
internal class LevelMeter(private val sounds: Int) {
    val levels = HeardLevels(sounds)
    private val mono = Array(sounds) { FloatArray(PIECE) }
    private val before = FloatArray(PIECE)
    private val lowest = FloatArray(sounds)
    private val upToHigh = FloatArray(sounds)
    private val sums = FloatArray(sounds * HeardLevels.RANGES)
    private val out = FloatArray(sounds * HeardLevels.RANGES)
    private var measured = 0
    private var since = 0L

    /** For whoever adds to it by himself: both sides together. */
    fun of(sound: Int): FloatArray = mono[sound]

    fun begin(frames: Int) {
        for (one in mono) one.fill(0f, 0, frames)
    }

    fun add(sound: Int, left: FloatArray, right: FloatArray, frames: Int, loud: Float = 1f) {
        val to = mono[sound]
        for (i in 0 until frames) to[i] += (left[i] + right[i]) * loud
    }

    /** What is added to [left] and [right] from here on belongs to whoever [addNew] names. */
    fun mark(left: FloatArray, right: FloatArray, frames: Int) {
        for (i in 0 until frames) before[i] = left[i] + right[i]
    }

    fun addNew(sound: Int, left: FloatArray, right: FloatArray, frames: Int) {
        val to = mono[sound]
        for (i in 0 until frames) {
            val now = left[i] + right[i]
            to[i] += now - before[i]
            before[i] = now
        }
    }

    /** The piece is done, and its first frame is heard at [heardAtNanos]. [loud] is what still changes all of it. */
    fun end(frames: Int, heardAtNanos: Long, loud: Float = 1f) {
        if (measured == 0) since = heardAtNanos
        for (sound in 0 until sounds) {
            val from = mono[sound]
            var low = lowest[sound]
            var under = upToHigh[sound]
            var lows = 0f
            var middles = 0f
            var highs = 0f
            for (i in 0 until frames) {
                val x = from[i] * .5f
                low += (x - low) * TO_LOW
                under += (x - under) * TO_HIGH
                val middle = under - low
                val high = x - under
                lows += low * low
                middles += middle * middle
                highs += high * high
            }
            // Next to nothing would only cost time, and never end.
            lowest[sound] = if (abs(low) < 1e-9f) 0f else low
            upToHigh[sound] = if (abs(under) < 1e-9f) 0f else under
            val at = sound * HeardLevels.RANGES
            val much = loud * loud
            sums[at] += lows * much
            sums[at + 1] += middles * much
            sums[at + 2] += highs * much
        }
        measured += frames
        if (measured < WINDOW) return
        for (i in sums.indices) {
            out[i] = sqrt(sums[i] / measured)
            sums[i] = 0f
        }
        measured = 0
        levels.put(since, out)
    }

    private companion object {
        const val WINDOW = 480 // 10 ms
        val TO_LOW = 1 - exp(-2 * PI * 150 / SAMPLE_RATE).toFloat()
        val TO_HIGH = 1 - exp(-2 * PI * 2_500 / SAMPLE_RATE).toFloat()
    }
}
