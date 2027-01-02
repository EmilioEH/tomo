package com.emilioeh.tomo.audio.groove

import com.emilioeh.tomo.contracts.ChordStep
import com.emilioeh.tomo.contracts.Feel
import com.emilioeh.tomo.contracts.GrooveNote
import com.emilioeh.tomo.contracts.GrooveTake
import com.emilioeh.tomo.contracts.GroovePart
import com.emilioeh.tomo.contracts.GroovePattern
import com.emilioeh.tomo.contracts.Quantize
import kotlin.math.abs

/** Which note: the take it came in with, and its place there. */
data class NoteAt(val take: Int, val index: Int)

/** Which chords of a progression are there while he plays, as a [GrooveTake] keeps it: one of the two kinds, or none. */
data class Under(val on: List<Int> = emptyList(), val over: List<ChordStep> = emptyList(), val minor: Boolean = false) {
    companion object { val NOTHING = Under() }
}

val GrooveTake.under: Under get() = Under(on, over, overMinor)

/** All that is in it swings. */
val GroovePattern.swings: Boolean get() = takes.isNotEmpty() && takes.all { it.feel == Feel.SWUNG }

/**
 * One part under one letter while he works on it: what it is now, and the way back. Every change gives a new book and
 * leaves the old one as it was, so undo brings back exactly what was there.
 */
class PatternBook private constructor(val part: GroovePart, val now: GroovePattern, private val before: List<GroovePattern>) {
    constructor(part: GroovePart, now: GroovePattern = GroovePattern()) : this(part, now, emptyList())

    /** A jam that was opened again has no steps back, but its takes still come off one by one. */
    val canUndo: Boolean get() = before.isNotEmpty() || now.takes.isNotEmpty()

    fun undo(): PatternBook = when {
        before.isNotEmpty() -> PatternBook(part, before.last(), before.dropLast(1))
        now.takes.isNotEmpty() -> PatternBook(part, now.copy(takes = now.takes.dropLast(1)))
        else -> this
    }

    /** Everything between starting and stopping, just as it was played, [under] which chords. An empty part becomes as long as it was: [bars]. */
    fun played(notes: List<GrooveNote>, bars: Int = now.bars, under: Under = Under.NOTHING): PatternBook {
        val long = now.copy(bars = if (now.takes.isEmpty()) bars else now.bars)
        val there = notes.filter { it.beat in long }
        return if (there.isEmpty()) this else to(long.copy(takes = now.takes + GrooveTake(there, on = under.on, over = under.over, overMinor = under.minor)))
    }

    /**
     * Puts a note on a step. On Bass and Lead he taps one note at a time and on Rhythm one chord, so there it takes the place of
     * what is on that step already; on Drums only the same drum makes way. Taps over other chords than the last ones, as [under] says,
     * are a take of their own, so that each keeps the chords it belongs to. Where [quantize] brings two places together, they are one.
     */
    fun tapped(note: GrooveNote, under: Under = Under.NOTHING, quantize: Quantize? = null): PatternBook {
        if (note.beat !in now) return this
        val cleared = now.takes.map { take -> take.copy(notes = take.notes.filterNot { it.drum == note.drum && (abs(it.beat - note.beat) < SAME_STEP || together(it.beat, note.beat, quantize, now.bars * 4)) }) }
        val last = cleared.lastOrNull()
        val takes = if (last != null && last.tapped && last.under == under) cleared.dropLast(1) + last.copy(notes = last.notes + note)
        // On a track that swings, what he adds swings too.
        else cleared + GrooveTake(listOf(note), if (now.swings) Feel.SWUNG else Feel.AS_PLAYED, tapped = true, on = under.on, over = under.over, overMinor = under.minor)
        return to(now.copy(takes = takes.withoutEmpty()))
    }

    fun removed(at: NoteAt): PatternBook = changed(at) { null }

