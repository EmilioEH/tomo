package com.emilioeh.tomo.groove

import com.emilioeh.tomo.audio.groove.Under
import com.emilioeh.tomo.contracts.Chord
import com.emilioeh.tomo.contracts.ChordStep
import com.emilioeh.tomo.contracts.Feel
import com.emilioeh.tomo.contracts.GrooveNote
import com.emilioeh.tomo.contracts.GroovePart
import com.emilioeh.tomo.contracts.GroovePattern
import com.emilioeh.tomo.contracts.GrooveTake
import com.emilioeh.tomo.play.FEELING_BEATS
import com.emilioeh.tomo.play.Mood
import com.emilioeh.tomo.play.Scale
import com.emilioeh.tomo.play.feelingsOf
import com.emilioeh.tomo.play.isRich
import com.emilioeh.tomo.play.scaleIn
import kotlin.math.abs

/**
 * "Try an idea" when he has picked a progression. A shape says when something sounds and what it is to the chord: its root, its
 * fifth, the way into the next one. The notes come from his chords, so one shape is another line over each progression.
 * No AI and no randomness: the same chords give the same ideas.
 */
enum class Style(val swings: Boolean) {
    /** The simple progressions. */
    POP(false), SWING(true), LATIN(false), FUNK(false), SOUL(true);

    companion object {
        /** One that he changed himself goes by the one it still has the most of. */
        fun of(feeling: List<ChordStep>): Style {
            if (feeling.isEmpty()) return POP
            val near = Scale.entries.flatMap(::feelingsOf).maxBy { one -> one.steps.zip(feeling).count { (a, b) -> a == b } }
            return when (near.mood) {
                Mood.CROOKED -> SWING
                Mood.SUNLIT -> LATIN
                Mood.COOL -> FUNK
                Mood.WARM -> SOUL
            }
        }
    }
}

/** The ideas for a kind of part over the chords of [follow], in the order he gets them. Null for a part that has none of its own for them. */
fun chordIdeas(kind: GroovePart, follow: Follow, style: Style): List<GroovePattern>? {
    val round = Round(follow, minOf(FEELING_BEATS / 4, follow.loopBars))
    return when (kind) {
        GroovePart.DRUMS -> BEATS[style]?.map { GroovePattern(2, listOf(GrooveTake(it, style.feel, tapped = true))) }
        GroovePart.BASS -> BASS.getValue(style).map { round.pattern(style, round.bass(it, chromatic = style != Style.POP)) }
        GroovePart.RHYTHM -> CHORDS.getValue(style).map { round.pattern(style, round.chords(it)) }
        GroovePart.LEAD -> LEADS.getValue(style).map { round.pattern(style, round.lead(it)) }
        else -> null
    }
}

// ---- how a shape is written

/** `1.5:5:.4` is the fifth, one and a half beats in and held for .4. A `!` at the end makes it louder and a `,` softer. */
internal class Hit(written: String) {
    private val parts = written.trimEnd('!', ',').split(":")
    val beat = parts[0].toDouble()
    val what = parts[1]
    val beats = parts[2].toDouble()
    val velocity = (if (beat % 4 == 0.0) 104 else if (beat % 1 == 0.0) 96 else 86) + (if (written.endsWith('!')) 12 else if (written.endsWith(',')) -26 else 0)
}

internal fun hits(written: String) = written.split(" ").map(::Hit)

/** What happens over a chord that lasts a whole bar, and over one that lasts half of it. Several take turns. */
internal class Shape(four: List<String>, two: List<String>, one: String) {
    constructor(four: String, two: String, one: String) : this(listOf(four), listOf(two), one)

    val four = four.map(::hits)
    val two = two.map(::hits)
    val one = hits(one)
}

private class Cell(val from: Int, val beats: Int, val chord: Chord, val hits: List<Hit>)

/** The chords as they go round, for as long as an idea is. */
private class Round(private val follow: Follow, private val bars: Int) {
    private val key = follow.key
    private val beats = bars * 4

    private fun chordAt(beat: Double) = follow.on(beat.mod(beats.toDouble()))

    fun pattern(style: Style, notes: List<GrooveNote>): GroovePattern {
        val under: Under = follow.under(0)
        // One hand plays it, so each note ends where the next one begins.
        val inOrder = notes.sortedBy { it.beat }
        val single = inOrder.mapIndexed { i, note -> note.copy(beats = minOf(note.beats, (inOrder.getOrNull(i + 1)?.beat ?: (beats + inOrder[0].beat)) - note.beat)) }
        return GroovePattern(bars, listOf(GrooveTake(single, style.feel, tapped = true, on = under.on, over = under.over, overMinor = under.minor)))
    }

    private fun cells(shape: Shape): List<Cell> = (0 until bars).flatMap { bar ->
        val at = bar * 4
        fun chord(beat: Int) = follow.on(beat.toDouble())
        if ((1..3).all { chord(at + it) == chord(at) }) return@flatMap listOf(Cell(at, 4, chord(at), shape.four[bar % shape.four.size]))
        (0..1).flatMap { half ->
            val from = at + half * 2
            if (chord(from) == chord(from + 1)) listOf(Cell(from, 2, chord(from), shape.two[(bar * 2 + half) % shape.two.size]))
            else listOf(Cell(from, 1, chord(from), shape.one), Cell(from + 1, 1, chord(from + 1), shape.one))
        }
    }

