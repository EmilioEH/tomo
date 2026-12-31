package com.emilioeh.tomo.play

import com.emilioeh.tomo.contracts.Chord
import com.emilioeh.tomo.contracts.ChordQuality
import com.emilioeh.tomo.contracts.ChordQuality.*
import com.emilioeh.tomo.contracts.JamKey

/** One of the jazz chords, which bring their own colors along. The others are plain ones, with or without a [Flavor]. */
val ChordQuality.isRich: Boolean get() = this > MINOR_SUS

/** It leans on to the next chord, like the G7 of C. */
private val ChordQuality.leans: Boolean
    get() = this in setOf(SEVENTH, SEVENTH_NINTH, THIRTEENTH, SEVENTH_SUS, SEVENTH_SHARP_ELEVENTH, SEVENTH_SHARP_FIFTH, SEVENTH_FLAT_NINTH, ALTERED)

/** A rich chord without its colors. */
private val ChordQuality.plain: ChordQuality get() = if (!isRich) this else if (minor) MINOR else if (leans) SEVENTH else MAJOR

/** What the flavor buttons make of a rich chord. It stays what it is, and a flavor that it has already changes nothing. */
internal fun ChordQuality.richWith(flavor: Flavor): ChordQuality = when {
    this == HALF_DIMINISHED || this == DIMINISHED -> if (flavor == Flavor.SUS) SEVENTH_SUS else if (flavor == Flavor.SIXTH) DIMINISHED else this
    flavor == Flavor.SUS -> if (leans || minor) SEVENTH_SUS else SUS
    flavor == Flavor.SIXTH -> if (minor) MINOR_SIXTH_NINTH else if (leans) THIRTEENTH else SIXTH_NINTH
    flavor == Flavor.SEVENTH -> if (minor) MINOR_SEVENTH else if (leans) SEVENTH else MAJOR_SEVENTH
    else -> if (minor) MINOR_SEVENTH_NINTH else if (leans) SEVENTH_NINTH else MAJOR_SEVENTH_NINTH
}

private const val KEY = -1

/** The seven notes that go with a chord: its root, third, fifth and seventh are the first, third, fifth and seventh of them. For [KEY] the key decides. */
private val ChordQuality.degrees: IntArray
    get() = when (this) {
        MAJOR -> intArrayOf(0, KEY, 4, KEY, 7, KEY, KEY)
        MINOR -> intArrayOf(0, KEY, 3, KEY, 7, KEY, KEY)
        SEVENTH -> intArrayOf(0, KEY, 4, KEY, 7, KEY, 10)
        MINOR_SEVENTH -> intArrayOf(0, KEY, 3, KEY, 7, KEY, 10)
        SIXTH -> intArrayOf(0, KEY, 4, KEY, 7, 9, KEY)
        MINOR_SIXTH -> intArrayOf(0, KEY, 3, KEY, 7, 9, KEY)
        NINTH -> intArrayOf(0, 2, 4, KEY, 7, KEY, KEY)
        MINOR_NINTH -> intArrayOf(0, 2, 3, KEY, 7, KEY, KEY)
        SUS, MINOR_SUS -> intArrayOf(0, KEY, KEY, 5, 7, KEY, KEY)
        MAJOR_SEVENTH -> intArrayOf(0, KEY, 4, KEY, 7, KEY, 11)
        MAJOR_SEVENTH_NINTH -> intArrayOf(0, 2, 4, KEY, 7, KEY, 11)
        MAJOR_SHARP_ELEVENTH -> intArrayOf(0, 2, 4, 6, 7, 9, 11)
        SIXTH_NINTH -> intArrayOf(0, 2, 4, KEY, 7, 9, 11)
        MINOR_SEVENTH_NINTH -> intArrayOf(0, 2, 3, 5, 7, KEY, 10)
        MINOR_ELEVENTH -> intArrayOf(0, 2, 3, 5, 7, KEY, 10)
        MINOR_SIXTH_NINTH -> intArrayOf(0, 2, 3, 5, 7, 9, KEY)
        HALF_DIMINISHED -> intArrayOf(0, KEY, 3, 5, 6, 8, 10)
        DIMINISHED -> intArrayOf(0, 2, 3, 5, 6, 8, 9)
        SEVENTH_NINTH -> intArrayOf(0, 2, 4, KEY, 7, 9, 10)
        THIRTEENTH -> intArrayOf(0, 2, 4, KEY, 7, 9, 10)
        // A third would rub against the fourth that hangs there, but the darker one lies well under it.
        SEVENTH_SUS -> intArrayOf(0, 2, 3, 5, 7, 9, 10)
        SEVENTH_SHARP_ELEVENTH -> intArrayOf(0, 2, 4, 6, 7, 9, 10)
        SEVENTH_SHARP_FIFTH -> intArrayOf(0, 2, 4, 6, 8, 9, 10)
        SEVENTH_FLAT_NINTH -> intArrayOf(0, 1, 4, 5, 7, 8, 10)
        ALTERED -> intArrayOf(0, 1, 4, 6, 8, 9, 10)
    }

