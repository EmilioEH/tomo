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
class LivePlan(val layout: Layout, across: Float, down: Float, /** The tracks, and the plus after them. */ val places: Int) {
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

    private val aside = if (open) 40f else if (low) 16f else 6f
    val from = top + handleHigh
    val until = down - footHigh - if (low) 2f else 6f
    private val cellWide = (across - 2 * aside) / 3
    private val cellHigh = (until - from) / 3
    private val middleX = across / 2

    /** From the top: how many lie over Tomo, and how many under. Two are always beside it. */
    private val over = if (places <= 4) 1 else if (places <= 6) 2 else 3
    private val under = (places - over - 2).coerceIn(0, 3)

    fun place(i: Int): Place {
        val (row, at, of) = when {
            i < over -> Triple(0, i, over)
            i < over + 2 -> Triple(1, if (i == over) 0 else 2, 3)
            else -> Triple(2, i - over - 2, under)
        }
        // Two of them stand a little further apart than three.
        val step = if (of == 2) cellWide * 1.22f else cellWide
        return Place(middleX + (at - (of - 1) / 2f) * step, from + cellHigh * (row + .5f), cellWide, cellHigh)
    }

    /** How big a shape is that is as loud as it can be. */
    val shapeWide get() = minOf(cellWide * .97f, cellHigh * 1.28f)
    val shapeHigh get() = minOf(cellHigh * .97f, cellWide * 1.06f)

    /** Tomo in the middle of them. It grows with [share], which is how much of the band is in. */
    fun tomo(share: Float) = Spot(middleX, from + cellHigh * 1.5f, minOf(cellWide, cellHigh) * (.8f + .34f * share.coerceIn(0f, 1f)))

    /** So far he pulls the row up until all of it is there. */
    val pull = ceil((until - from) * .5f)
}
