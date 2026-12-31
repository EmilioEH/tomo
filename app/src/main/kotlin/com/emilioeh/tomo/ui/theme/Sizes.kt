package com.emilioeh.tomo.ui.theme

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

/**
 * How big everything looks that is not the music itself. There is one set for the open screen and one for the closed one,
 * and no page has its own. What he plays and moves takes the room that is left.
 *
 * Closed, buttons look smaller than they are to the touch: that is never under [TOUCH]. Words get smaller too, but the
 * phone's own text size still counts on top, and the smallest ones stay.
 */
class Sizes private constructor(private val closed: Boolean) {
    /** What stays empty above and below a button inside its touch area. It is also the gap between two rows of them. */
    val air: Dp = if (closed) 4.dp else 0.dp

    /** Between two rows of buttons. */
    val gap: Dp = if (closed) 0.dp else 8.dp

    /** How fat a standing slider is. */
    val slider: Dp = if (closed) 34.dp else 42.dp

    fun words(size: TextUnit): TextUnit = if (!closed || size.value <= SMALLEST) size else (size.value * .86f).coerceAtLeast(SMALLEST).roundToInt().sp

    /** For a button that is there to be big, or a picture on one. */
    fun tall(height: Dp): Dp = if (closed) (height * .75f).coerceAtLeast(TOUCH) else height
    fun glyph(size: Dp): Dp = if (closed) size * .86f else size

    companion object {
        val TOUCH = 48.dp
        private const val SMALLEST = 12f
        val OPEN = Sizes(closed = false)
        val CLOSED = Sizes(closed = true)
    }
}

/** Kid Lock and the page that records a sound have big ones everywhere. */
val LocalSizes = staticCompositionLocalOf { Sizes.OPEN }

/**
 * For two lines in a button. With the phone's text at its biggest they are more than fits, and then both get a little
 * smaller instead of the lower one being cut off. [air] stays free above and below, [start] keeps them on the left.
 */
fun Modifier.fitsHeight(air: Dp = 0.dp, start: Boolean = false) = layout { measurable, constraints ->
    val inside = measurable.measure(constraints.copy(minHeight = 0, maxHeight = Constraints.Infinity))
    val room = if (constraints.hasBoundedHeight) (constraints.maxHeight - 2 * air.roundToPx()).coerceAtLeast(1) else inside.height
    val small = minOf(1f, room.toFloat() / inside.height.coerceAtLeast(1))
    val tall = inside.height.coerceAtMost(room)
    layout(inside.width, tall) {
        inside.placeWithLayer(0, 0) {
            scaleX = small
            scaleY = small
            transformOrigin = TransformOrigin(if (start) 0f else .5f, 0f)
        }
    }
}
