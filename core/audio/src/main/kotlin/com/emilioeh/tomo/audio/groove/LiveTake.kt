package com.emilioeh.tomo.audio.groove

import com.emilioeh.tomo.contracts.GrooveNote
import com.emilioeh.tomo.contracts.GroovePart
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor

/**
 * What he plays between starting and stopping, just as he plays it. Beats count from where the jam begins, and what
 * matters is the beat he *heard* when his finger came down, so the caller takes the phone's delay into account.
 *
 * A part that has notes keeps its [bars]. An empty one takes as many as he plays: 1, 2 or 4, but no more than [bars].
 */
class LiveTake(
    /** One of the first five. */ private val kind: GroovePart, val bars: Int, private val empty: Boolean, private val from: Double,
    /** Changes a note that was played on the first beat and will come back on the second, which counts on from [firstBar]. */
    private val refit: (note: GrooveNote, playedAt: Double, homeAt: Double) -> GrooveNote = { note, _, _ -> note },
) {
    private class Held(val finger: Long, val start: Double, val note: GrooveNote)

    private val done = ArrayList<GrooveNote>() // with beats that go on counting, round after round
    private val held = ArrayList<Held>()

    val hasNotes get() = done.isNotEmpty() || held.isNotEmpty()

    /** The bar in which he began, or rather the one where a part of [bars] begins its round. */
    fun firstBar(bars: Int): Int {
        val first = (done.map { it.beat } + held.map { it.start }).minOrNull() ?: return 0
        val bar = floor((first + EARLY) / 4).toInt()
        return bar - bar.mod(bars)
    }

    /** [note] says what was struck. When it was is [beat]. */
    fun down(finger: Long, note: GrooveNote, beat: Double) {
        // Practicing along with the count-in stays out, but a first note that is a bit early does not.
        if (beat < from - EARLY) return
        if (kind == GroovePart.DRUMS) {
            done += note.copy(beat = beat)
            return
        }
        up(finger, beat)
        // There is one chord at a time, so a new one ends the last. Single notes and strings ring on by themselves.
        if (note.chord != null) held.toList().forEach { if (it.note.chord != null) up(it.finger, beat) }
        held += Held(finger, beat, note)
    }

    fun up(finger: Long, beat: Double) {
        val one = held.firstOrNull { it.finger == finger } ?: return
        held -= one
        done += one.note.copy(beat = one.start, beats = (beat - one.start).coerceIn(SHORTEST, bars * 4.0))
    }

    /** What has been played until now, to go round while he plays on. */
    fun notes(): List<GrooveNote> = folded(bars)

    /** Ends the take at [beat]. Gives how long the part is now, and the notes in it. */
    fun finish(beat: Double): Pair<Int, List<GrooveNote>> {
        held.toList().forEach { up(it.finger, beat) }
        if (!empty || done.isEmpty()) return bars to folded(bars)
        val first = floor((done.minOf { it.beat } + EARLY) / 4) * 4
        // He stops around the first beat of the next bar, sooner or later, and often with a last note on that beat.
        val played = maxOf(beat - LATE_STOP, done.maxOf { it.beat } - LATE_NOTE) - first
        val needed = ceil(played / 4).toInt()
        val long = PatternBook.BARS.firstOrNull { it >= needed && it <= bars } ?: bars
        // That last note is the first one again. Both together would stumble each time round.
        val end = first + long * 4
        done.removeAll { last -> last.beat > end - SAME / 2 && done.any { it.beat < last.beat && it soundsLike last && abs(it.beat + long * 4 - last.beat) < SAME } }
        return long to folded(long)
    }

    private infix fun GrooveNote.soundsLike(other: GrooveNote) = drum == other.drum && place == other.place && chord == other.chord

    private fun folded(bars: Int): List<GrooveNote> {
        val home = firstBar(bars) * 4
        return done.map { note ->
            val at = note.beat.mod(bars * 4.0).let { if (it < bars * 4.0) it else 0.0 }
            refit(note.copy(beat = at), note.beat, home + at)
        }
    }

    private companion object {
        const val EARLY = .5
        const val LATE_STOP = .75
        const val LATE_NOTE = .5
        const val SAME = .2
        const val SHORTEST = 1 / 16.0
    }
}
