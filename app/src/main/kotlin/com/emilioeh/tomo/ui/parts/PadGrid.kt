package com.emilioeh.tomo.ui.parts

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.emilioeh.tomo.ui.theme.Glyph
import com.emilioeh.tomo.ui.theme.LocalGrain
import com.emilioeh.tomo.ui.theme.LocalLessMotion
import com.emilioeh.tomo.ui.theme.LocalSizes
import com.emilioeh.tomo.ui.theme.Tomo
import com.emilioeh.tomo.ui.theme.bar
import com.emilioeh.tomo.ui.theme.drawWord
import com.emilioeh.tomo.ui.theme.glyph
import com.emilioeh.tomo.ui.theme.mix
import com.emilioeh.tomo.ui.theme.oneLine
import com.emilioeh.tomo.ui.theme.print
import com.emilioeh.tomo.ui.theme.words
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** What stands on a pad. [empty] is a place for something. [wave] is how its sound goes, from 0 to 1. */
class PadLook(val label: String, val spoken: String, val empty: Boolean = false, val wave: FloatArray? = null)

/** How a pad waits: in its color, but darker, so that one that is hit lights up. */
fun waiting(color: Color): Color = mix(color, Tomo.Night, .24f)

/** And how it is when it is hit. */
fun hit(color: Color): Color = mix(color, Color.White, .3f)

/** The corners of everything that is a pad. */
val PAD_ROUND = 15.dp

/** One pad, [grown] a little while he presses it. */
fun Density.padShape(x: Float, y: Float, w: Float, h: Float, grown: Float = 0f): Path {
    val by = minOf(w, h) * .03f * grown
    val round = minOf(PAD_ROUND.toPx(), minOf(w, h) * .3f)
    return Path().apply { addRoundRect(androidx.compose.ui.geometry.RoundRect(x - by, y - by, x + w + by, y + h + by, CornerRadius(round))) }
}

