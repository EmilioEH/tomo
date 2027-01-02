package com.emilioeh.tomo.live

import com.emilioeh.tomo.ui.Layout
import com.emilioeh.tomo.ui.being.Spot
import kotlin.math.ceil

/** One place on the stage, in dp: its middle, and how much room it has. */
class Place(val x: Float, val y: Float, val wide: Float, val high: Float)

/**
 * Where everything lies while Live is up, in dp from the corner that Android leaves free. All of the screen is its own, also where the tabs are. Nothing is ever scrolled: eight
 * [places] fit around Tomo in every way that the phone can be held.
 */
class LivePlan(val layout: Layout, val across: Float, val down: Float, /** The tracks, and the plus after them. */ val places: Int, /** His song has more than one part to go to. */ val parts: Boolean) {
    private val open = layout == Layout.UNFOLDED
    private val low = layout == Layout.COVER_SIDEWAYS

    /** The first row: the cross, where he is, and how far the song is. */
    val top = if (open) 58f else if (low) 52f else 50f
    val nameFrom = if (open) 78f else 60f
    /** One row of buttons, or two of them. */
    val footHigh = if (open) 64f + 6 else if (low || !parts) 54f + 3 else 48f + 4 + 54 + 2

    private val aside = if (open) 8f else if (low) 8f else 3f
    val from = top
    val until = down - footHigh - if (low) 2f else 6f
    private val cellWide = (across - 2 * aside) / 3
    private val cellHigh = (until - from) / 3
    private val middleX = across / 2

    /** They go on as one reads, and Tomo has the place in the middle. */
    fun place(i: Int): Place {
        val at = if (i < 4) i else i + 1
        return Place(middleX + (at % 3 - 1) * cellWide, from + cellHigh * (at / 3 + .5f), cellWide, cellHigh)
    }

    /** How big a pad is, with a little air to the next. */
    val padWide get() = cellWide - AIR
    val padHigh get() = cellHigh - AIR

    /** Tomo in the middle of them. It grows with [share], which is how much of the band is in. */
    fun tomo(share: Float) = Spot(middleX, from + cellHigh * 1.5f, minOf(cellWide, cellHigh) * (.64f + .26f * share.coerceIn(0f, 1f)))

    private companion object { const val AIR = 7f }
}
