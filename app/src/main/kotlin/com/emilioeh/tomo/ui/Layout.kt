package com.emilioeh.tomo.ui

/** [COVER_SIDEWAYS] is the Cover Screen turned on its side: wide, but far too low for the Unfolded pages. */
enum class Layout { UNFOLDED, COVER, COVER_SIDEWAYS }

/**
 * Unfolded means 600 dp or more on both sides (docs/hardware/fold8-results.md). It goes by the window alone, so a fold
 * that is half open changes nothing.
 */
fun layoutFor(widthDp: Float, heightDp: Float): Layout = when {
    widthDp >= 600 && heightDp >= 600 -> Layout.UNFOLDED
    widthDp > heightDp -> Layout.COVER_SIDEWAYS
    else -> Layout.COVER
}
