package com.emilioeh.tomo.ui.parts

import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * How much of the beat is seen, from 0 to 1, at [beats] since bar 1. It grows softly towards each quarter note, is fullest right
 * on it and lets go. The first of a bar is a little stronger than the others, and fast music gets a smaller one, so that
 * it never flickers.
 */
fun pulseAt(beats: Double, bpm: Double): Float {
    val whole = floor(beats)
    val p = (beats - whole).toFloat()
    // Never quicker than a tenth of a second, whatever the tempo.
    val rise = (RISE_SECONDS * bpm / 60).toFloat().coerceIn(.1f, .4f)
    val going = strengthOf(whole) * (1 - soft(p / FALL))
    val coming = strengthOf(whole + 1) * soft((p - 1 + rise) / rise)
    return max(going, coming) * min(1.0, 110 / bpm).pow(1.4).toFloat()
}

private fun strengthOf(beat: Double) = if (beat.mod(4.0) < .5) 1f else .7f
private fun soft(p: Float) = p.coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }
private const val RISE_SECONDS = .1
private const val FALL = .72f

/** What the beat does to the Play button: how much it grows, and how much lighter it gets. */
internal const val PLAY_GROWS = .06f
internal const val PLAY_LIGHTS = .22f
