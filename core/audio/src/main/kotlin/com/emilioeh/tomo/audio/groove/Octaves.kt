package com.emilioeh.tomo.audio.groove

import com.emilioeh.tomo.contracts.GroovePart
import kotlin.math.abs
import kotlin.math.sign

/**
 * How many octaves a whole track can go down and up, for a kind of part. Further than that its sounds have nothing good to
 * give: a bass would be too low to hear, and chords would be mud. Drums and his own sounds stay as they are.
 */
fun octavesOf(kind: GroovePart): IntRange = when (kind) {
    GroovePart.BASS, GroovePart.RHYTHM -> -1..2
    GroovePart.LEAD -> -2..2
    else -> 0..0
}

/** G0 and C8. Beyond them nobody hears a note as a note. */
private const val LOWEST = 19
private const val HIGHEST = 108

/**
 * What is heard of [note] on a track that lies [octaves] higher. One that would end up too high or too low to hear stays an
 * octave or two nearer, but never on the other side of where it was. The note itself is never changed, so the way back is exact.
 */
fun heardIn(octaves: Int, note: Int): Int {
    var by = octaves
    while (by > 0 && note + 12 * by > HIGHEST || by < 0 && note + 12 * by < LOWEST) by -= by.sign
    return note + 12 * by
}

/** The note that is heard as [heard] on such a track, for one that he played on the keys of the FM-1. */
fun writtenIn(octaves: Int, heard: Int): Int =
    (abs(octaves) downTo 0).map { heard - 12 * it * octaves.sign }.first { heardIn(octaves, it) == heard }
