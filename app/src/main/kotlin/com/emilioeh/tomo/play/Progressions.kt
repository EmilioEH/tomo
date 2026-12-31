package com.emilioeh.tomo.play

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.remember
import com.emilioeh.tomo.contracts.Chord
import com.emilioeh.tomo.contracts.ChordStep
import com.emilioeh.tomo.groove.GrooveUi
import com.emilioeh.tomo.groove.chordsOf
import com.emilioeh.tomo.tape.TapePage
import com.emilioeh.tomo.tape.beatsIn
import kotlin.math.floor

/** Four chords that go round, by how they feel. Each is a place on the chord pads, so it moves along with the key. */
class Progression(val name: String, vararg pads: Int) { val pads: List<Int> = pads.toList() }

const val PROGRESSION_CHORDS = 4

// In C major and A minor the pads are F C G Bb over Dm Am Em G7.
private val MAJOR_ONES = listOf(
    Progression("Sunny", 1, 2, 5, 0),
    Progression("Golden oldie", 1, 5, 0, 2),
    Progression("Longing", 5, 0, 1, 2),
    Progression("Campfire", 1, 0, 1, 2),
    Progression("Climbing", 1, 4, 6, 0),
    Progression("Late night", 4, 7, 1, 5),
    Progression("Open road", 1, 3, 0, 1),
    Progression("Far away", 0, 2, 6, 5),
)
private val MINOR_ONES = listOf(
    Progression("Brooding", 5, 0, 1, 2),
    Progression("Marching", 5, 2, 0, 2),
    Progression("Moonlit", 5, 4, 5, 6),
    Progression("Heroic", 0, 2, 5, 5),
    Progression("Aching", 5, 4, 2, 1),
    Progression("Restless", 5, 6, 0, 4),
    Progression("Rainy", 5, 0, 4, 6),
    Progression("Hopeful", 1, 2, 5, 0),
)

fun progressionsOf(scale: Scale): List<Progression> = if (scale == Scale.MINOR) MINOR_ONES else MAJOR_ONES

/** What four pads in a row are called. Four of his own choosing are his. */
fun progressionName(pads: List<Int>, scale: Scale): String = progressionsOf(scale).firstOrNull { it.pads == pads }?.name ?: "Your own"

/** The same one of the eight after a change from major to minor. His own stays on its pads. */
fun List<Int>.movedTo(scale: Scale, from: Scale): List<Int> = progressionsOf(from).indexOfFirst { it.pads == this }.let { if (it < 0) this else progressionsOf(scale)[it].pads }

/** Which of the four it is on this beat of the jam. Each has a bar, and all of them always fit into a short loop. */
fun chordOnBeat(beat: Double, loopBars: Int): Int = floor(beat.coerceAtLeast(0.0) / minOf(4.0, loopBars * 4.0 / PROGRESSION_CHORDS)).toInt().mod(PROGRESSION_CHORDS)

/** Which of [steps] it is on this beat. In a jam shorter than they are they go by faster, so that all of them always fit. */
fun stepOnBeat(beat: Double, steps: List<ChordStep>, loopBars: Int): Int {
    var left = (beat.coerceAtLeast(0.0) / minOf(1.0, loopBars * 4.0 / FEELING_BEATS)).mod(FEELING_BEATS.toDouble())
    for ((i, step) in steps.withIndex()) {
        left -= step.beats
        if (left < 0) return i
    }
    return steps.lastIndex
}

/** The chords of the progression in the jam's key, whichever kind it is. */
val GrooveUi.progressionChords: List<Chord> get() = if (feeling.isNotEmpty()) feeling.map { it.chordIn(key) } else chordsOf(key).let { all -> progression.map(all::get) }

/** The pad for each of them. */
val GrooveUi.progressionPads: List<Int> get() = if (feeling.isNotEmpty()) progressionChords.map(padChords::indexOf) else progression

/** Which of them it is on this beat. */
fun GrooveUi.chordOn(beat: Double, loopBars: Int = this.loopBars): Int = if (feeling.isNotEmpty()) stepOnBeat(beat, feeling, loopBars) else chordOnBeat(beat, loopBars)

/** What the progression is called. */
val GrooveUi.progressionWord: String get() = if (feeling.isNotEmpty()) feelingOf(feeling)?.name ?: "Your own" else progressionName(progression, key.scale)

/** Which of them it is right now, as he hears it. With nothing playing it goes along with his fingers. -1 without any. */
@Composable
fun rememberChordNow(page: TapePage): State<Int> {
    val tape = page.tape.now
    val groove = page.groove
    return remember(tape.playing, tape.loopBars, tape.zeroBeat, tape.pulled, tape.braking, groove.progression, groove.feeling, groove.progressionAt) {
        derivedStateOf {
            if (!groove.hasChords) return@derivedStateOf -1
            val beat = tape.beatsIn(page.time.tape.doubleValue - page.model.lateBeats) ?: return@derivedStateOf groove.progressionAt
            groove.chordOn(beat, tape.loopBars)
        }
    }
}