/** The lower and the higher one that each of the seven can be, and which of them it is when the key has neither or both. */
private val LOWER = intArrayOf(0, 1, 3, 5, 6, 8, 10)
private val USUAL = intArrayOf(0, 2, 4, 5, 7, 9, 10)

/** In half tones above the root, always upwards. */
internal fun Chord.scaleIn(key: Key): IntArray {
    val fixed = quality.degrees
    return IntArray(7) { i ->
        if (fixed[i] != KEY) return@IntArray fixed[i]
        val low = root + LOWER[i] in key
        val high = root + LOWER[i] + 1 in key
        if (low == high) USUAL[i] else LOWER[i] + if (high) 1 else 0
    }
}

/**
 * The same note over another chord: the third of the one becomes the third of the other, the fifth the fifth, and what
 * lies in between goes along. All of it moves the shorter way, so there and back is the same note again.
 */
internal fun movedOver(note: Int, from: Chord, fromKey: Key, to: Chord, toKey: Key): Int {
    val old = from.scaleIn(fromKey)
    val new = to.scaleIn(toKey)
    val above = (note - from.root).mod(12)
    val place = old.indexOfLast { it <= above }
    // Notes between two of them stay between the same two, if there is room.
    val step = minOf(new[place] + above - old[place], (new.getOrNull(place + 1) ?: 12) - 1)
    val up = (to.root - from.root).mod(12)
    val way = if (up == 6 && to.root < from.root) -6 else if (up > 6) up - 12 else up
    return note - above + way + step
}

/** What a chord that he played over [from] becomes over [to]. [moved] is where its root is then. */
internal fun chordOver(played: Chord, from: Chord, to: Chord, moved: Int, key: Key): ChordQuality {
    val flavor = Flavor.entries.firstOrNull { from.quality.with(it) == played.quality && played.quality != from.quality }
    if (played.root == from.root) return when {
        flavor != null -> to.quality.with(flavor)
        played.quality == from.quality || played.quality.isRich -> to.quality
        else -> to.quality.plain
    }
    // Another chord than the one he was on: the one that the notes over the new chord make on that root.
    val scale = to.scaleIn(key)
    val place = scale.indexOf((moved - to.root).mod(12))
    if (place < 0) return played.quality
    fun above(steps: Int) = (scale[(place + steps) % 7] - scale[place]).mod(12)
    val dark = above(2) <= 3
    if (!played.quality.isRich) return if (dark) MINOR else MAJOR
    return when {
        dark && above(4) <= 6 -> if (above(6) <= 9) DIMINISHED else HALF_DIMINISHED
        dark -> MINOR_SEVENTH_NINTH
        above(4) >= 8 -> SEVENTH_SHARP_FIFTH
        above(6) == 11 -> MAJOR_SEVENTH_NINTH
        else -> if (above(4) == 6) SEVENTH_SHARP_ELEVENTH else SEVENTH_NINTH
    }
}

/** What stands on each step of the key when it is dressed for jazz. */
private val MAJOR_STEPS = listOf(MAJOR_SEVENTH_NINTH, MINOR_SEVENTH_NINTH, MINOR_SEVENTH_NINTH, MAJOR_SEVENTH_NINTH, THIRTEENTH, MINOR_SEVENTH_NINTH, HALF_DIMINISHED)
private val MINOR_STEPS = listOf(MINOR_SEVENTH_NINTH, HALF_DIMINISHED, MAJOR_SEVENTH_NINTH, MINOR_SEVENTH_NINTH, ALTERED, MAJOR_SEVENTH_NINTH, THIRTEENTH)

/** A rich chord that is the key's own on [step] becomes the new key's own, when he goes from major to minor or back. */
internal fun ChordQuality.inMode(step: Int, minor: Boolean): ChordQuality {
    if (step == 0 && this == if (minor) SIXTH_NINTH else MINOR_SIXTH_NINTH) return if (minor) MINOR_SIXTH_NINTH else SIXTH_NINTH
    return if (this == (if (minor) MAJOR_STEPS else MINOR_STEPS)[step]) (if (minor) MINOR_STEPS else MAJOR_STEPS)[step] else this
}

/** Chords that go well with any progression in this key, the most useful first: its own steps, and two from beside it that lead home. */
internal fun richChordsOf(key: Key): List<Chord> {
    val own = if (key.scale == Scale.MINOR) MINOR_STEPS else MAJOR_STEPS
    return listOf(0, 3, 4, 5, 1, 2, 6).map { Chord((key.root + key.scale.steps[it]) % 12, own[it]) } +
        Chord((key.root + 1) % 12, SEVENTH_SHARP_ELEVENTH) + Chord((key.root + 10) % 12, THIRTEENTH)
}