/** Plain pads, all of one size, to tap or slide over. One that is hit lights up at once. The pads themselves stay where they are. */
@Composable
fun PadGrid(
    pads: List<PadLook>,
    columns: Int,
    down: Set<Int>,
    color: Color,
    onDown: (finger: Long, pad: Int) -> Unit,
    onUp: (finger: Long) -> Unit,
    modifier: Modifier = Modifier,
    labelSize: TextUnit = 34.sp,
    gap: Dp = 8.dp,
    onTime: (nanos: Long) -> Unit = {},
    /** The pad to play now, with a gold ring, and the one after it, with gold dots. Asked while it draws. */
    guide: () -> Pair<Int, Int>? = { null },
    /** The loop plays it right now. Asked while it draws. */
    lit: (pad: Int) -> Boolean = { false },
    /** Its settings are open. */
    picked: Int? = null,
    /** One finger that rests on one pad. Null where a hold keeps the sound going. */
    onHold: ((pad: Int) -> Unit)? = null,
    holdWord: String = "Its settings",
) {
    val rows = (pads.size + columns - 1) / columns
    val press = remember(pads.size) { List(pads.size) { Animatable(0f) } }
    val less = LocalLessMotion.current
    pads.indices.forEach { i ->
        val isDown = i in down
        LaunchedEffect(isDown, less) {
            when {
                less -> press[i].snapTo(if (isDown) 1f else 0f)
                isDown -> {
                    if (press[i].value < .7f) press[i].snapTo(.7f) // the touch is answered in this very frame
                    press[i].animateTo(1f, spring(dampingRatio = .45f, stiffness = 900f))
                }
                else -> {
                    if (press[i].value > .5f) delay(70) // a quick tap can still be seen
                    press[i].animateTo(0f, spring(dampingRatio = .8f, stiffness = 300f))
                }
            }
        }
    }

    val on = remember { mutableMapOf<Long, Int>() }
    val scope = rememberCoroutineScope()
    val rests = remember { arrayOfNulls<Job>(1) }
    // A finger whose rest opened the settings plays nothing any more, also when the pads move under it.
    val spent = remember { mutableSetOf<Long>() }
    val hold by rememberUpdatedState(onHold)
    val sizes = LocalSizes.current
    val grain = LocalGrain.current
    val measurer = rememberTextMeasurer()

    Box(
        modifier
            .fingers(
                onTime = onTime,
                onTouch = { finger, at, size ->
                    val column = (at.x / size.width * columns).toInt()
                    val row = (at.y / size.height * rows).toInt()
                    val pad = (row * columns + column).takeIf { at.x >= 0 && at.y >= 0 && column < columns && row < rows && it < pads.size }
                    if (finger !in spent && pad != on[finger]) {
                        rests[0]?.cancel()
                        if (on.remove(finger) != null) onUp(finger)
                        if (pad != null) {
                            on[finger] = pad
                            onDown(finger, pad)
                            // While he plays with two fingers, neither of them rests.
                            if (hold != null && on.size == 1) rests[0] = scope.launch {
                                delay(REST_MS)
                                if (on.size != 1 || on[finger] != pad) return@launch
                                spent += finger
                                on.remove(finger)
                                onUp(finger)
                                hold?.invoke(pad)
                            }
                        }
                    }
                },
                onUp = { finger -> rests[0]?.cancel(); spent -= finger; if (on.remove(finger) != null) onUp(finger) },
            )
            .drawWithCache {
                val cw = size.width / columns
                val ch = size.height / rows
                val between = gap.toPx()
                val w = cw - between
                val h = ch - between
                val style = words(sizes.words(labelSize), 800, Tomo.Ink)
                // One size for all of them, small enough for the longest and for a low pad.
                val most = minOf(style.fontSize.value, h * .42f / density / fontScale)
                // Under the name, or beside it where that leaves enough for both.
                val waves = pads.any { it.wave != null } && h > 62.dp.toPx() && (h >= 96.dp.toPx() || w > 140.dp.toPx())
                val fits = pads.minOfOrNull { measurer.oneLine(it.label.ifEmpty { "C" }, style.copy(fontSize = (if (waves) minOf(most, maxOf(h * .24f, 20.dp.toPx()) / density / fontScale) else most).sp), w * if (waves) .5f else .84f).layoutInput.style.fontSize.value } ?: 1f
                val names = pads.map { measurer.oneLine(it.label, style.copy(fontSize = fits.sp), w * .9f) }
                val widest = names.maxOfOrNull { it.size.width } ?: 0
                val waits = waiting(color)
                val light = hit(color)
                val dots = Stroke(2.1.dp.toPx(), cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(1f, 6.2.dp.toPx())))
                val edge = 3.dp.toPx()
                onDrawBehind {
                    val gold = guide()
                    fun draw(i: Int) {
                        val x = cw * (i % columns) + between / 2
                        val y = ch * (i / columns) + between / 2
                        val p = press[i].value
                        if (pads[i].empty) {
                            drawPath(padShape(x + edge, y + edge, w - 2 * edge, h - 2 * edge), mix(color, Tomo.Night, .35f), style = dots)
                            glyph(Glyph.PLUS, x + w / 2, y + h / 2, minOf(minOf(w, h) * .24f, 22.dp.toPx()), mix(color, Tomo.Night, .2f), Tomo.Night)
                            return
                        }
                        // The light around it. It fits between the pads.
                        if (p > .02f) drawPath(padShape(x, y, w, h, p), mix(color, Tomo.Night, .5f), alpha = p.coerceAtMost(1f), style = Stroke(between * 1.1f))
                        print(padShape(x, y, w, h, p), mix(waits, light, if (lit(i)) maxOf(p, LIT) else p), grain)
                        if (i == picked) drawPath(padShape(x, y, w, h), Tomo.Text, style = Stroke(edge * 1.3f))
                        if (i == gold?.first) drawPath(padShape(x, y, w, h), Tomo.Gold, style = Stroke(edge * 1.6f))
                        else if (i == gold?.second) drawPath(padShape(x, y, w, h), Tomo.Gold, style = dots)
                        val name = names[i]
                        if (!waves) drawWord(name, x + w / 2, y + h / 2)
                        else {
                            val aside = minOf(16.dp.toPx(), w * .1f)
                            val low = h < 96.dp.toPx() // then the wave stands beside the name
                            drawWord(name, x + aside + name.size.width / 2f, if (low) y + h / 2 else y + aside * .7f + name.size.height / 2f)
                            val from = if (low) widest + 2 * aside else aside
                            pads[i].wave?.let { wave(it, x + from, if (low) y + h / 2 else y + h * .62f, w - from - aside, h * if (low) .5f else .42f, p) }
                        }
                    }
                    // Pressed pads are bigger, so they lie on top.
                    pads.indices.forEach { if (it !in down) draw(it) }
                    down.forEach { if (it in pads.indices) draw(it) }
                }
            },
    ) {
        Column {
            for (row in 0 until rows) Row(Modifier.weight(1f)) {
                for (column in 0 until columns) {
                    val i = row * columns + column
                    val pad = pads.getOrNull(i)
                    Box(
                        Modifier.weight(1f).fillMaxHeight().then(
                            if (pad == null) Modifier else Modifier.semantics {
                                role = Role.Button
                                contentDescription = pad.spoken
                                if (i in down) stateDescription = "Playing"
                                onClick {
                                    onDown(pretendFinger(i), i)
                                    scope.launch {
                                        delay(PRETEND_TAP_MS)
                                        onUp(pretendFinger(i))
                                    }
                                    true
                                }
                                if (onHold != null && !pad.empty) onLongClick(holdWord) { onHold(i); true }
                            },
                        ),
                    )
                }
            }
        }
    }
}

/** How long a finger rests on one pad until its settings open. Longer than a long press, because he may be playing. */
const val REST_MS = 620L

/** How bright a pad gets when the loop plays it, next to one under his finger. */
private const val LIT = .78f

/** How a sound goes, as bars around the line of silence. */
private fun DrawScope.wave(all: FloatArray, x: Float, y: Float, w: Float, h: Float, p: Float) {
    if (all.isEmpty()) return
    val each = w / all.size
    val wide = (each * .58f).coerceAtLeast(1f)
    for (i in all.indices) {
        val high = (h * all[i]).coerceAtLeast(1.6.dp.toPx())
        bar(Tomo.Ink.copy(alpha = .55f + .15f * p), x + each * (i + .5f) - wide / 2, y - high / 2, wide, high, wide * .4f)
    }
}
