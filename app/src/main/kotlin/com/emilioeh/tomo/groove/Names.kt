package com.emilioeh.tomo.groove

/** No name of a track or a sound is longer: there is not more room on a pad. */
const val LONGEST_NAME = 18

/** What he typed, on one line and never too long. An emoji is not cut in half. */
fun String.asName(): String = trim().replace(Regex("\\s+"), " ").shortened(LONGEST_NAME)

fun String.shortened(most: Int): String = if (length <= most) this else take(if (this[most - 1].isHighSurrogate()) most - 1 else most).trimEnd()

/**
 * A name for a copy of what is called [name] that none of [taken] has. "Kick" becomes "Kick 2" and then "Kick 3". "Mic 1" becomes
 * "Mic 1b", because "Mic 2" is another recording.
 */
fun nameOfCopy(name: String, taken: Collection<String?>): String {
    val base = COUNTED.matchEntire(name)?.groupValues?.get(1)?.takeIf { it in taken }
    val stem = base ?: LETTERED.matchEntire(name)?.groupValues?.get(1)?.takeIf { it in taken } ?: name
    val letters = base == null && stem.lastOrNull()?.isDigit() == true
    val ends = if (letters) ('b'..'z').map { "$it" } else (2..99).map { " $it" }
    return ends.map { stem.shortened(LONGEST_NAME - it.length) + it }.firstOrNull { it !in taken } ?: name
}

private val COUNTED = Regex("(.+) \\d+")
private val LETTERED = Regex("(.*\\d)[b-z]")
