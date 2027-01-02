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
import com.emilioeh.tomo.ui.theme.mix
import com.emilioeh.tomo.ui.theme.LocalControl
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.CornerRadius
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

/** An amount standing up, for where many of them are side by side: a wide bar that is as full as it is much. It goes where the finger is. */
@Composable
fun TallSlider(value: Float, onValue: (Float) -> Unit, spoken: String, modifier: Modifier = Modifier, color: Color = Tomo.Chosen, onUp: () -> Unit = {}) {
    val grain = LocalGrain.current
    val now by rememberUpdatedState(value)
    val control = LocalControl.current
    Box(
        modifier.widthIn(min = 48.dp).slides(value, onValue, spoken, across = false, onUp) { at, size, inset -> 1 - (at.y - inset) / (size.height - 2 * inset) }.drawWithCache {
            val aside = 1.5.dp.toPx()
            val wide = size.width - 2 * aside
            val round = CornerRadius(minOf(16.dp.toPx(), wide * .3f))
            val shape = Path().apply { addRoundRect(RoundRect(aside, 0f, aside + wide, size.height, round)) }
            val full = Path()
            val line = 5.dp.toPx()
            val inset = line / 2 + 4.dp.toPx()
            val back = mix(control, Tomo.Line, .2f)
            onDrawBehind {
                val y = inset + (size.height - 2 * inset) * (1 - now.coerceIn(0f, 1f))
                drawPath(shape, back)
                full.rewind()
                full.addRect(Rect(aside, y, aside + wide, size.height))
                clipPath(shape) { print(full, color, grain) }
                bar(Tomo.Text, aside + wide * .17f, y - line / 2, wide * .66f, line, line / 2)
            }
        },
    )
}

/**
 * Where something stands between left, 0, and right, 1. It goes along with the finger from where it is, so a touch moves nothing,
 * and it likes to rest in the middle. A tap puts it back there.
 */
@Composable
fun SideSlider(value: Float, onValue: (Float) -> Unit, spoken: String, modifier: Modifier = Modifier, color: Color = Tomo.Chosen, enabled: Boolean = true, onUp: () -> Unit = {}) {
    val control = LocalControl.current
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
            val left = measurer.oneLine("L", words(13.sp, 700, Tomo.QuietText), size.width / 2)
            val right = measurer.oneLine("R", words(13.sp, 700, Tomo.QuietText), size.width / 2)
            val high = 28.dp.toPx()
            val top = (size.height - high) / 2
            val shape = Path().apply { addRoundRect(RoundRect(1.dp.toPx(), top, size.width - 1.dp.toPx(), top + high, CornerRadius(9.dp.toPx()))) }
            val line = 4.dp.toPx()
            val inset = line / 2 + 3.dp.toPx()
            val back = mix(control, Tomo.Line, .2f)
            onDrawBehind {
                val middle = size.width / 2
                val x = inset + (size.width - 2 * inset) * value
                drawPath(shape, back)
                if (abs(x - middle) > 1) clipPath(shape) { drawRect(color, Offset(minOf(x, middle), top), Size(abs(x - middle), high)) }
                else bar(Tomo.Line, middle - 1.dp.toPx(), top, 2.dp.toPx(), high, 1.dp.toPx())
                drawWord(left, 11.dp.toPx(), size.height / 2, if (off < 0) Tomo.Ink else Tomo.QuietText)
                drawWord(right, size.width - 11.dp.toPx(), size.height / 2, if (off > 0) Tomo.Ink else Tomo.QuietText)
                bar(Tomo.Text, x - line / 2, top + 3.dp.toPx(), line, high - 6.dp.toPx(), line / 2)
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
