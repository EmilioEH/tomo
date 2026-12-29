package com.emilioeh.tomo.midi

import com.emilioeh.tomo.contracts.BeatClock
import kotlin.math.abs
import kotlin.math.roundToLong

/**
 * Turns the FM-1's clock messages into one steady [BeatClock] (design spec, `FOLLOW`).
 *
 * Ticks only set the tempo: Melodee sends them while it stands still. Start, Continue and Stop decide
 * whether it runs. A straight line through the last four beats of ticks hides the shaking of single ones.
 *
 * While it stands still, `barOneNanos` is where Bar 1 would be if it went on from its place at the last tick.
 * Callers must serialize access.
 */
class ClockFollower(private val publish: (BeatClock?) -> Unit) {
    private val line = TickLine()
    private var lastIndex = 0L
    private var lastNanos: Long? = null

    /** How many ticks the last gap was longer than it should be: lost ones, or one that came late. */
    private var skipped = 0L
    private var gapsInARow = 0
    private var skippedInARow = 0L
    private var offInARow = 0

    private var running = false

    /** The tick number of Bar 1 while running. */
    private var origin = 0L

    /** The place to go on from, in ticks, while standing still. */
    private var place = 0L

    /** Set by Start, Continue or a jump: the next tick is this place. */
    private var nextPlace: Long? = null

    private var published: BeatClock? = null
    private var publishedAt = 0L

    val isRunning: Boolean get() = running

    fun onMessage(status: Int, data1: Int, data2: Int, nanos: Long) {
        when (status) {
            0xF8 -> onTick(nanos)
            0xFA -> nextPlace = 0L
            0xFB -> if (!running) nextPlace = place
            0xFC -> stop(nanos)
            0xF2 -> {
                val asked = ((data2 and 0x7F) shl 7 or (data1 and 0x7F)) * TICKS_PER_SIXTEENTH
                if (running || nextPlace != null) nextPlace = asked else place = asked
            }
        }
    }

    /** Call a few times a second while [isRunning]: ticks that stop coming send no message of their own. */
    fun checkStillTicking(nanos: Long) {
        val last = lastNanos ?: return
        if (running && nanos - last >= LOST_NANOS) stop(nanos)
    }

    fun reset() {
        line.clear()
        lastIndex = 0
        lastNanos = null
        skipped = 0
        gapsInARow = 0
        skippedInARow = 0
        offInARow = 0
        running = false
        place = 0
        nextPlace = null
        if (published != null) {
            published = null
            publish(null)
        }
    }

    private fun stop(nanos: Long) {
        nextPlace = null
        if (!running) return
        running = false
        place = lastIndex + 1 - origin
        publishNow(nanos)
    }

    private fun onTick(nanos: Long) {
        val index = countTick(nanos)
        lastIndex = index
        lastNanos = nanos

        val jump = nextPlace
        if (jump != null) {
            // Some firmwares start their ticks afresh with Start, so the old line may not fit any more.
            if (abs(line.errorOf(index, nanos)) > RESTART_NANOS) line.keepOnlyTempo()
            nextPlace = null
            running = true
            origin = index - jump
        }
        line.add(index, nanos)
        if (line.isKnown) {
            if (jump != null) publishNow(nanos) else publishIfItMoved(nanos)
        }
    }

    /** Works out which tick this is, and notices lost ticks, late ticks and a new tempo. */
    private fun countTick(nanos: Long): Long {
        val last = lastNanos ?: return lastIndex + 1
        val gap = nanos - last
        if (gap >= LOST_NANOS) {
            line.clear()
            forgetGaps()
            return lastIndex + 1
        }
        if (!line.isSteady) return lastIndex + 1

        // A long gap just before, and now one right behind it: that tick was late, not lost.
        if (skipped > 0 && gap < line.period / 2) {
            val index = lastIndex - skipped + 1
            line.dropLast()
            forgetGaps()
            return index
        }

        val whole = (gap / line.period).roundToLong()
        if (whole in 2..MOST_LOST && abs(gap - whole * line.period) < line.period * 0.3) {
            skipped = whole - 1
            skippedInARow += skipped
            if (++gapsInARow < 3) return lastIndex + whole
            // Three times running is no accident: it plays slower now.
            val index = lastIndex - (skippedInARow - skipped) + 1
            line.clear()
            forgetGaps()
            return index
        }
        skipped = 0
        gapsInARow = 0
        skippedInARow = 0

        val index = lastIndex + 1
        val error = line.errorOf(index, nanos)
        offInARow = when {
            abs(error) < line.tolerance -> 0
            error > 0 -> if (offInARow > 0) offInARow + 1 else 1
            else -> if (offInARow < 0) offInARow - 1 else -1
        }
        if (abs(offInARow) >= 2 && nextPlace == null) {
            line.keepLast(3)
            offInARow = 0
        }
        return index
    }

