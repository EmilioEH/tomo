package com.emilioeh.tomo.live

import com.emilioeh.tomo.ui.Layout
import com.emilioeh.tomo.ui.being.Spot
import kotlin.math.ceil

/** One place on the stage, in dp: its middle, and how much room it has. */
class Place(val x: Float, val y: Float, val wide: Float, val high: Float)

/**
 * Where everything lies while Live is up, in dp from the corner that Android leaves free. Nothing is ever scrolled: eight
 * [places] fit around Tomo in every way that the phone can be held.
 */
class LivePlan(val layout: Layout, val across: Float, val down: Float, /** The tracks, and the plus after them. */ val places: Int) {
    private val open = layout == Layout.UNFOLDED
    private val low = layout == Layout.COVER_SIDEWAYS

    /** Everything under the tabs is Live's. */
    val top = if (open) 58f else if (low) 52f else 48f
    /** On its side the screen is low, so the way back stands beside the tabs, in the page's own place there. */
    val handleBeside = low
    val toolsFrom = if (low) 58f + (across - 64 - 10) / 2.05f + 10 else 0f
    val handleHigh = if (low) 0f else 44f
    /** One row of buttons, or two of them. */
    val footHigh = if (open) 64f + 6 else if (low) 54f + 3 else 48f + 4 + 54 + 2

    private val aside = if (open) 8f else if (low) 8f else 3f
    val from = top + handleHigh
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

    /** So far he pulls it down until all of it is gone. */
    val pull = ceil((until - from) * .5f)

    private companion object { const val AIR = 7f }
}
