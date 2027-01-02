package com.emilioeh.tomo.ui.parts

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.emilioeh.tomo.tape.dim
import com.emilioeh.tomo.ui.theme.LocalSizes
import com.emilioeh.tomo.ui.theme.Tomo
import com.emilioeh.tomo.ui.theme.bar
import com.emilioeh.tomo.ui.theme.beforeBack
import com.emilioeh.tomo.ui.theme.drawWord
import com.emilioeh.tomo.ui.theme.mix
import com.emilioeh.tomo.ui.theme.oneLine
import com.emilioeh.tomo.ui.theme.words
import kotlin.math.abs
import kotlin.math.roundToInt

/** From 0 to 100, as it stands over a slider. */
fun inHundreds(value: Float): String = "${(value * 100).roundToInt()}"

/**
 * An amount that he sets, and the same one everywhere: a wide bar lying down, and over it its real name, in small words what that
 * does, and how much it is now. So his thumb never covers them. A tap on the bar sets it there, and a finger that slides takes it
 * along from where it is. Two taps put it back to [rest]. A finger that goes up or down is not meant for it, so what it lies in can slide.
 */
@Composable
fun WideSlider(
    name: String,
    word: String,
    value: Float,
    onValue: (Float) -> Unit,
    spoken: String,
    modifier: Modifier = Modifier,
    color: Color = Tomo.Gold,
    shown: String = inHundreds(value),
    /** Where it was before he did anything. */
    rest: Float = 0f,
    /** It is filled from its middle, for what goes two ways. */
    twoWays: Boolean = false,
    /** What stands at its ends, such as L and R. */
    ends: Pair<String, String>? = null,
    enabled: Boolean = true,
    onUp: () -> Unit = {},
) {
    val measurer = rememberTextMeasurer()
    val sizes = LocalSizes.current
    Box(
        modifier.heightIn(min = 48.dp)
            .beforeBack()
            .then(if (enabled) Modifier.goesAlong(value, { onValue(if (abs(it - rest) < CATCHES) rest else it) }, rest, onUp, ends = true, at = { placeOn(it) }) else Modifier)
            .semantics {
                contentDescription = spoken
                stateDescription = if (word.isEmpty()) shown else "$shown, $word"
                progressBarRangeInfo = ProgressBarRangeInfo(value, 0f..1f)
                if (enabled) {
                    setProgress { onValue(it.coerceIn(0f, 1f)); onUp(); true }
                    customActions = listOf(CustomAccessibilityAction("Put it back") { onValue(rest); onUp(); true })
                } else disabled()
            }
            .dim(!enabled)
            .drawWithCache {
                val aside = 3.dp.toPx()
                val number = measurer.oneLine(shown, words(sizes.words(17.sp), 800, Tomo.Gold), size.width * .4f)
                val room = size.width - number.size.width - 2 * aside - 10.dp.toPx()
                val title = measurer.oneLine(name, words(sizes.words(17.sp), 700), room)
                val left = room - title.size.width - 8.dp.toPx()
                val small = if (word.isEmpty() || left < 24.dp.toPx()) null else measurer.oneLine(word, words(sizes.words(15.sp), 500, Tomo.QuietText), left)
                val line = title.size.height.toFloat()
                // Big words of his phone take from the bar, but never all of it.
                val top = minOf(line + 2.dp.toPx(), size.height * .56f)
                val high = (size.height - top).coerceAtMost(44.dp.toPx())
                val round = CornerRadius(minOf(11.dp.toPx(), high * .32f))
                val shape = Path().apply { addRoundRect(RoundRect(0f, top, size.width, top + high, round)) }
                val wide = 5.dp.toPx()
                val inset = INSET.toPx()
                val long = size.width - 2 * inset
                val x = inset + long * value.coerceIn(0f, 1f)
                val back = mix(Tomo.Control, Tomo.Line, .38f)
                val full = mix(color, Tomo.Night, .34f)
                val one = ends?.let { measurer.oneLine(it.first, words(sizes.words(14.sp), 700, Tomo.QuietText), size.width / 4) }
                val two = ends?.let { measurer.oneLine(it.second, words(sizes.words(14.sp), 700, Tomo.QuietText), size.width / 4) }
                onDrawBehind {
                    drawWord(title, aside + title.size.width / 2f, line / 2)
                    small?.let { drawWord(it, aside + title.size.width + 8.dp.toPx() + it.size.width / 2f, line / 2) }
                    drawWord(number, size.width - aside - number.size.width / 2f, line / 2)
                    drawPath(shape, back)
                    clipPath(shape) {
                        val from = if (twoWays) size.width / 2 else 0f
                        drawRect(full, topLeft = androidx.compose.ui.geometry.Offset(minOf(from, x), top), size = androidx.compose.ui.geometry.Size(abs(x - from), high))
                    }
                    one?.let { drawWord(it, 14.dp.toPx(), top + high / 2) }
                    two?.let { drawWord(it, size.width - 14.dp.toPx(), top + high / 2) }
                    if (twoWays) bar(Tomo.QuietText, size.width / 2 - 1.dp.toPx(), top, 2.dp.toPx(), high, 1.dp.toPx())
                    bar(Tomo.Text, x - wide / 2, top + 4.dp.toPx(), wide, high - 8.dp.toPx(), wide / 2)
                }
            },
    )
}

