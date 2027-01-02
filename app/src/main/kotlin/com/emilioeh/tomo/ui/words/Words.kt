package com.emilioeh.tomo.ui.words

import com.emilioeh.tomo.play.Scale
import kotlin.math.abs

// The small words beside the real ones: how a thing feels, or what it does.

fun mood(scale: Scale): String = if (scale == Scale.MINOR) "moody" else "sunny"

fun pace(bpm: Int): String = when {
    bpm < 70 -> "a sleepy pace"
    bpm < 100 -> "a stroll"
    bpm < 120 -> "a walking pace"
    bpm < 140 -> "a dancing pace"
    else -> "running"
}

/** Where a track stands, as short as it goes. */
fun side(pan: Float): String = ((pan - .5f) * 200).let { kotlin.math.round(it).toInt() }.let { if (it == 0) "Center" else "${if (it < 0) "L" else "R"} ${abs(it)}" }
