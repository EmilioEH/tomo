package com.emilioeh.tomo.audio.groove

import com.emilioeh.tomo.contracts.Chord
import com.emilioeh.tomo.contracts.ChordQuality
import kotlin.math.abs

/**
 * How a hand plays the jazz chords: the root below, and above it only what makes the chord what it is, the third and the
 * seventh with one or two colors. Everything at once within one octave would be mud. Each chord has two shapes, one that
 * starts from its third and one that starts from its seventh, and the one nearer to the middle is played. So going from
 * chord to chord the hand hardly moves. In half tones above the root.
 */
private fun shapes(quality: ChordQuality): List<IntArray>? = when (quality) {
    ChordQuality.MAJOR_SEVENTH -> listOf(intArrayOf(4, 7, 11), intArrayOf(11, 16, 19))
    ChordQuality.MAJOR_SEVENTH_NINTH -> listOf(intArrayOf(4, 7, 11, 14), intArrayOf(11, 14, 16, 19))
    ChordQuality.MAJOR_SHARP_ELEVENTH -> listOf(intArrayOf(4, 11, 14, 18), intArrayOf(11, 14, 16, 18))
    ChordQuality.SIXTH_NINTH -> listOf(intArrayOf(4, 7, 9, 14), intArrayOf(9, 14, 16, 19))
    ChordQuality.MINOR_SEVENTH_NINTH -> listOf(intArrayOf(3, 7, 10, 14), intArrayOf(10, 14, 15, 19))
    ChordQuality.MINOR_ELEVENTH -> listOf(intArrayOf(3, 5, 10, 14), intArrayOf(10, 14, 15, 17))
    ChordQuality.MINOR_SIXTH_NINTH -> listOf(intArrayOf(3, 7, 9, 14), intArrayOf(9, 14, 15, 19))
    ChordQuality.HALF_DIMINISHED -> listOf(intArrayOf(3, 6, 10, 12), intArrayOf(10, 12, 15, 18))
    ChordQuality.DIMINISHED -> listOf(intArrayOf(3, 6, 9, 12), intArrayOf(9, 12, 15, 18))
    ChordQuality.SEVENTH_NINTH -> listOf(intArrayOf(4, 7, 10, 14), intArrayOf(10, 14, 16, 19))
    ChordQuality.THIRTEENTH -> listOf(intArrayOf(4, 9, 10, 14), intArrayOf(10, 14, 16, 21))
    ChordQuality.SEVENTH_SUS -> listOf(intArrayOf(5, 7, 10, 14), intArrayOf(10, 14, 17, 19))
    ChordQuality.SEVENTH_SHARP_ELEVENTH -> listOf(intArrayOf(4, 10, 14, 18), intArrayOf(10, 16, 18, 21))
    ChordQuality.SEVENTH_SHARP_FIFTH -> listOf(intArrayOf(4, 8, 10, 14), intArrayOf(10, 14, 16, 20))
    ChordQuality.SEVENTH_FLAT_NINTH -> listOf(intArrayOf(4, 7, 10, 13), intArrayOf(10, 13, 16, 19))
    ChordQuality.ALTERED -> listOf(intArrayOf(4, 8, 10, 15), intArrayOf(10, 13, 16, 20))
    else -> null // those from before the jazz ones lie close together, see PreviewSynth and midiNotes
}

/** E2, where the lowest string of Tomo's harp is too. Roots go from here to D#3. */
internal const val LOWEST_ROOT = 40

/** Below this E3 two notes side by side are only a growl. */
private const val LOWEST_IN_HAND = 52
private const val MIDDLE = 64.0

/** Worked out once, because the audio thread asks for them. The first note is the root. */
private val HANDS: Array<Array<IntArray>?> = Array(ChordQuality.entries.size) { q ->
    shapes(ChordQuality.entries[q])?.let { shapes ->
        Array(12) { root ->
            val low = LOWEST_ROOT + (root - LOWEST_ROOT).mod(12)
            val hand = shapes.flatMap { shape -> listOf(0, 12).map { up -> IntArray(shape.size) { low + shape[it] + up } } }
                .filter { it.first() >= LOWEST_IN_HAND }.minBy { abs(it.average() - MIDDLE) }
            intArrayOf(low) + hand
        }
    }
}

/** The notes a hand plays, the root first, or null for a chord that is not one of the jazz ones. Not to be changed. */
internal val Chord.hand: IntArray? get() = HANDS[quality.ordinal]?.get(root.mod(12))

/** What an FM-1 can do without, the least missed first. */
private val SPARE = listOf(0, 7, 2, 9, 8)

/** The same with four notes at most, as every chord before had: with more, some of the FM-1's sounds cut off the end of the last chord. */
internal fun Chord.leanHand(): IntArray? {
    val hand = hand ?: return null
    if (hand.size <= MOST_FM1_NOTES) return hand.copyOf()
    val without = SPARE.firstNotNullOf { step -> (1 until hand.size).firstOrNull { (hand[it] - root).mod(12) == step } }
    return hand.filterIndexed { i, _ -> i != without }.toIntArray()
}

const val MOST_FM1_NOTES = 4
