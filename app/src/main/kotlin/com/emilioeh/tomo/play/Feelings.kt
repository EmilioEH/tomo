package com.emilioeh.tomo.play

import com.emilioeh.tomo.contracts.Chord
import com.emilioeh.tomo.contracts.ChordQuality
import com.emilioeh.tomo.contracts.ChordStep

/** Which shelf of the Progression sheet it is on, and what the ones there have in common. */
enum class Mood(val word: String, val jazz: Boolean) {
    CROOKED("Crooked", true), SUNLIT("Sunlit", true), COOL("Cool", true), WARM("Warm", false)
}

/** Four bars of chords that may leave the key, by how they feel. All of them are Tomo's own. */
class Feeling(val mood: Mood, val name: String, val line: String, written: String) {
    /** `C6/9:4` is the sixth-ninth chord on the key's own note, for four beats. */
    val steps: List<ChordStep> = written.split(" ").map { one ->
        val (chord, beats) = one.split(":")
        val root = if (chord.getOrNull(1) == 'b') chord.take(2) else chord.take(1)
        ChordStep(ROOTS.indexOf(root), NAMES.getValue(chord.removePrefix(root)), beats.toInt())
    }
}

private val ROOTS = listOf("C", "Db", "D", "Eb", "E", "F", "Gb", "G", "Ab", "A", "Bb", "B")
private val NAMES = ChordQuality.entries.filter { it.isRich }.associateBy { it.written }

/** So long is each of them, in beats, and so many chords can lie on the pads. */
const val FEELING_BEATS = 16
const val MOST_STEPS = 8

fun feelingsOf(scale: Scale): List<Feeling> = if (scale == Scale.MINOR) MINOR_FEELINGS else MAJOR_FEELINGS

fun feelingOf(steps: List<ChordStep>): Feeling? = (MAJOR_FEELINGS + MINOR_FEELINGS).firstOrNull { it.steps == steps }

/** Its partner after a change from major to minor, and the first one again on the way back. One of his own only moves with the key. */
fun List<ChordStep>.inScale(scale: Scale, from: Scale): List<ChordStep> =
    feelingsOf(from).indexOfFirst { it.steps == this }.let { if (it < 0) this else feelingsOf(scale)[it].steps }

/** From a file, so anything can be in it. What makes no sense is no progression. */
fun List<ChordStep>.sane(most: Int = MOST_STEPS): List<ChordStep> =
    takeIf { it.size in 1..most && it.all { step -> step.up in 0..11 && step.beats in 1..FEELING_BEATS } && it.sumOf { step -> step.beats } == FEELING_BEATS }.orEmpty()

fun ChordStep.chordIn(key: Key): Chord = Chord((key.root + up) % 12, quality)

/** The eight pads for it: its own chords in their order, each only once, and then others that go well with them. */
fun padsFor(steps: List<ChordStep>, key: Key): List<Chord> {
    val own = steps.map { it.chordIn(key) }.distinct()
    val more = richChordsOf(key).filter { one -> own.none { it.root == one.root } }
    return (own + more).take(MOST_STEPS)
}

/** The ones that may leave the key, written as if it was C major. */
private val MAJOR_FEELINGS = listOf(
    Feeling(Mood.CROOKED, "Crooked stairs", "Walks down in half steps and trips on purpose", "C6/9:4 F7#11:4 Eb13:2 D13:2 Db7#11:2 G7#5:2"),
    Feeling(Mood.CROOKED, "Tipsy", "Leans the wrong way, then lands on its feet", "Dm9:2 G7#5:2 Ebm9:2 Ab7#11:2 Dm9:2 Db7#11:2 C6/9:4"),
    Feeling(Mood.CROOKED, "Stubborn", "Pushes up a half step and falls right back", "C13:2 Db13:2 C13:2 B13:2 F7#11:4 G7#5:2 Db7#11:2"),
    Feeling(Mood.CROOKED, "Sly grin", "Starts sweet, ends with a raised brow", "C6/9:4 Em7b5:2 A7alt:2 D7#11:2 Ab7#11:2 G7#5:4"),
    Feeling(Mood.SUNLIT, "Seaside", "Bright and wide open, sun on water", "Cmaj7#11:4 Bbmaj7#11:4 Am9:2 Abmaj7#11:2 G9sus:4"),
    Feeling(Mood.SUNLIT, "Paper kite", "A bit of Spain, then up in the air", "Fmaj7#11:2 E7b9:2 Am9:4 Bbmaj7#11:4 Dm11:2 G13:2"),
    Feeling(Mood.SUNLIT, "Quick feet", "Turns every two beats and lands light", "Cmaj9:2 Ebmaj9:2 Dm9:2 Dbmaj7#11:2 Cmaj9:2 A7alt:2 Dm9:2 G13:2"),
    Feeling(Mood.SUNLIT, "High sky", "Floats down slowly from far above", "Am11:4 Fmaj7#11:4 Dbmaj7#11:4 Cmaj9:4"),
    Feeling(Mood.COOL, "Slow tide", "Hangs in the air and never quite lands", "C9sus:4 Ab9sus:4 Bb9sus:4 Ebmaj9:2 G9sus:2"),
    Feeling(Mood.COOL, "Street lamp", "An easy groove that slips into the dark", "Dm9:2 G13:2 Dm9:2 G13:2 Fm9:2 Bb13:2 Ebmaj9:2 A7alt:2"),
    Feeling(Mood.COOL, "Rain on glass", "Drifts from color to color", "Em11:4 Gm11:4 Bbmaj7#11:4 G9sus:4"),
    Feeling(Mood.COOL, "Night bus", "Funky and warm, with one turn into the dark", "C9:4 F13:4 Ebm11:2 Ab13:2 Dm11:2 G7alt:2"),
    Feeling(Mood.WARM, "Velvet", "Soft and close, for late singing", "Fmaj9:4 Em9:4 Dm9:2 E7#5:2 Am9:2 D13:2"),
    Feeling(Mood.WARM, "Warm sand", "A slow sway, barefoot", "C6/9:4 Dbdim7:4 Dm9:4 G13:2 G7b9:2"),
    Feeling(Mood.WARM, "Sunday coat", "Stands up tall, like a small choir", "Cmaj9:2 E7#5:2 F6/9:2 Gbdim7:2 Cmaj9:2 A7b9:2 D9:2 G9sus:2"),
    Feeling(Mood.WARM, "Stargazer", "Looks up, and the roof opens", "Cmaj9:4 Abmaj9:4 Fm6/9:4 Cmaj9:2 G9sus:2"),
)

