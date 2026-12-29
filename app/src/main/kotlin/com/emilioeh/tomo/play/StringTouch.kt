package com.emilioeh.tomo.play

import kotlin.math.floor

/** Turns fingers sliding over the strings into plucks. A fast swipe can skip strings between two looks; this does not. */
class StringTouch(private val strings: Int) {
    private val on = mutableMapOf<Long, Int>()

    /** [x] is measured in strings from the left. Gives the strings that were just reached, in order. */
    fun at(finger: Long, x: Float): List<Int> {
        val here = floor(x).toInt().coerceIn(0, strings - 1)
        val before = on[finger]
        if (before == null) {
            on[finger] = here
            return listOf(here)
        }
        // A finger resting on the edge between two strings trembles, so it has to come a little way in.
        if (here == before || (x > before - EDGE && x < before + 1 + EDGE)) return emptyList()
        on[finger] = here
        return if (here > before) (before + 1..here).toList() else (before - 1 downTo here).toList()
    }

    fun up(finger: Long) {
        on -= finger
    }

    private companion object {
        const val EDGE = 0.12f
    }
}