    // ---- bass

    fun bass(shape: Shape, chromatic: Boolean): List<GrooveNote> {
        val cells = cells(shape)
        // Each root near the one before, so that the line walks instead of jumping.
        val roots = ArrayList<Int>()
        for (cell in cells) {
            val low = LOWEST_BASS + (cell.chord.root - LOWEST_BASS).mod(12)
            val before = roots.lastOrNull()
            roots += if (before == null) low else listOf(low, low + 12).filter { it <= HIGHEST_ROOT || it == low }.minBy { abs(it - before) }
        }
        var last = roots.last()
        return cells.flatMapIndexed { i, cell ->
            val next = (i + 1) % cells.size
            cell.hits.map { hit ->
                val beat = cell.from + hit.beat
                // Right before the next chord it is that one already.
                val early = chordAt(beat) != cell.chord
                val chord = if (early) cells[next].chord else cell.chord
                val root = if (early) roots[next] else roots[i]
                val pitch = if (hit.what == ">") into(roots[next], root, last, chord, chromatic) else degree(hit.what.toInt(), root, chord)
                last = pitch
                note(beat, hit, pitch)
            }
        }
    }

    /** 1 is the root, 5 the fifth, 8 the octave, and -5 the fifth below. */
    private fun degree(n: Int, root: Int, chord: Chord): Int {
        val scale = chord.scaleIn(key.shown)
        val pitch = if (n > 0) root + scale[(n - 1) % 7] + 12 * ((n - 1) / 7) else root + scale[-n - 1] - 12
        return if (pitch < LOWEST_BASS) pitch + 12 else pitch
    }

    /** The last note before the next root, which leads there. */
    private fun into(target: Int, root: Int, last: Int, chord: Chord, chromatic: Boolean): Int {
        if (target.mod(12) == root.mod(12)) return degree(-5, root, chord)
        val scale = chord.scaleIn(key.shown)
        val near = if (chromatic) listOf(target - 1, target + 1)
        else listOf(target - 1, target - 2, target + 1, target + 2).filter { (it - root).mod(12) in scale }
        return near.filter { it >= LOWEST_BASS && it != last }.minByOrNull { abs(it - last) } ?: degree(-5, root, chord)
    }

    // ---- chords

    fun chords(shape: Shape): List<GrooveNote> {
        val cells = cells(shape)
        val all = cells.flatMap { cell -> cell.hits.map { (cell.from + it.beat) to it } }
        // A chord that comes a little early is not struck again on the one.
        val early = cells.flatMap { cell -> cell.hits.filter { it.beat == cell.beats - .25 }.map { cell.from + it.beat } }
        val kept = all.filter { (beat, _) -> early.none { (beat - it).mod(beats.toDouble()) == .25 } }
        return kept.map { (beat, hit) ->
            val chord = chordAt(beat)
            GrooveNote(beat, hit.beats, minOf(127, hit.velocity - 6), place = key.place(60 + chord.root).copy(octave = 0), chord = chord.quality)
        }
    }

    // ---- lead

    /**
     * `=4` lands on a note of the chord, the one nearest to four half tones above the middle. `+1` is the next note up of those that
     * go with the chord, and with a `*` the nearest note of the chord itself in that direction.
     */
    fun lead(line: List<Hit>): List<GrooveNote> {
        var last = MIDDLE_LEAD
        return line.filter { it.beat < beats }.map { hit ->
            val chord = chordAt(hit.beat)
            val scale = chord.scaleIn(key.shown).toSet()
            val colors = chord.quality.steps.map { it % 12 }.toSet()
            // Bass has the root. A jazz chord says more with its other notes.
            val home = if (chord.quality.isRich) colors - 0 else colors
            fun within(notes: Set<Int>) = (LOWEST_LEAD..HIGHEST_LEAD).filter { (it - chord.root).mod(12) in notes }
            last = if (hit.what.startsWith("=")) (MIDDLE_LEAD + hit.what.drop(1).toInt()).let { aim -> within(home).minBy { abs(it - aim) } }
            else {
                val lands = hit.what.endsWith("*")
                val move = hit.what.trimEnd('*').toInt()
                val steps = within(if (lands) home else scale)
                val up = steps.filter { it > last }
                val down = steps.filter { it < last }.reversed()
                (if (move > 0) up.getOrNull(move - 1) ?: down[0] else down.getOrNull(-move - 1) ?: up[0])
            }
            note(hit.beat, hit, last)
        }
    }

    private fun note(beat: Double, hit: Hit, pitch: Int) = GrooveNote(beat, hit.beats, minOf(127, hit.velocity), place = key.place(pitch))

    private companion object {
        /** From here roots go down again. */
        const val HIGHEST_ROOT = 45
        const val LOWEST_LEAD = 60
        const val MIDDLE_LEAD = 71
        const val HIGHEST_LEAD = 84
    }
}

private val Style.feel get() = if (swings) Feel.SWUNG else Feel.AS_PLAYED
