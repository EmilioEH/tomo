package com.emilioeh.tomo.audio.groove

import com.emilioeh.tomo.contracts.GrooveNote
import com.emilioeh.tomo.contracts.GroovePart
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.log2
import kotlin.math.sqrt

/**
 * Works out how long a first take is and how fast, from when its notes began and when he stopped. Nobody stops exactly
 * on the beat, so when the notes themselves say where the next round begins, they win over his finger. When they say
 * nothing clear, his finger does. The notes are never moved, only the end of the loop.
 *
 * Makes no objects while measuring, so it may run on the audio thread. One thread at a time.
 */
class TakeLength {
    private val starts = DoubleArray(MOST)
    private var count = 0

    /** What was found: a loop of [bars] bars with [secondsPerBeat]. He played it [timesPlayed] times shorter when it was under a bar. */
    var secondsPerBeat = .5
        private set
    var bars = 1
        private set
    var timesPlayed = 1
        private set

    /** How long what he played is, in seconds. The loop is [timesPlayed] of these. */
    val seconds: Double get() = secondsPerBeat * bars * 4 / timesPlayed

    fun clear() {
        count = 0
    }

    /** A note began, this many seconds after the first one. In the order they were played, the first one too. */
    fun add(seconds: Double) {
        if (count < MOST) starts[count++] = seconds
    }

    /**
     * He stopped [stop] seconds after the first note. [again] tells that the last note is the first one of the next
     * round. The loop gets no more than [mostBars].
     */
    fun measure(stop: Double, again: Boolean, mostBars: Int) {
        val last = if (again && count > 2 && stop - starts[count - 1] < LANDING) starts[count - 1] else -1.0
        var best = Double.POSITIVE_INFINITY
        var bestBeat = 0.0
        var bestBars = 0
        if (count >= FEWEST) {
            var bars = 1
            while (bars <= mostBars) {
                val about = stop / (4 * bars)
                val step = about * (LATE + EARLY) / (4 * bars) / STEPS
                for (i in 0..STEPS) {
                    val beat = about - about * LATE / (4 * bars) + i * step
                    val cost = cost(beat, bars, stop, last)
                    if (cost < best) {
                        best = cost
                        bestBeat = beat
                        bestBars = bars
                    }
                }
                bars *= 2
            }
        }
        if (bestBars > 0) {
            var step = bestBeat * (LATE + EARLY) / (4 * bestBars) / STEPS / 2
            repeat(6) {
                val sooner = cost(bestBeat - step, bestBars, stop, last)
                val later = cost(bestBeat + step, bestBars, stop, last)
                if (minOf(sooner, later) < best) {
                    best = minOf(sooner, later)
                    bestBeat += if (sooner < later) -step else step
                }
                step /= 2
            }
        }
        if (bestBars > 0 && unsteady(bestBeat) < minOf(CLEAR, .2 + count * .075)) {
            secondsPerBeat = bestBeat
            this.bars = bestBars
            timesPlayed = 1
        } else {
            plain(if (last > 0) last else stop, mostBars)
        }
    }

    /** Just as long as he says, at the most usual speed that gives whole bars. */
    private fun plain(seconds: Double, mostBars: Int) {
        var long = seconds.coerceAtLeast(SHORTEST)
        timesPlayed = 1
        while (long < 4 * QUICKEST) {
            long *= 2
            timesPlayed *= 2
        }
        bars = 1
        var most = Double.POSITIVE_INFINITY
        var each = 1
        while (each <= mostBars) {
            val beat = long / (4 * each)
            val odd = abs(log2(beat / USUAL)) + if (beat in QUICKEST..SLOWEST) 0.0 else 100.0
            if (odd < most) {
                most = odd
                bars = each
            }
            each *= 2
        }
        secondsPerBeat = (long / (4 * bars)).coerceIn(QUICKEST, SLOWEST)
    }

    /** The lower, the more likely it is that he meant this. */
    private fun cost(beat: Double, bars: Int, stop: Double, last: Double): Double {
        if (beat !in QUICKEST..SLOWEST) return Double.POSITIVE_INFINITY
        val end = beat * 4 * bars
        val off = (end - stop) / beat
        // Reaching for the button takes a moment, so late is more likely than early.
        var cost = 1.5 * unsteady(beat) + (off / if (off < 0) 1.2 else .6).let { it * it }
        if (last > 0) cost += .2 * minOf(abs(end - last) / .02, 3.0)
        val odd = log2(beat / USUAL)
        return cost + .25 * odd * odd
    }

    /** How far the notes are from a grid of fours or threes: 0 is right on it, and 1 is what chance would give. */
    private fun unsteady(beat: Double): Double {
        var fours = 0.0
        var threes = 0.0
        for (i in 0 until count) {
            val at = starts[i] / beat
            val f = at * 4 - floor(at * 4 + .5)
            val t = at * 3 - floor(at * 3 + .5)
            fours += f * f
            threes += t * t
        }
        return sqrt(12 * minOf(fours, threes) / count)
    }

