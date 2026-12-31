package com.emilioeh.tomo.ui.parts

import com.emilioeh.tomo.ui.theme.LocalSizes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import com.emilioeh.tomo.groove.FormPicture
import com.emilioeh.tomo.ui.being.Cluster
import com.emilioeh.tomo.ui.being.Mood
import com.emilioeh.tomo.ui.being.rememberFrames
import com.emilioeh.tomo.ui.theme.Glyph
import com.emilioeh.tomo.ui.theme.glyph
import kotlin.math.ceil
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.emilioeh.tomo.ui.theme.LocalGrain
import com.emilioeh.tomo.ui.theme.LocalLessMotion
import com.emilioeh.tomo.ui.theme.Side
import com.emilioeh.tomo.ui.theme.Tomo
import com.emilioeh.tomo.ui.theme.drawWord
import com.emilioeh.tomo.ui.theme.mix
import com.emilioeh.tomo.ui.theme.oneLine
import com.emilioeh.tomo.ui.theme.words
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** [side] and [moment] pick the pebble's outline, so that neighbors never look the same. [empty] is a place for something. */
class PadLook(val label: String, val spoken: String, val side: Side, val moment: Float, val empty: Boolean = false)

/** The wax of one pad. Small moments apart, no two look the same. */
private class PadForm(side: Side, private val moment: Float) {
    val form = Cluster(side, moment)
    private var t = moment
    init { repeat(40) { form.step(.05f, moment + it * .01f, Mood(lively = 1f)) } }

    fun step(dt: Float, pressed: Boolean) {
        t += dt
        form.step(dt, t, Mood(lively = .8f, stiff = if (pressed) 3f else 1.7f, swell = if (pressed) .06f else 0f))
    }
}

/** Pads to tap or slide over. A pressed one bulges at the finger and wobbles on for a moment. The letter and the touch stay put. */
@Composable
fun PebbleGrid(
    pads: List<PadLook>,
    columns: Int,
    down: Set<Int>,
    color: Color,
    onDown: (finger: Long, pad: Int) -> Unit,
    onUp: (finger: Long) -> Unit,
    modifier: Modifier = Modifier,
    labelSize: TextUnit = 36.sp,
    gapX: Dp = 22.dp,
    gapY: Dp = 13.dp,
    onTime: (nanos: Long) -> Unit = {},
    /** The pad to play now, with a gold ring, and the one after it, with gold dots. Asked while it draws. */
    guide: () -> Pair<Int, Int>? = { null },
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
                    if (press[i].value < .6f) press[i].snapTo(.6f) // the touch is answered in this very frame
                    press[i].animateTo(1f, spring(dampingRatio = .38f, stiffness = 700f))
                }
                else -> {
                    if (press[i].value > .5f) delay(60) // a quick tap can still be seen
                    press[i].animateTo(0f, spring(dampingRatio = .42f, stiffness = 420f))
                }
            }
        }
    }

    val forms = remember(pads.size) { pads.map { PadForm(it.side, it.moment) } }
    val pictures = remember(pads.size) { FormPicture(24) }
    val nowDown by rememberUpdatedState(down)
    // They live while he plays and a little longer, and then hold still, so that a quiet page costs nothing.
    var awake by remember { mutableStateOf(false) }
    LaunchedEffect(down.isEmpty()) {
        if (down.isNotEmpty()) awake = true else { delay(WOBBLE_MS); awake = false }
    }
    val frame = rememberFrames(running = awake) { seconds ->
        val steps = ceil(seconds.coerceAtMost(.1f) / .017f).toInt().coerceAtLeast(1)
        forms.forEachIndexed { i, one -> repeat(steps) { one.step(seconds.coerceAtMost(.1f) / steps, i in nowDown) } }
    }

    val pulse = LocalPulse.current
    val on = remember { mutableMapOf<Long, Int>() }
    val scope = rememberCoroutineScope()
    val sizes = LocalSizes.current
    val grain = LocalGrain.current
    val measurer = rememberTextMeasurer()
    val looks = pads.map { it.label to it.empty }

    Box(
        modifier
            .fingers(
                onTime = onTime,
                onTouch = { finger, at, size ->
                    val column = (at.x / size.width * columns).toInt()
                    val row = (at.y / size.height * rows).toInt()
                    val pad = (row * columns + column).takeIf { at.x >= 0 && at.y >= 0 && column < columns && row < rows && it < pads.size }
                    if (pad != on[finger]) {
                        if (on.remove(finger) != null) onUp(finger)
                        if (pad != null) {
                            on[finger] = pad
                            if (!less) forms[pad].form.swell(1.6f, at.x / size.width * columns - column - .5f, at.y / size.height * rows - row - .5f)
                            onDown(finger, pad)
                        }
                    }
                },
                onUp = { finger -> if (on.remove(finger) != null) onUp(finger) },
            )
            .drawWithCache {
                val cw = size.width / columns
                val ch = size.height / rows
                val w = cw - gapX.toPx()
                val h = minOf(ch - gapY.toPx(), cw * 1.7f)
                val style = words(sizes.words(labelSize), 800, Tomo.Ink)
                // One size for all of them, small enough for the longest.
                val fits = looks.minOfOrNull { (label) -> measurer.oneLine(label.ifEmpty { "C" }, style, w * .74f).layoutInput.style.fontSize.value } ?: 1f
                val names = looks.map { (label) -> measurer.oneLine(label, style.copy(fontSize = fits.sp), w) }
                val light = mix(color, Color.White, .22f)
                val glow = mix(color, Tomo.Night, .6f)
                val dots = Stroke(2.1.dp.toPx(), cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(1f, 6.2.dp.toPx())))
                val ring = 14.dp.toPx()
                val room = minOf(6.dp.toPx(), gapY.toPx() * .5f)
                onDrawBehind {
                    frame.value
                    val gold = guide()
                    // The beat goes through all of them. Where they lie and what a touch hits stays as it is.
                    val beat = pulse.value
                    val bigger = if (less) 0f else beat
                    val lit = mix(color, Color.White, .1f * beat)
                    fun draw(i: Int) {
                        val cx = cw * (i % columns + .5f)
                        val cy = ch * (i / columns + .5f)
                        val p = press[i].value
                        val wide = w * (1 + .09f * p) + room * bigger
                        val high = h * (1 + .03f * p) + room * bigger
                        if (looks[i].second) {
                            drawPath(pictures.trace(forms[i].form, cx, cy, w * .92f, h * .92f), mix(color, Tomo.Night, .35f), style = dots)
                            glyph(Glyph.PLUS, cx, cy, minOf(w, h) * .24f, mix(color, Tomo.Night, .2f), Tomo.Night)
                            return
                        }
                        if (i == gold?.first) pictures.draw(this, forms[i].form, cx, cy, wide + ring, high + ring, Tomo.Gold)
                        else if (i in down) pictures.draw(this, forms[i].form, cx, cy, wide + ring, high + ring, glow)
                        if (i == gold?.second && i != gold.first) drawPath(pictures.trace(forms[i].form, cx, cy, wide + ring * .7f, high + ring * .7f), Tomo.Gold, style = dots)
                        pictures.draw(this, forms[i].form, cx, cy, wide, high, mix(lit, light, p), grain)
                        drawWord(names[i], cx, cy)
                    }
                    // Pressed pads are bigger, so they lie on top.
                    looks.indices.forEach { if (it !in down) draw(it) }
                    down.forEach { if (it in looks.indices) draw(it) }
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
                            },
                        ),
                    )
                }
            }
        }
    }
}

private const val WOBBLE_MS = 2_500L
