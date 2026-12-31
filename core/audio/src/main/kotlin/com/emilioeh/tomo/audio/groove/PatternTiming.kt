package com.emilioeh.tomo.audio.groove

import com.emilioeh.tomo.contracts.Feel
import com.emilioeh.tomo.contracts.GrooveNote
import com.emilioeh.tomo.contracts.GroovePattern
import com.emilioeh.tomo.contracts.GrooveTake
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.sqrt

/**
 * A note and the beat it is heard on, which is where it was played unless he picked another feel. [drawn] is where the
 * squares show it: the same, but one that swings stays on the square it swings from.
 */
data class HeardNote(val at: NoteAt, val note: GrooveNote, val beat: Double, val drawn: Double = beat)

/** When the notes of a pattern are heard, and for each beat whether it is drawn with four squares or three. */
class PatternTiming internal constructor(val notes: List<HeardNote>, val squares: List<Int>)

/**
 * Works out what each beat of a take was meant to be. A plain "to the nearest of 16 steps" would bend triplets,
 * shuffles and swing, so every beat is held against four even parts and three, and against the take's own swing if it
 * has one. The rest of the take helps when a beat is unclear. What fits nothing stays as it was played.
 *
 * The answer depends on the notes alone, not on the tempo, so nothing shifts when he makes the jam faster. What he tapped is
 * already where he meant it, on whatever squares, so it can only swing.
 *
 * [swing] is where in a beat its second half starts for the takes that swing. No note is changed for it.
 */
fun GroovePattern.timing(swing: Double = SWING): PatternTiming {
    val beats = bars * 4
    val squares = IntArray(beats) { if (it in beatsInThrees) 3 else 4 }
    val heard = takes.flatMapIndexed { index, take ->
        val meant = Meant(take, beats, beatsInThrees, swing.coerceIn(SWINGS))
        if (!take.tapped) for (beat in meant.inThrees) squares[beat] = 3
        take.notes.mapIndexed { i, note ->
            val tight = meant.beats[i]
            val beat = when (take.feel) {
                Feel.AS_PLAYED -> note.beat
                Feel.A_LITTLE_TIGHTER -> (note.beat + tight) / 2
                Feel.TIGHT -> tight
                Feel.SWUNG -> meant.swung[i]
            }
            val drawn = if (take.feel == Feel.SWUNG) tight else beat
            HeardNote(NoteAt(index, i), note, beat.mod(beats.toDouble()), drawn.mod(beats.toDouble()))
        }
    }
    return PatternTiming(heard, squares.toList())
}

/**
 * How much a jam swings before he changes it. It is the same for all its parts, or they would rub against each other: the
 * second half of a beat starts here, and what lies between moves along.
 */
const val SWING = .6

/** From straight to as far as a dotted note goes. */
val SWINGS = .5.. .75

private fun swung(part: Double, by: Double) = if (part < .5) part / .5 * by else by + (part - .5) / .5 * (1 - by)

/** The way back, for a place in the beat that is heard: which place in a straight beat it comes from. */
fun straight(part: Double, swing: Double): Double = if (part < swing) part / swing * .5 else .5 + (part - swing) / (1 - swing) * .5

/** Where the notes of a take were meant to be. They may lie a little before the first beat, so that half the way there is short. */
private class Meant(take: GrooveTake, private val beatsLong: Int, threes: List<Int>, private val swing: Double) {
    val beats = DoubleArray(take.notes.size) { take.notes[it].beat }
    val swung = beats.copyOf()
    val inThrees = mutableSetOf<Int>()

    /** Notes struck almost together, like a grace note, go as one. Two different drums do not: each was aimed at the beat. */
    private class Group(val notes: List<Int>, val middle: Double) {
        val beat = floor(middle + EARLY)
        val part = middle - beat
    }

    init { if (take.tapped) onlySwing() else guess(take, threes) }

    /** Thirds of a beat bounce by themselves, so those stay. */
    private fun onlySwing() = beats.forEachIndexed { i, it ->
        val whole = floor(it + 1e-6)
        val part = it - whole
        if (THREES.none { abs(it - part) < 1e-4 }) swung[i] = whole + swung(part, swing)
    }

