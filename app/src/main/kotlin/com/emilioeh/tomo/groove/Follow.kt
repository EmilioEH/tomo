package com.emilioeh.tomo.groove

import com.emilioeh.tomo.audio.groove.HeardNote
import com.emilioeh.tomo.contracts.Chord
import com.emilioeh.tomo.contracts.ChordQuality
import com.emilioeh.tomo.contracts.GrooveNote
import com.emilioeh.tomo.contracts.GroovePart
import com.emilioeh.tomo.contracts.GroovePattern
import com.emilioeh.tomo.contracts.JamKey
import com.emilioeh.tomo.contracts.KeyPlace
import com.emilioeh.tomo.play.Flavor
import com.emilioeh.tomo.play.chordOnBeat
import com.emilioeh.tomo.play.with
import kotlin.math.floor

/** The four chords that go round, for tracks that go along with them. */
class Follow(val chords: List<Chord>, /** All eight pads. */ val pads: List<Chord>, val key: JamKey, val loopBars: Int) {
    fun on(beat: Double): Chord = chords[chordOnBeat(beat + LEAN, loopBars)]

    /** What `GrooveTake.on` keeps: where the chords stand in the key while he plays, for each half bar of four bars from [bar] on. */
    fun standing(bar: Int): List<Int> = List(HALF_BARS) { standOf(chords[chordOnBeat(bar * 4.0 + it * 2, loopBars)], key) }

    /** A note played over one chord, moved so that it is the same over another. In between it takes the shortest way. */
    fun moved(note: GrooveNote, from: Int, to: Chord): GrooveNote {
        val place = note.place ?: return note
        val until = standOf(to, key)
        if (from == until) return note
        // The one chord that is not the key's own stands a half tone under its step.
        val whole = key.place(key.note(place) + 1).takeIf { from >= LOW && !it.halfUp && it.step == from % LOW } ?: place
        val steps = whole.step + (until % LOW - from % LOW + 3).mod(7) - 3
        var new = KeyPlace(steps.mod(7), whole.octave + Math.floorDiv(steps, 7), whole.halfUp)
        if (until >= LOW && !new.halfUp && new.step == until % LOW) new = key.place(key.note(new) - 1)
        val quality = note.chord ?: return note.copy(place = new)
        val root = key.note(new).mod(12)
        val home = pads.firstOrNull { standOf(it, key) == from }
        val flavor = if (quality == home?.quality) null else flavorOf(quality)
        val plain = if (root == to.root) to.quality else pads.firstOrNull { it.root == root }?.quality ?: own(new.step, key.minor)
        return note.copy(place = new, chord = plain.with(flavor))
    }

    /** Only the rhythm of a chord stays, for one that was played without any progression. */
    fun replaced(note: GrooveNote, to: Chord): GrooveNote = note.copy(
        place = key.place(60 + to.root).copy(octave = 0),
        chord = to.quality.with(note.chord?.let(::flavorOf)),
    )

    companion object {
        const val HALF_BARS = 8

        /** Added to the step of a chord a half tone under it, like Bb in C. */
        const val LOW = 10

        /** Who plays a little early means the chord that comes. */
        private const val LEAN = .3

        fun standOf(chord: Chord, key: JamKey): Int = key.place(60 + chord.root).let { if (it.halfUp) LOW + (it.step + 1) % 7 else it.step }
        fun halfBar(beat: Double): Int = floor((beat + LEAN) / 2).toInt().mod(HALF_BARS)

        private fun flavorOf(quality: ChordQuality): Flavor? = when (quality) {
            ChordQuality.MAJOR, ChordQuality.MINOR -> null
            ChordQuality.SEVENTH, ChordQuality.MINOR_SEVENTH -> Flavor.SEVENTH
            ChordQuality.SIXTH, ChordQuality.MINOR_SIXTH -> Flavor.SIXTH
            ChordQuality.NINTH, ChordQuality.MINOR_NINTH -> Flavor.NINTH
            ChordQuality.SUS, ChordQuality.MINOR_SUS -> Flavor.SUS
        }
    }
}

/**
 * What a part plays when it goes along with the progression. Each note keeps its place over its chord: what he played over
 * the first one comes back over the second, a few steps higher or lower. So a loop that he played along with these very
 * chords stays exactly as it was. [rhythm] are the chords that Rhythm has by itself, for a line that he played over those.
 */
fun GroovePattern.following(kind: GroovePart, follow: Follow, rhythm: List<HeardNote>, rhythmBeats: Int): GroovePattern {
    if (kind == GroovePart.DRUMS || kind == GroovePart.SAMPLES || takes.isEmpty()) return this
    val long = maxOf(bars, minOf(4, follow.loopBars))
    val under = rhythm.filter { it.note.chord != null }.sortedBy { it.beat }
    fun standUnder(beat: Double): Int {
        if (under.isEmpty()) return 0 // the key's own chord
        val at = beat.mod(rhythmBeats.toDouble())
        val note = (under.lastOrNull { it.beat <= at + .3 } ?: under.last()).note
        return Follow.standOf(Chord(follow.key.note(note.place!!).mod(12), note.chord!!), follow.key)
    }
    return GroovePattern(
        long,
        takes.map { take ->
            take.copy(
                notes = (0 until long / bars).flatMap { round ->
                    take.notes.map { note ->
                        val beat = note.beat + round * bars * 4
                        val to = follow.on(beat)
                        when {
                            take.on.size == Follow.HALF_BARS -> follow.moved(note, take.on[Follow.halfBar(note.beat)], to)
                            note.chord != null -> follow.replaced(note, to)
                            else -> follow.moved(note, standUnder(note.beat), to)
                        }.copy(beat = beat)
                    }
                },
            )
        },
        (0 until long / bars).flatMap { round -> beatsInThrees.map { it + round * bars * 4 } },
    )
}
