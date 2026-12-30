package com.emilioeh.tomo.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.dp
import com.emilioeh.tomo.ui.theme.LocalGrain
import com.emilioeh.tomo.ui.theme.LocalLessMotion
import com.emilioeh.tomo.ui.theme.Tomo
import com.emilioeh.tomo.ui.theme.iconPair
import com.emilioeh.tomo.ui.theme.print
import com.emilioeh.tomo.ui.theme.toPaths
import com.emilioeh.tomo.ui.theme.turned
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/**
 * How far along each part of the opening is, for [t] from 0 to 1: the two shapes of the icon pull apart, clap together,
 * and hop to their place at the top left while the page appears.
 */
internal class OpeningPose(t: Float) {
    /** How far apart the two are. It ends where Android's own opening picture of the icon left off: together. */
    val gap = if (t < CLAP) .85f * sin(PI.toFloat() * part(t, 0f, CLAP)) else 0f

    /** The clap squashes them, and they shake it off. */
    val squash = if (t < CLAP) 0f else .2f * exp(-(t - CLAP) * 16) * kotlin.math.cos((t - CLAP) * 40)

    /** From the middle to the corner. */
    val away = part(t, HOP, 1f).let { it * it * (3 - 2 * it) }
    val night = 1 - part(t, HOP, .92f)
    val ink = 1 - part(t, .9f, 1f)

    /** Colors wander here and in Kid Lock only, and are home before the page shows. */
    val hue = 55f * (1 - part(t, 0f, CLAP)) * part(t, 0f, .15f)

    private fun part(t: Float, from: Float, to: Float) = ((t - from) / (to - from)).coerceIn(0f, 1f)

    companion object {
        const val CLAP = .45f
        const val HOP = .66f
    }
}

/** Takes one second, never takes a touch, and is not there at all when he wants less motion. */
@Composable
fun Opening(bars: PaddingValues, onDone: () -> Unit) {
    val less = LocalLessMotion.current
    val time = remember { Animatable(0f) }
    val grain = LocalGrain.current
    val direction = LocalLayoutDirection.current
    LaunchedEffect(Unit) {
        if (!less) time.animateTo(1f, tween(LONG_MS, easing = LinearEasing))
        onDone()
    }
    if (less) return
    Spacer(
        Modifier.fillMaxSize().drawBehind {
            val pose = OpeningPose(time.value)
            drawRect(Tomo.Night, alpha = pose.night)
            val from = Offset(size.width / 2, size.height / 2)
            val to = Offset(bars.calculateLeftPadding(direction).toPx() + 48.dp.toPx(), bars.calculateTopPadding().toPx() + 46.dp.toPx())
            val hop = -sin(PI.toFloat() * pose.away) * 60.dp.toPx()
            val at = Offset(from.x + (to.x - from.x) * pose.away, from.y + (to.y - from.y) * pose.away + hop)
            // 256 units is the icon with its margins, and Android showed it about this big.
            val big = (190.dp.toPx() + (76.dp.toPx() - 190.dp.toPx()) * pose.away) / 256 * 1.22f * (1 - .2f * pose.gap)
            val paths = iconPair(gap = pose.gap).toPaths()
            translate(at.x, at.y) {
                scale(big * (1 + pose.squash), big * (1 - pose.squash), Offset.Zero) {
                    translate(-128f, -128f) {
                        print(paths, Tomo.Coral.turned(-pose.hue).copy(alpha = pose.ink), Tomo.Mint.turned(pose.hue).copy(alpha = pose.ink), Tomo.Gold.copy(alpha = pose.ink), grain.takeIf { pose.ink == 1f })
                    }
                }
            }
        },
    )
}

private const val LONG_MS = 1_050