/** And in C minor. Each is the partner of the one at the same place above. */
private val MINOR_FEELINGS = listOf(
    Feeling(Mood.CROOKED, "Creaky floor", "Creeps down in half steps", "Cm6/9:4 Ab7#11:4 G7#5:2 Gb7#11:2 F13:2 G7alt:2"),
    Feeling(Mood.CROOKED, "Sideways", "Steps aside, comes back, slides home", "Dm7b5:2 G7#5:2 Ebm9:2 Ab13:2 Dm7b5:2 Db7#11:2 Cm6/9:4"),
    Feeling(Mood.CROOKED, "Grumpy", "Two chords that rub and will not make up", "Cm6/9:2 Db7#11:2 Cm6/9:2 B7#5:2 F13:4 Ab7#11:2 G7#5:2"),
    Feeling(Mood.CROOKED, "Raised eyebrow", "Asks a question and never answers it", "Cm6/9:4 Am7b5:2 Ab7#11:2 Gm9:2 C7#5:2 F13:2 Db7#11:2"),
    Feeling(Mood.SUNLIT, "White walls", "Bright walls, dark doorway, a bit of Spain", "Cm11:4 Abmaj7#11:4 Dbmaj7#11:4 G7b9:4"),
    Feeling(Mood.SUNLIT, "Castle gate", "Marches down to a proud last chord", "Cm9:4 Bb13:4 Abmaj7#11:4 G7b9:4"),
    Feeling(Mood.SUNLIT, "Twirl", "Spins every two beats and never gets dizzy", "Cm9:2 Ebmaj9:2 Dbmaj7#11:2 C7b9:2 Fm9:2 Bb13:2 Abmaj7#11:2 G7b9:2"),
    Feeling(Mood.SUNLIT, "Hot night", "Pure Spain: one half step up and back", "C7b9:4 Dbmaj7#11:4 Bbm9:4 Dbmaj7#11:2 C7b9:2"),
    Feeling(Mood.COOL, "Deep water", "Dark and slow, with room to float", "Cm11:4 Ab9sus:4 Dbmaj9:4 Bb9sus:2 G7alt:2"),
    Feeling(Mood.COOL, "Strut", "A funk groove to stay on all night", "Cm9:4 F13:4 Cm9:4 Ebm9:2 Ab13:2"),
    Feeling(Mood.COOL, "Neon", "Cool lights that change color one by one", "Fm9:4 Abm11:4 Ebmaj9:4 Dm7b5:2 G7alt:2"),
    Feeling(Mood.COOL, "Smoke", "Hardly moves, and says a lot", "Cm11:4 Dbmaj7#11:2 Cm11:2 Bbm11:4 Ab13:2 G7alt:2"),
    Feeling(Mood.WARM, "Candlelight", "Quiet and a little sad", "Cm9:4 Abmaj9:4 Fm9:4 Dm7b5:2 G7alt:2"),
    Feeling(Mood.WARM, "Old letter", "Remembers, sighs, remembers", "Cm6/9:4 Gm9:2 C7b9:2 Fm9:4 Dm7b5:2 G7b9:2"),
    Feeling(Mood.WARM, "Gold dust", "Climbs out of the dark into light", "Abmaj9:4 Bb13:4 Cm9:4 Ebmaj9:2 Edim7:2"),
    Feeling(Mood.WARM, "Moon garden", "Strange and pretty", "Cm9:4 Abm6/9:4 Ebmaj9:4 Dbmaj9:2 G7alt:2"),
)
