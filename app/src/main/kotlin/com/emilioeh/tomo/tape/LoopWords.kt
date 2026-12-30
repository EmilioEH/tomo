package com.emilioeh.tomo.tape

import com.emilioeh.tomo.audio.tape.LoopSnapshot
import com.emilioeh.tomo.audio.tape.LoopState
import kotlin.math.ceil

/** The state in one word, and whatever goes under it. */
fun LoopSnapshot.word(): String = when (state) {
    LoopState.EMPTY -> "Empty"
    LoopState.WAITING -> if (firstSeconds != null) "Waits for you" else "Get ready"
    LoopState.RECORDING -> if (overdub) "Adding a layer" else "Recording"
    LoopState.PLAYING -> "Playing"
    LoopState.MUTED -> "Muted"
    LoopState.SAVING -> "Saving"
    LoopState.NO_ROOM -> "No room"
}

fun LoopSnapshot.under(name: String, beats: Double): String = when (state) {
    LoopState.RECORDING -> if (overdub || firstSeconds != null) name else {
        val bars = ((untilBeat - fromBeat) / 4).toInt().coerceAtLeast(1)
        "Bar ${((beats - fromBeat) / 4).toInt().coerceIn(0, bars - 1) + 1} of $bars"
    }
    LoopState.WAITING -> if (firstSeconds != null) "Waits for you" else {
        val left = fromBeat - beats
        if (left > 4) "Starts in ${ceil(left / 4).toInt()} bars" else "Starts on the one"
    }
    LoopState.PLAYING, LoopState.MUTED -> name
    LoopState.SAVING -> "One moment"
    LoopState.NO_ROOM -> "Erase a loop first"
    LoopState.EMPTY -> ""
}

private const val STRIPES = 15

/** Fifteen stripes from the engine's finer picture, with the loudest as tall as it may be. */
fun stripesOf(peaks: FloatArray): FloatArray {
    val most = peaks.max().coerceAtLeast(.02f)
    return FloatArray(STRIPES) { i ->
        val from = i * peaks.size / STRIPES
        val until = ((i + 1) * peaks.size / STRIPES).coerceAtLeast(from + 1)
        (from until until).maxOf { peaks[it] } / most
    }
}