    private fun guess(take: GrooveTake, threes: List<Int>) {
        val order = take.notes.indices.sortedWith(compareBy({ take.notes[it].drum?.ordinal ?: -1 }, { take.notes[it].beat }))
        val groups = ArrayList<Group>()
        var open = mutableListOf<Int>()
        fun close() { if (open.isNotEmpty()) groups += Group(open, open.sumOf { take.notes[it].beat } / open.size); open = mutableListOf() }
        for (i in order) {
            val last = open.lastOrNull()?.let { take.notes[it] }
            if (last != null && (last.drum != take.notes[i].drum || take.notes[i].beat - last.beat > TOGETHER)) close()
            open += i
        }
        close()

        val own = ownSwing(groups)
        val byBeat = groups.groupBy { it.beat.toInt().mod(beatsLong) }
        // Above zero speaks for fours, below for threes.
        val signs = byBeat.mapValues { (_, those) -> (those.cost(THREES) - those.cost(FOURS)) / (2 * WOBBLE * WOBBLE) }
        val lean = (signs.values.sum() / 6).coerceIn(-2.0, 2.0)
        for ((beat, those) in byBeat) {
            val sure = (signs.getValue(beat) + lean)
            val grid = when {
                beat in threes -> THREES
                own != null && those.cost(own) < minOf(those.cost(FOURS), those.cost(THREES)) -> own
                sure > SURE -> FOURS
                sure < -SURE -> THREES
                else -> null
            }
            if (grid === THREES && those.any { it.part > .2 }) inThrees += beat
            for (group in those) {
                val square = grid?.nearest(group.part) ?: FOURS.nearest(group.part).takeIf { abs(FOURS[it] - THREES[THREES.nearest(group.part)]) < 1e-9 } ?: continue
                val target = (grid ?: FOURS)[square]
                val bounced = if (grid === THREES) target else swung(FOURS_OF[(grid ?: FOURS).size]!![square], swing)
                for (i in group.notes) {
                    beats[i] = take.notes[i].beat - group.part + target
                    swung[i] = take.notes[i].beat - group.part + bounced
                }
            }
        }
    }

    /**
     * Light swing lies between straight and shuffle and belongs to the player, so it is measured: if the notes between
     * the beats all lean the same way, that is the grid. Null when they are straight, in threes, or all over the place.
     */
    private fun ownSwing(groups: List<Group>): DoubleArray? {
        fun steady(all: List<Double>, straight: Double, threes: Double): Double? {
            if (all.size < 3) return null
            val middle = all.sorted().let { (it[(it.size - 1) / 2] + it[it.size / 2]) / 2 }
            val far = maxOf(.03, 1.3 * WOBBLE / sqrt(all.size.toDouble()))
            val spread = all.sumOf { abs(it - middle) } / all.size
            return middle.takeIf { it > straight + far && it < threes - far && spread < WOBBLE * 1.2 }
        }
        val eighths = groups.map { it.part }.filter { it in .42.. .75 }
        val between = groups.map { it.part }.filter { it in .15.. .42 || it > .75 }
        if (between.isEmpty()) return steady(eighths, .5, 2 / 3.0)?.let { doubleArrayOf(0.0, it, 1.0) }
        val sixteenths = groups.map { it.part }.filter { it > .1 && it.mod(.5) in .14.. .44 }.map { it.mod(.5) }
        return steady(sixteenths, .25, 1 / 3.0 + .03)?.let { doubleArrayOf(0.0, it, .5, .5 + it, 1.0) }
    }

    private fun List<Group>.cost(grid: DoubleArray) = sumOf { group -> (group.part - grid[grid.nearest(group.part)]).let { it * it } }

    private companion object {
        /** How far off a careful player is, in beats: 15 ms at 120. */
        const val WOBBLE = .03
        const val SURE = 1.5
        const val TOGETHER = .06

        /** This much before a beat still belongs to it. */
        const val EARLY = .125
        val FOURS = doubleArrayOf(0.0, .25, .5, .75, 1.0)
        val THREES = doubleArrayOf(0.0, 1 / 3.0, 2 / 3.0, 1.0)

        /** What the squares of a grid with so many are when they are straight. */
        val FOURS_OF = mapOf(5 to FOURS, 3 to doubleArrayOf(0.0, .5, 1.0))

        fun DoubleArray.nearest(part: Double): Int = indices.minBy { abs(this[it] - part) }
    }
}