    /** Louder, softer, longer, or somewhere else. Null takes it out. */
    fun changed(at: NoteAt, change: (GrooveNote) -> GrooveNote?): PatternBook {
        val take = now.takes.getOrNull(at.take) ?: return this
        val note = take.notes.getOrNull(at.index) ?: return this
        val new = change(note)?.takeIf { it.beat in now }
        if (new == note) return this
        val notes = if (new == null) take.notes.filterIndexed { i, _ -> i != at.index } else take.notes.toMutableList().also { it[at.index] = new }
        return to(now.copy(takes = now.takes.toMutableList().also { it[at.take] = take.copy(notes = notes) }.withoutEmpty()))
    }

    /** He puts a note somewhere else. Where [quantize] brings it together with another one, it takes that one's place, as a tap does. */
    fun moved(at: NoteAt, beat: Double, quantize: Quantize? = null): PatternBook {
        val note = now.takes.getOrNull(at.take)?.notes?.getOrNull(at.index) ?: return this
        val to = beat.mod(now.bars * 4.0)
        if (to == note.beat) return this
        val takes = now.takes.mapIndexed { t, take ->
            take.copy(notes = take.notes.mapIndexedNotNull { i, it -> if (t == at.take && i == at.index) it.copy(beat = to) else it.takeUnless { it.drum == note.drum && together(it.beat, to, quantize, now.bars * 4) } })
        }
        return to(now.copy(takes = takes.withoutEmpty()))
    }

    /** A shorter pattern loses the notes at its end, until undo. */
    fun withBars(bars: Int): PatternBook {
        if (bars == now.bars || bars !in BARS) return this
        val takes = now.takes.map { take -> take.copy(notes = take.notes.filter { it.beat < bars * 4 }) }
        return to(GroovePattern(bars, takes.withoutEmpty(), now.beatsInThrees.filter { it < bars * 4 }))
    }

    /** Three squares for this beat, or four again. */
    fun withThrees(beat: Int, threes: Boolean): PatternBook {
        if (beat !in 0 until now.bars * 4 || threes == beat in now.beatsInThrees) return this
        return to(now.copy(beatsInThrees = if (threes) (now.beatsInThrees + beat).sorted() else now.beatsInThrees - beat))
    }

    fun cleared(): PatternBook = if (now.takes.isEmpty()) this else to(now.copy(takes = emptyList()))

    /** Only how a take is heard, so it is no step for undo: that takes off the take, whatever he picked for it. */
    fun withFeel(take: Int, feel: Feel): PatternBook {
        fun GroovePattern.picked() = takes.getOrNull(take)?.let { old -> copy(takes = takes.toMutableList().also { it[take] = old.copy(feel = feel) }) } ?: this
        return PatternBook(part, now.picked(), before.map { it.picked() })
    }

    /** Everything swings, or nothing does. No step for undo either. */
    fun withSwing(on: Boolean): PatternBook {
        fun GroovePattern.picked() = copy(takes = takes.map { if (on) it.copy(feel = Feel.SWUNG) else if (it.feel == Feel.SWUNG) it.copy(feel = Feel.AS_PLAYED) else it })
        return PatternBook(part, now.picked(), before.map { it.picked() })
    }

    /** Replaces the entire pattern as one undo step. */
    fun replaced(pattern: GroovePattern): PatternBook = to(pattern)

    /** Replaces the current pattern without adding another undo step (so cycling ideas undoes straight back). */
    fun swappedTop(pattern: GroovePattern): PatternBook = PatternBook(part, pattern, before)

    /** Every note changed the same way, also in what undo brings back. It is no step of its own. */
    fun mapped(change: (GrooveNote) -> GrooveNote): PatternBook {
        fun GroovePattern.changed() = copy(takes = takes.map { take -> take.copy(notes = take.notes.map(change)) })
        return PatternBook(part, now.changed(), before.map { it.changed() })
    }

    private fun to(new: GroovePattern) = if (new == now) this else PatternBook(part, new, (before + now).takeLast(MOST_STEPS))
    private operator fun GroovePattern.contains(beat: Double) = beat >= 0 && beat < bars * 4
    private fun List<GrooveTake>.withoutEmpty() = filter { it.notes.isNotEmpty() }

    companion object {
        val BARS = listOf(1, 2, 4)
        private const val SAME_STEP = 1e-3
        private const val MOST_STEPS = 200
    }
}
