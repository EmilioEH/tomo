package com.emilioeh.tomo.ui.parts

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.emilioeh.tomo.ui.theme.Line
import com.emilioeh.tomo.ui.theme.LocalSizes
import com.emilioeh.tomo.ui.theme.Tomo
import com.emilioeh.tomo.ui.theme.fitsHeight
import com.emilioeh.tomo.ui.theme.lozenge
import com.emilioeh.tomo.ui.theme.mix
import kotlinx.coroutines.launch

/** For what cannot be taken back: it fills up under the finger, and only a full one counts. */
@Composable
fun HoldButton(label: String, onHeld: () -> Unit, modifier: Modifier = Modifier, line: Color = mix(Tomo.QuietText, Tomo.Panel, .35f), textSize: TextUnit = 17.sp, /** A second, smaller line. */ under: String? = null) {
    val full = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val held by rememberUpdatedState(onHeld)
    val sizes = LocalSizes.current
    Box(
        modifier
            .heightIn(min = sizes.tall(56.dp))
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown()
                    val filling = scope.launch {
                        full.animateTo(1f, tween(HOLD_MS, easing = LinearEasing))
                        held()
                        full.snapTo(0f)
                    }
                    waitForUpOrCancellation()
                    filling.cancel()
                    scope.launch { full.animateTo(0f, tween(160)) }
                }
            }
            .semantics {
                role = Role.Button
                contentDescription = label
                onLongClick(label) { held(); true }
            }
            .drawWithCache {
                val edge = 1.2.dp.toPx()
                val top = edge + sizes.air.toPx()
                val shape = lozenge(edge, top, size.width - 2 * edge, size.height - 2 * top)
                onDrawBehind {
                    if (full.value > 0) clipPath(shape) { clipRect(right = size.width * full.value) { drawRect(line) } }
                    drawPath(shape, line, style = Stroke(2.2.dp.toPx()))
                }
            },
        Alignment.Center,
    ) {
        if (under == null) Line(label, textSize, 700, Modifier.padding(horizontal = 12.dp))
        else Column(Modifier.fitsHeight(sizes.air + 2.dp).padding(horizontal = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Line(label, textSize, 700)
            Line(under, 13.sp, 500, color = Tomo.QuietText)
        }
    }
}

const val HOLD_MS = 1_100
