package com.emilioeh.tomo.midi

/** Names the chord made by some held notes. Works from the notes alone, so it is the same on every firmware. */
object ChordNamer {
    /** Null for fewer than three different notes, or when they make no chord people have a short name for. */
    fun name(notes: Collection<Int>): String? {
        val bass = notes.minOrNull() ?: return null
        val held = notes.fold(0) { set, note -> set or (1 shl note.mod(12)) }
        if (Integer.bitCount(held) < 3) return null
        // From the lowest note up, so that notes with two names (Csus2 is also Gsus4) go by the bass.
        for (step in 0 until 12) {
            val root = (bass + step).mod(12)
            val shape = SHAPES[rotate(held, root)] ?: continue
            return ROOTS[root] + shape
        }
        return null
    }

    /** The same notes, counted from [root]. */
    private fun rotate(held: Int, root: Int): Int = ((held shr root) or (held shl (12 - root))) and 0xFFF

    private fun shape(vararg steps: Int): Int = steps.fold(0) { set, step -> set or (1 shl step) }

    private val SHAPES: Map<Int, String> = mapOf(
        shape(0, 4, 7) to "",
        shape(0, 3, 7) to "m",
        shape(0, 4, 7, 10) to "7",
        shape(0, 4, 10) to "7",
        shape(0, 3, 7, 10) to "m7",
        shape(0, 4, 7, 11) to "maj7",
        shape(0, 3, 6) to "dim",
        shape(0, 3, 6, 9) to "dim7",
        shape(0, 3, 6, 10) to "m7b5",
        shape(0, 4, 8) to "aug",
        shape(0, 5, 7) to "sus4",
        shape(0, 2, 7) to "sus2",
    )

    /** The same spelling as the Play page. */
    private val ROOTS = listOf("C", "Db", "D", "Eb", "E", "F", "F#", "G", "Ab", "A", "Bb", "B")
}
