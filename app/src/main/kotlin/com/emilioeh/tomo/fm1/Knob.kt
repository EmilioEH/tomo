package com.emilioeh.tomo.fm1

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import com.emilioeh.tomo.contracts.KnobSpec
import com.emilioeh.tomo.ui.theme.Line
import com.emilioeh.tomo.ui.theme.LocalGrain
import com.emilioeh.tomo.ui.theme.Side
import com.emilioeh.tomo.ui.theme.Tomo
import com.emilioeh.tomo.ui.theme.mix
import com.emilioeh.tomo.ui.theme.pebble
import com.emilioeh.tomo.ui.theme.print
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/** Such a knob has only two places, so it is tapped and not turned. */
val KnobSpec.isSwitch: Boolean get() = id.endsWith("_on") || id == "pedal"

/** How far a finger slides for a whole turn. */
private val WHOLE_TURN = 170.dp

/**
 * One knob of the FM-1. [place] is where he last put it from here, or null while Tomo cannot know: then it has no
 * pointer. Without [onTurn] it only shows what the real knob does.
 */
@Composable
fun FaceKnob(label: String, printed: String, across: Dp, place: Float?, onTurn: ((Float) -> Unit)?, switch: Boolean, size: TextUnit, small: TextUnit, modifier: Modifier = Modifier) {
    val grain = LocalGrain.current
    val now by rememberUpdatedState(place)
    val turn by rememberUpdatedState(onTurn)
    val touch = when {
        onTurn == null -> Modifier
        else -> Modifier.pointerInput(switch) {
            awaitEachGesture {
                val down = awaitFirstDown()
                down.consume()
                var at = now ?: .5f
                if (switch) {
                    turn?.invoke(if (at > .5f) 0f else 1f)
                    return@awaitEachGesture
                }
                turn?.invoke(at)
                while (true) {
                    val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                    if (!change.pressed) break
                    // Up or right turns it up, however it feels natural.
                    val by = change.position - change.previousPosition
                    change.consume()
                    if (by == Offset.Zero) continue
                    at = (at + (by.x - by.y) / WHOLE_TURN.toPx()).coerceIn(0f, 1f)
                    turn?.invoke(at)
                }
            }
        }
    }
    Column(
        modifier.padding(horizontal = 2.dp).then(touch).semantics(mergeDescendants = true) {
            contentDescription = "$label, $printed on the FM-1"
            if (onTurn != null) {
                stateDescription = if (place == null) "Not moved yet" else if (switch) (if (place > .5f) "On" else "Off") else "${(place * 100).roundToInt()}"
                if (switch) {
                    role = Role.Switch
                    onClick { onTurn(if ((place ?: 0f) > .5f) 0f else 1f); true }
                } else {
                    progressBarRangeInfo = ProgressBarRangeInfo(place ?: .5f, 0f..1f)
                    setProgress { onTurn(it.coerceIn(0f, 1f)); true }
                }
            }
        },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(
            Modifier.size(across).aspectRatio(1f).drawWithCache {
                val cx = this.size.width / 2
                val cy = this.size.height / 2
                val edge = this.size.width * .06f
                val r = this.size.width / 2 - edge * 2.2f
                val shape = pebble(Side.LEFT, 9f, cx, cy, r * 2, r * 2.06f)
                val ring = Stroke(edge, cap = StrokeCap.Round)
                val corner = Offset(edge / 2, edge / 2)
                val round = Size(this.size.width - edge, this.size.height - edge)
                onDrawBehind {
                    drawArc(mix(Tomo.Mint, Face.Body, .74f), 135f, 270f, false, corner, round, style = ring)
                    print(shape, Tomo.Mint, grain)
                    if (place != null) {
                        drawArc(Tomo.Mint, 135f, 270f * place, false, corner, round, style = ring)
                        val a = (-135 + 270 * place) * PI.toFloat() / 180
                        val way = Offset(sin(a), -cos(a))
                        drawLine(Tomo.Ink, Offset(cx, cy) + way * (r * .2f), Offset(cx, cy) + way * (r * .68f), r * .2f, StrokeCap.Round)
                    }
                }
            },
        )
        Line(label, size, 700, Modifier.padding(top = 3.dp))
        Line(printed, small, 500, color = Face.Print)
    }
}
