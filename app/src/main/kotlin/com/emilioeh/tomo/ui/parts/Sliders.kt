package com.emilioeh.tomo.ui.parts

import com.emilioeh.tomo.ui.theme.LocalSizes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.emilioeh.tomo.ui.theme.LocalGrain
import com.emilioeh.tomo.ui.theme.Tomo
import com.emilioeh.tomo.ui.theme.pick
import com.emilioeh.tomo.ui.theme.print

/** A string lying down: thin at the quiet end, fat at the loud end, with a pick to hold. */
@Composable
fun StringSlider(value: Float, onValue: (Float) -> Unit, spoken: String, modifier: Modifier = Modifier, color: Color = Tomo.Chosen, fat: Dp = 18.dp) {
    val grain = LocalGrain.current
    val shape = remember { Path() }
    val thumb = remember { Path() }
    // A Spacer would be flat here, and no finger would find it.
    Box(
        modifier.heightIn(min = 48.dp).slides(value, onValue, spoken) { at, size, inset -> (at.x - inset) / (size.width - 2 * inset) }.drawBehind {
            val r = fat.toPx() * .92f
            val long = size.width - 2 * r
            val y = size.height / 2
            drawPath(lying(shape, r, y, long, 1f, fat.toPx(), 2.5.dp.toPx()), Tomo.Control)
            if (value > .01f) print(lying(shape, r, y, long, value, fat.toPx(), 2.5.dp.toPx()), color, grain)
            drawPath(pick(r + long * value, y, r, 90f, thumb), Tomo.Text)
        },
    )
}

/** The same string standing up. */
@Composable
fun TallSlider(value: Float, onValue: (Float) -> Unit, spoken: String, modifier: Modifier = Modifier, color: Color = Tomo.Chosen, fat: Dp = LocalSizes.current.slider, onUp: () -> Unit = {}) {
    val grain = LocalGrain.current
    val shape = remember { Path() }
    val thumb = remember { Path() }
    Box(
        modifier.widthIn(min = 48.dp).slides(value, onValue, spoken, across = false, onUp) { at, size, inset -> 1 - (at.y - inset) / (size.height - 2 * inset) }.drawBehind {
            val r = fat.toPx() * .44f
            val tall = size.height - 2 * r
            val x = size.width / 2
            drawPath(standing(shape, x, r, tall, 1f, fat.toPx(), 3.dp.toPx()), Tomo.Control)
            if (value > .01f) print(standing(shape, x, r, tall, value, fat.toPx(), 3.dp.toPx()), color, grain)
            drawPath(pick(x, r + tall * (1 - value), r, 0f, thumb), Tomo.Text)
        },
    )
}

/** The thumb goes where the finger is, and a screen reader can set it too. */
private fun Modifier.slides(value: Float, onValue: (Float) -> Unit, spoken: String, across: Boolean = true, onUp: () -> Unit = {}, place: (Offset, androidx.compose.ui.unit.IntSize, Float) -> Float): Modifier =
    fingers(
        onTouch = { _, at, size ->
            val inset = (if (across) size.height else size.width) * .3f
            onValue(place(at, size, inset).coerceIn(0f, 1f))
        },
        onUp = { onUp() },
    ).semantics {
        contentDescription = spoken
        progressBarRangeInfo = ProgressBarRangeInfo(value, 0f..1f)
        setProgress { onValue(it.coerceIn(0f, 1f)); onUp(); true }
    }

private fun lying(into: Path, x: Float, y: Float, w: Float, v: Float, h: Float, a: Float): Path = into.apply {
    val e = x + w * v
    val b = a + (h / 2 - a) * v
    reset()
    moveTo(x, y - a)
    cubicTo(x + w * v * .4f, y - a, x + w * v * .7f, y - b, e, y - b)
    arcTo(Rect(e - b, y - b, e + b, y + b), -90f, 180f, false)
    cubicTo(x + w * v * .7f, y + b, x + w * v * .4f, y + a, x, y + a)
    arcTo(Rect(x - a, y - a, x + a, y + a), 90f, 180f, false)
    close()
}

private fun standing(into: Path, x: Float, y: Float, h: Float, v: Float, w: Float, a: Float): Path = into.apply {
    val b = a + (w / 2 - a) * v
    val top = y + h - h * v
    val foot = y + h
    reset()
    moveTo(x - a, foot)
    cubicTo(x - a, foot - h * v * .4f, x - b, foot - h * v * .6f, x - b, top)
    arcTo(Rect(x - b, top - b, x + b, top + b), 180f, 180f, false)
    cubicTo(x + b, foot - h * v * .6f, x + a, foot - h * v * .4f, x + a, foot)
    arcTo(Rect(x - a, foot - a, x + a, foot + a), 0f, 180f, false)
    close()
}
