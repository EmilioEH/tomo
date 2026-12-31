package com.emilioeh.tomo.groove

import com.emilioeh.tomo.audio.groove.HeardNote
import com.emilioeh.tomo.audio.groove.Under
import com.emilioeh.tomo.contracts.Chord
import com.emilioeh.tomo.contracts.ChordQuality
import com.emilioeh.tomo.contracts.ChordStep
import com.emilioeh.tomo.contracts.GrooveNote
import com.emilioeh.tomo.contracts.GroovePart
import com.emilioeh.tomo.contracts.GroovePattern
import com.emilioeh.tomo.contracts.GrooveTake
import com.emilioeh.tomo.contracts.JamKey
import com.emilioeh.tomo.contracts.KeyPlace
import com.emilioeh.tomo.play.Flavor
import com.emilioeh.tomo.play.FEELING_BEATS
import com.emilioeh.tomo.play.chordIn
import com.emilioeh.tomo.play.chordOnBeat
import com.emilioeh.tomo.play.chordOver
import com.emilioeh.tomo.play.isRich
import com.emilioeh.tomo.play.movedOver
import com.emilioeh.tomo.play.stepOnBeat
import com.emilioeh.tomo.play.with
import kotlin.math.floor

/** The chords that go round, for tracks that go along with them. */
class Follow(val chords: List<Chord>, /** The key's eight pads. */ val pads: List<Chord>, val key: JamKey, val loopBars: Int, /** Those that may leave the key. Empty when the chords are four of the [pads]. */ private val steps: List<ChordStep> = emptyList()) {
    private fun chordAt(beat: Double) = chords[if (steps.isEmpty()) chordOnBeat(beat, loopBars) else stepOnBeat(beat, steps, loopBars)]
    fun on(beat: Double): Chord = chordAt(beat + LEAN)

    /** What a take keeps of the chords while he plays: where they stand in the key, for each half bar of four bars from [bar] on, or just which they are. */
    fun under(bar: Int): Under {
        if (steps.isEmpty()) return Under(on = List(HALF_BARS) { standOf(chordAt(bar * 4.0 + it * 2), key) })
        val over = ArrayList<ChordStep>()
        for (beat in 0 until FEELING_BEATS) {
            val step = steps[stepOnBeat(bar * 4.0 + beat, steps, loopBars)]
            val last = over.lastOrNull()
            if (last != null && last.up == step.up && last.quality == step.quality) over[over.lastIndex] = last.copy(beats = last.beats + 1) else over += step.copy(beats = 1)
        }
        return Under(over = over, minor = key.minor)
    }

    /** What he hears now is what comes back over the chord he plays it on, whichever round that was in. */
    fun refit(note: GrooveNote, playedAt: Double, homeAt: Double): GrooveNote =
        if (steps.isEmpty()) moved(note, standOf(on(playedAt), key), on(homeAt)) else moved(note, on(playedAt), key, on(homeAt))

    /** A note of [take], moved so that it fits the chord on [beat]. [under] is the chord it was played over, if the take does not know. */
    fun fitted(take: GrooveTake, note: GrooveNote, beat: Double, under: () -> Int): GrooveNote {
        val to = on(beat)
        val knows = take.on.size == HALF_BARS
        if (steps.isEmpty() && take.over.isEmpty()) return when {
            knows -> moved(note, take.on[halfBar(note.beat)], to)
            note.chord != null -> replaced(note, to)
            else -> moved(note, under(), to)
        }
        if (take.over.isNotEmpty()) {
            val was = key.copy(minor = take.overMinor)
            return moved(note, take.over[stepOnBeat(note.beat + LEAN, take.over, FEELING_BEATS / 4)].chordIn(was.shown), was, to)
        }
        if (!knows && note.chord != null) return replaced(note, to)
        return moved(note, chordOf(if (knows) take.on[halfBar(note.beat)] else under()), key, to)
    }

    /** The other way round from [standOf]. */
    private fun chordOf(stand: Int): Chord = pads.firstOrNull { standOf(it, key) == stand }
        ?: Chord((key.note(KeyPlace(stand % LOW)) - if (stand >= LOW) 1 else 0).mod(12), if (stand >= LOW) ChordQuality.MAJOR else own(stand, key.minor))

    /** Over chords that may leave the key: the third stays the third and the fifth the fifth. [was] is the key it was played in. */
    private fun moved(note: GrooveNote, from: Chord, was: JamKey, to: Chord): GrooveNote {
        val place = note.place ?: return note
        if (from == to && was == key) return note
        val pitch = was.note(place)
        val new = movedOver(pitch, from, was.shown, to, key.shown)
        val quality = note.chord ?: return note.copy(place = key.place(new))
        return note.copy(place = key.place(new).copy(octave = 0), chord = chordOver(Chord(pitch.mod(12), quality), from, to, new, key.shown))
    }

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
        chord = if (note.chord?.isRich == true) to.quality else to.quality.with(note.chord?.let(::flavorOf)),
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
            else -> null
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
                        follow.fitted(take, note, beat) { standUnder(note.beat) }.copy(beat = beat)
                    }
                },
            )
        },
        (0 until long / bars).flatMap { round -> beatsInThrees.map { it + round * bars * 4 } },
    )
}
