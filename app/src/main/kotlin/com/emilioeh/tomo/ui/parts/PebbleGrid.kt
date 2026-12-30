package com.emilioeh.tomo.ui.parts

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
import androidx.compose.ui.graphics.drawscope.scale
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
import com.emilioeh.tomo.ui.theme.iconPair
import com.emilioeh.tomo.ui.theme.mix
import com.emilioeh.tomo.ui.theme.oneLine
import com.emilioeh.tomo.ui.theme.pebble
import com.emilioeh.tomo.ui.theme.print
import com.emilioeh.tomo.ui.theme.toPaths
import com.emilioeh.tomo.ui.theme.words
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** [side] and [moment] pick the pebble's outline, so that neighbors never look the same. */
class PadLook(val label: String, val spoken: String, val side: Side, val moment: Float)

/**
 * Pads to tap or slide over. A pressed pad swells; with an FM-1 it becomes Tomo's icon, because then he and the FM-1
 * play together.
 */
@Composable
fun PebbleGrid(
    pads: List<PadLook>,
    columns: Int,
    down: Set<Int>,
    color: Color,
    fm1: Boolean,
    onDown: (finger: Long, pad: Int) -> Unit,
    onUp: (finger: Long) -> Unit,
    modifier: Modifier = Modifier,
    labelSize: TextUnit = 36.sp,
    gapX: Dp = 22.dp,
    gapY: Dp = 13.dp,
    onTime: (nanos: Long) -> Unit = {},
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

    val on = remember { mutableMapOf<Long, Int>() }
    val scope = rememberCoroutineScope()
    val grain = LocalGrain.current
    val measurer = rememberTextMeasurer()
    val looks = pads.map { Triple(it.label, it.side, it.moment) }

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
                val h = ch - gapY.toPx()
                val middles = pads.indices.map { cw * (it % columns + .5f) to ch * (it / columns + .5f) }
                val shapes = looks.mapIndexed { i, (_, side, moment) -> pebble(side, moment, middles[i].first, middles[i].second, w, h) }
                val pairs = if (!fm1) null else looks.mapIndexed { i, (_, _, moment) ->
                    iconPair(moment).into(middles[i].first, middles[i].second, minOf(w * 1.2f, cw * 1.04f), h * 1.07f).toPaths()
                }
                val style = words(labelSize, 800, Tomo.Ink)
                // One size for all of them, small enough for the longest.
                val fits = looks.minOfOrNull { (label) -> measurer.oneLine(label, style, w * .7f).layoutInput.style.fontSize.value } ?: 1f
                val names = looks.map { (label) -> measurer.oneLine(label, style.copy(fontSize = fits.sp), w) }
                val ring = 6.dp.toPx()
                val light = mix(color, Color.White, .16f)
                val glow = mix(color, Tomo.Night, .6f)
                onDrawBehind {
                    fun draw(i: Int) {
                        val (cx, cy) = middles[i]
                        val p = press[i].value
                        val middle = androidx.compose.ui.geometry.Offset(cx, cy)
                        if (i in down && pairs != null) {
                            val s = .8f + .2f * p
                            scale(s, s, middle) { print(pairs[i], color, Tomo.Mint, Tomo.Gold, grain) }
                        } else {
                            val sx = 1 + .13f * p
                            val sy = 1 + .05f * p
                            if (i in down) scale(sx + 2 * ring / w, sy + 2 * ring / h, middle) { drawPath(shapes[i], glow) }
                            scale(sx, sy, middle) { print(shapes[i], if (pairs == null) mix(color, light, p) else color, grain) }
                        }
                        drawWord(names[i], cx, cy)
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
                            },
                        ),
                    )
                }
            }
        }
    }
}
