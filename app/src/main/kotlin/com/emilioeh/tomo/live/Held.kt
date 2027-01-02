package com.emilioeh.tomo.live

import kotlin.math.abs
import kotlin.math.sign

/** How fast a roll is, by its real name. */
enum class Roll(val word: String, /** From one hit to the next. */ val beats: Float) { EIGHTH("1/8", .5f), SIXTEENTH("1/16", .25f), THIRTY_SECOND("1/32", .125f) }

/**
 * Keeps a hold to one thing. The first way that his finger clearly goes, across or up and down, is the only one that counts until
 * he lets go, so that one never disturbs the other.
 */
class OneWay {
    /** Null until he has shown which. */
    var across: Boolean? = null
        private set

    /** [x] and [y] are how far he is from where he rested, in any measure, and [clear] is how much of that shows what he means. */
    fun of(x: Float, y: Float, clear: Float): Pair<Float, Float> {
        if (across == null && maxOf(abs(x), abs(y)) > clear) across = abs(x) >= abs(y)
        return when (across) { null -> 0f to 0f; true -> x to 0f; false -> 0f to y }
    }
}

/**
 * What a held pad does now. This is the one place that says which way does what, and how much: sideways is the filter, up and
 * down the pitch, and up on drums a roll that gets faster the higher his finger is.
 */
class HeldNow(/** -1 is muffled, 1 is thin. */ val filter: Float, /** In half steps. */ val bend: Float, val roll: Roll?) {
    companion object {
        val REST = HeldNow(0f, 0f, null)

        /** As far as the wheel of a keyboard goes: two half steps each way. */
        const val MOST_BEND = 2f

        /** So far from where it rested, in parts of the whole way, a finger that only rests does nothing. */
        private const val STILL = .12f

        /** The whole way in dp, where the screen has room for it. */
        const val WAY = 104f

        fun of(kind: LiveModel.Hold, across: Float, up: Float): HeldNow {
            val filter = past(across)
            if (kind == LiveModel.Hold.BEND) return HeldNow(filter, past(up) * MOST_BEND, null)
            val much = past(up)
            return HeldNow(filter, 0f, if (much <= 0) null else Roll.entries[(much * Roll.entries.size).toInt().coerceAtMost(Roll.entries.size - 1)])
        }

        private fun past(way: Float): Float = if (abs(way) <= STILL) 0f else ((abs(way) - STILL) / (1 - STILL)).coerceAtMost(1f) * sign(way)
    }
}
