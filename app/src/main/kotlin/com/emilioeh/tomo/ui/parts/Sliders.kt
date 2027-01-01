package com.emilioeh.tomo.ui.parts

import com.emilioeh.tomo.ui.theme.LocalSizes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.emilioeh.tomo.ui.theme.LocalGrain
import com.emilioeh.tomo.ui.theme.Side
import com.emilioeh.tomo.ui.theme.Tomo
import com.emilioeh.tomo.ui.theme.bar
import com.emilioeh.tomo.ui.theme.drawWord
import com.emilioeh.tomo.ui.theme.oneLine
import com.emilioeh.tomo.ui.theme.pebble
import com.emilioeh.tomo.ui.theme.pick
import com.emilioeh.tomo.ui.theme.print
import com.emilioeh.tomo.ui.theme.words
import kotlin.math.abs
import kotlin.math.roundToInt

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

/**
 * Where something stands between left, 0, and right, 1. It goes along with the finger from where it is, so a touch moves nothing,
 * and it likes to rest in the middle. A tap puts it back there. [named] is for where there is room for whole words.
 */
@Composable
fun SideSlider(value: Float, onValue: (Float) -> Unit, spoken: String, modifier: Modifier = Modifier, color: Color = Tomo.Chosen, named: Boolean = false, enabled: Boolean = true, onUp: () -> Unit = {}) {
    val grain = LocalGrain.current
    val measurer = rememberTextMeasurer()
    val now by rememberUpdatedState(value)
    val from = remember { FloatArray(3) } // where the finger came down, where the slider was then, and whether it is a drag by now
    val fingers = remember { LongArray(1) { NOBODY } }
    val off = value - .5f
    val feels = if (!enabled) Modifier else Modifier.fingers(
        onTouch = { finger, at, size ->
            if (fingers[0] == NOBODY) { fingers[0] = finger; from[0] = at.x; from[1] = now; from[2] = 0f }
            if (fingers[0] == finger) {
                val slop = size.height * .14f
                val far = at.x - from[0]
                if (from[2] == 0f && abs(far) > slop) { from[2] = 1f; from[0] += if (far > 0) slop else -slop }
                if (from[2] != 0f) onValue((from[1] + (at.x - from[0]) / maxOf(size.width * .8f, size.height * 2.4f)).coerceIn(0f, 1f).let { if (abs(it - .5f) < .04f) .5f else it })
            }
        },
        onUp = { finger ->
            if (fingers[0] == finger) {
                fingers[0] = NOBODY
                if (from[2] == 0f) onValue(.5f)
                onUp()
            }
        },
    )
    Box(
        modifier.heightIn(min = 48.dp).then(feels).semantics {
            contentDescription = spoken
            stateDescription = sideInWords(value)
            progressBarRangeInfo = ProgressBarRangeInfo(value, 0f..1f)
            if (enabled) {
                setProgress { onValue(it.coerceIn(0f, 1f)); onUp(); true }
                onClick("Put it in the middle") { onValue(.5f); onUp(); true }
            }
        }.drawWithCache {
            val left = measurer.oneLine(if (named) "Left" else "L", words(if (named) 15.sp else 13.sp, 700, Tomo.QuietText), size.width / 2)
            val right = measurer.oneLine(if (named) "Right" else "R", words(if (named) 15.sp else 13.sp, 700, Tomo.QuietText), size.width / 2)
            val r = 8.dp.toPx()
            val air = 6.dp.toPx()
            // With little room the words stand under the line, and otherwise at its ends.
            val side = if (named) maxOf(left.size.width, right.size.width) + 2 * air else 0f
            val start = side + r
            val long = size.width - 2 * start
            val y = if (named) size.height / 2 else size.height * .34f
            val wordsAt = if (named) y else size.height * .76f
            val thin = 5.dp.toPx()
            onDrawBehind {
                bar(Tomo.Control, start, y - thin / 2, long, thin, thin / 2)
                val middle = size.width / 2
                val x = start + long * value
                bar(if (off == 0f) Tomo.QuietText else Tomo.Line, middle - 1.dp.toPx(), y - r, 2.dp.toPx(), 2 * r, 1.dp.toPx())
                if (abs(x - middle) > 1) bar(color, minOf(x, middle), y - thin / 2, abs(x - middle), thin, thin / 2)
                print(pebble(Side.LEFT, 2f, x, y, 2 * r, 2 * r), if (off == 0f) Tomo.Text else color, grain)
                drawWord(left, if (named) side / 2 else left.size.width / 2 + air / 2, wordsAt, if (off < 0) Tomo.Text else Tomo.QuietText)
                drawWord(right, size.width - if (named) side / 2 else right.size.width / 2 + air / 2, wordsAt, if (off > 0) Tomo.Text else Tomo.QuietText)
            }
        },
    )
}

private const val NOBODY = Long.MIN_VALUE

fun sideInWords(value: Float): String = ((value - .5f) * 200).roundToInt().let { if (it == 0) "In the middle" else "${abs(it)} percent to the ${if (it < 0) "left" else "right"}" }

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
