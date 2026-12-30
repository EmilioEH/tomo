package com.emilioeh.tomo.audio.check

import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/** How far off the beat he played, or [trimMs] null when there was too little to go by. */
data class TapAlongResult(val trimMs: Int?, val usable: Int)

/**
 * He plays along with the click, and the middle of how late he was is what the phone did not know about its delay.
 * [barOneNanos] is when Tomo thinks a beat was heard, [notes] are the moments he played.
 */
fun tapAlong(notes: List<Long>, barOneNanos: Long, bpm: Double): TapAlongResult {
    val beat = 60e9 / bpm
    // One note for each beat, the nearest.
    val late = notes.groupBy { ((it - barOneNanos) / beat).roundToLong() }
        .map { (at, near) -> near.map { (it - barOneNanos - at * beat) / 1e6 }.minBy { abs(it) } }
    if (late.size < ENOUGH) return TapAlongResult(null, late.size)
    val middle = late.sorted()[late.size / 2]
    val usable = late.filter { abs(it - middle) <= WILD_MS }.sorted()
    if (usable.size < ENOUGH) return TapAlongResult(null, usable.size)
    return TapAlongResult(usable[usable.size / 2].roundToInt().coerceIn(-80, 80), usable.size)
}

private const val ENOUGH = 5
private const val WILD_MS = 45.0