/** From the end of the bar to where its line can stand. */
private val INSET = 5.5.dp

/** How much a tap there means, or null for one on the words over the bar. */
private fun PointerInputScope.placeOn(at: Offset): Float? =
    if (at.y < minOf(14.dp.toPx() * fontScale, size.height * .3f)) null else ((at.x - END.toPx()) / (size.width - 2 * END.toPx()).coerceAtLeast(1f)).coerceIn(0f, 1f)

/** So near to an end, a tap means the end. */
private val END = 16.dp

/** So near to where it began, that is what he means. */
private const val CATCHES = .018f

/** How much of the bar that is, at each end. */
private const val LAST_PIECE = .12f

/** So long a second tap may take. */
private const val SECOND_TAP_MS = 320L

/**
 * One finger that slides to the side, from wherever it came down, or a tap [at] a place. Two taps are [rest], where there is one. With
 * [ends], a finger that comes to an end of it always gets there, however far it was behind when it came down.
 */
internal fun Modifier.goesAlong(value: Float, onValue: (Float) -> Unit, rest: Float?, onUp: () -> Unit = {}, ends: Boolean = false, at: PointerInputScope.(Offset) -> Float?): Modifier = composed {
    val now by rememberUpdatedState(value)
    val put by rememberUpdatedState(onValue)
    val back by rememberUpdatedState(rest)
    val up by rememberUpdatedState(onUp)
    val last = remember { longArrayOf(Long.MIN_VALUE / 2) }
    pointerInput(Unit) {
        awaitEachGesture {
            val down = awaitFirstDown()
            val slop = viewConfiguration.touchSlop * .7f
            var from = down.position.x
            var start = now
            var slides = false
            try {
                while (true) {
                    val one = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                    // Somebody else took it, such as the sheet that slides under it.
                    if (!slides && one.isConsumed) return@awaitEachGesture
                    if (!one.pressed) {
                        if (!slides) {
                            one.consume()
                            val again = back.takeIf { one.uptimeMillis - last[0] < SECOND_TAP_MS }
                            last[0] = if (again != null) Long.MIN_VALUE / 2 else one.uptimeMillis
                            (again ?: at(one.position))?.let { put(it); up() }
                        }
                        break
                    }
                    val x = one.position.x - from
                    val y = one.position.y - down.position.y
                    if (!slides) {
                        if (abs(y) > slop * 1.4f && abs(y) > abs(x)) return@awaitEachGesture
                        if (abs(x) <= slop) continue
                        slides = true
                        start = now
                        from += if (x > 0) slop else -slop
                    }
                    one.consume()
                    val wide = size.width.coerceAtLeast(1)
                    val moved = (one.position.x - from) / wide
                    var to = (start + moved).coerceIn(0f, 1f)
                    if (ends && moved != 0f) {
                        // On the last piece of the way it catches up with the finger.
                        val left = moved < 0
                        fun toEnd(x: Float) = ((if (left) x - END.toPx() else wide - END.toPx() - x) / wide).coerceAtLeast(0f)
                        val piece = minOf(LAST_PIECE, toEnd(from))
                        val near = if (piece <= 0) 0f else (1 - toEnd(one.position.x) / piece).coerceIn(0f, 1f)
                        to += ((if (left) 0f else 1f) - to) * near
                    }
                    put(to)
                }
            } finally {
                // Also when Android takes the finger away.
                if (slides) up()
            }
        }
    }
}