    private fun forgetGaps() {
        skipped = 0
        gapsInARow = 0
        skippedInARow = 0
        offInARow = 0
    }

    private fun publishIfItMoved(nanos: Long) {
        val old = published ?: return publishNow(nanos)
        val new = clock()
        val moved = beatsAt(new, nanos) - beatsAt(old, nanos)
        val isNews = nanos - publishedAt >= REPEAT_NANOS ||
            abs(new.bpm - old.bpm) > 0.05 ||
            (running && abs(moved) * line.period * TICKS_PER_BEAT > 300_000.0)
        if (isNews) publishNow(nanos)
    }

    private fun beatsAt(clock: BeatClock, nanos: Long): Double = (nanos - clock.barOneNanos) * clock.bpm / 60e9

    private fun publishNow(nanos: Long) {
        if (!line.isKnown) return
        val clock = clock()
        published = clock
        publishedAt = nanos
        publish(clock)
    }

    private fun clock(): BeatClock {
        val barOne = if (running) origin else lastIndex + 1 - place
        return BeatClock(running, 60e9 / (line.period * TICKS_PER_BEAT), line.timeOf(barOne))
    }

    /** A straight line through the last ticks: when each was due, and how far apart they are. */
    private class TickLine {
        private val indexes = LongArray(SIZE)
        private val times = LongArray(SIZE)
        private var count = 0
        private var next = 0

        /** Nanoseconds from tick to tick. 0 while not known. */
        var period = 0.0
            private set
        private var centerIndex = 0.0
        private var centerOffset = 0.0
        private var baseTime = 0L

        val isKnown: Boolean get() = period > 0
        val isSteady: Boolean get() = isKnown && count >= 6

        /** How far a tick may be off before it means something: wider while the line is young. */
        val tolerance: Double get() = 8e6 + 24e6 / count

        fun timeOf(index: Long): Long = baseTime + (centerOffset + (index - centerIndex) * period).roundToLong()

        fun errorOf(index: Long, nanos: Long): Double = if (isKnown) (nanos - timeOf(index)).toDouble() else 0.0

        fun add(index: Long, nanos: Long) {
            indexes[next] = index
            times[next] = nanos
            next = (next + 1) % SIZE
            if (count < SIZE) count++
            fit()
        }

        fun dropLast() {
            next = (next + SIZE - 1) % SIZE
            count--
        }

        fun keepLast(ticks: Int) {
            count = minOf(count, ticks)
            // The old tempo no longer holds.
            period = 0.0
        }

        fun keepOnlyTempo() {
            count = 0
        }

        fun clear() {
            count = 0
            period = 0.0
        }

        private fun fit() {
            val newest = (next + SIZE - 1) % SIZE
            baseTime = times[newest]
            var sumIndex = 0.0
            var sumTime = 0.0
            for (i in 0 until count) {
                val at = (newest + SIZE - i) % SIZE
                sumIndex += (indexes[at] - indexes[newest]).toDouble()
                sumTime += (times[at] - baseTime).toDouble()
            }
            val meanIndex = sumIndex / count
            val meanTime = sumTime / count
            // With a tempo from before, a few new ticks only move the beat. Without one, they must do.
            if (count >= (if (isKnown) 12 else 4)) {
                var spread = 0.0
                var together = 0.0
                for (i in 0 until count) {
                    val at = (newest + SIZE - i) % SIZE
                    val x = (indexes[at] - indexes[newest]) - meanIndex
                    spread += x * x
                    together += x * ((times[at] - baseTime) - meanTime)
                }
                val slope = together / spread
                if (slope in SHORTEST_PERIOD..LONGEST_PERIOD) period = slope
            }
            centerIndex = indexes[newest] + meanIndex
            centerOffset = meanTime
        }
    }

    companion object {
        const val LOST_NANOS: Long = 1_000_000_000L
        const val TICKS_PER_BEAT: Int = 24
        private const val TICKS_PER_SIXTEENTH = 6L

        /** Four beats of ticks. */
        private const val SIZE = 96
        private const val MOST_LOST = 6L
        private const val RESTART_NANOS = 8e6
        private const val REPEAT_NANOS = 500_000_000L

        // 20 to 400 beats a minute.
        private const val LONGEST_PERIOD = 125e6
        private const val SHORTEST_PERIOD = 6.25e6
    }
}