    companion object {
        /** So many first notes are more than enough to know. */
        const val MOST = 96
        private const val FEWEST = 4
        private const val STEPS = 80

        /** 200 and 60 beats a minute, the ends of the tempo slider. */
        const val QUICKEST = .3
        const val SLOWEST = 1.0
        private const val USUAL = 60 / 108.0
        private const val SHORTEST = .15

        /** How far his finger may be off, in beats. */
        private const val LATE = 1.0
        private const val EARLY = .5
        /** A few notes fit some grid by chance, so they have to fit better. */
        private const val CLEAR = .8

        /** After a last note on the one, he has this long to stop. */
        private const val LANDING = .9
    }
}

/** What a first take came to. [barOneNanos] is when he heard the beginning of the round that goes on now. */
class FirstLoop(val bpm: Double, val bars: Int, val notes: List<GrooveNote>, val barOneNanos: Long, val oneIsPlayed: Boolean)

/**
 * A first take in an empty jam. No click and no count-in: it waits for his first note, and what he plays makes the
 * loop. Times are when his finger came down, so the phone's delay does not matter: it is the same for all of them.
 */
class FirstTake(/** One of the first five. */ private val kind: GroovePart) {
    private class Held(val finger: Long, val start: Long, val note: GrooveNote, val string: Boolean)
    private class Done(val start: Long, val end: Long, val note: GrooveNote, val string: Boolean = false)

    private val done = ArrayList<Done>()
    private val held = ArrayList<Held>()
    private val first: Long? get() = (done.map { it.start } + held.map { it.start }).minOrNull()

    /** Nothing has been played yet. */
    val waiting get() = done.isEmpty() && held.isEmpty()

    fun seconds(nanos: Long): Double = first?.let { (nanos - it) / 1e9 } ?: 0.0

    /** It cannot get any longer, so it has to end by itself. */
    fun full(nanos: Long) = seconds(nanos) >= LONGEST_SECONDS

    /** [string] is true for one of many that a finger slides over. */
    fun down(finger: Long, note: GrooveNote, nanos: Long, string: Boolean = false) {
        if (kind == GroovePart.DRUMS) {
            done += Done(nanos, nanos, note)
            return
        }
        up(finger, nanos)
        // There is one chord at a time, so a new one ends the last. Single notes and strings ring on by themselves.
        if (note.chord != null) held.toList().forEach { if (it.note.chord != null) up(it.finger, nanos) }
        held += Held(finger, nanos, note, string)
    }

    fun up(finger: Long, nanos: Long) {
        val one = held.firstOrNull { it.finger == finger } ?: return
        held -= one
        done += Done(one.start, nanos, one.note, one.string)
    }

    /** Ends it. Null when he played nothing. */
    fun finish(nanos: Long): FirstLoop? {
        held.toList().forEach { up(it.finger, nanos) }
        val zero = first ?: return null
        done.sortBy { it.start }
        val opening = done.filter { it.start - zero < TOGETHER_NANOS }
        val last = done.last()
        // Two drums struck together count once, or a kick with a hat would weigh double. So does a finger over the strings.
        val length = TakeLength()
        var before = Long.MIN_VALUE
        var string = Long.MIN_VALUE
        for (one in done) {
            val strums = one.string && string != Long.MIN_VALUE && one.start - string < STRUM_NANOS
            if (!strums && (before == Long.MIN_VALUE || one.start - before > TOGETHER_NANOS)) {
                length.add((one.start - zero) / 1e9)
                before = one.start
            }
            if (one.string) string = one.start
        }
        val again = last.start - zero > TOGETHER_NANOS && opening.any { it.note soundsLike last.note }
        length.measure((nanos - zero) / 1e9, again, PatternBook.BARS.last())

        val beat = length.secondsPerBeat
        val round = length.seconds
        val long = length.bars * 4.0
        // The note on the next one is the first one again. Both together would stumble each time round.
        val landed = done.filter { it.start > zero + TOGETHER_NANOS && (it.start - zero) / 1e9 > round - SAME * beat && opening.any { one -> one.note soundsLike it.note } }
        done -= landed.toSet()
        val notes = ArrayList<GrooveNote>()
        for (time in 0 until length.timesPlayed) for (one in done) {
            val at = ((one.start - zero) / 1e9 + time * round) / beat
            val held = (one.end - one.start) / 1e9 / beat
            notes += one.note.copy(beat = at.mod(long).let { if (it < long) it else 0.0 }, beats = if (kind == GroovePart.DRUMS) one.note.beats else held.coerceIn(SHORTEST, long))
        }
        val whole = (round * 1e9).toLong()
        val near = if (length.timesPlayed == 1) (beat * .55e9).toLong() else 1_000_000L
        val rounds = ((nanos - zero + near) / whole).coerceAtLeast(1)
        return FirstLoop(60 / beat, length.bars, notes, zero + rounds * whole, landed.isNotEmpty())
    }

    private infix fun GrooveNote.soundsLike(other: GrooveNote) = drum == other.drum && place == other.place && chord == other.chord

    companion object {
        /** Four bars at the slowest tempo. */
        const val LONGEST_SECONDS = 16.0
        private const val TOGETHER_NANOS = 35_000_000L
        private const val STRUM_NANOS = 120_000_000L
        private const val SAME = .2
        private const val SHORTEST = 1 / 16.0
    }
}
