package com.emilioeh.tomo.ui.parts

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import com.emilioeh.tomo.ui.theme.LocalLessMotion
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * How much of the beat is seen, from 0 to 1, at [beats] since bar 1. It grows softly towards each quarter note, is fullest right
 * on it and lets go. The first of a bar is nearly twice as strong as the others, and fast music gets a smaller one, so that
 * it never flickers.
 */
fun pulseAt(beats: Double, bpm: Double): Float {
    val whole = floor(beats)
    val p = (beats - whole).toFloat()
    // Never quicker than a tenth of a second, whatever the tempo.
    val rise = (RISE_SECONDS * bpm / 60).toFloat().coerceIn(.1f, .4f)
    val going = strengthOf(whole) * (1 - soft(p / FALL))
    val coming = strengthOf(whole + 1) * soft((p - 1 + rise) / rise)
    return max(going, coming) * min(1.0, 110 / bpm).pow(1.4).toFloat()
}

private fun strengthOf(beat: Double) = if (beat.mod(4.0) < .5) 1f else .55f
private fun soft(p: Float) = p.coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }
private const val RISE_SECONDS = .1
private const val FALL = .72f

/** The beat, for what moves with it: 0 to 1. It is read where something is drawn, so nothing is laid out again. */
val LocalPulse = staticCompositionLocalOf<State<Float>> { mutableFloatStateOf(0f) }

/**
 * Light that comes in from the edges of the screen with every quarter note, in the [color] of what the page is about. It is one
 * picture that only gets lighter and a little bigger, which costs next to nothing. [much] is for whoever fades it.
 */
@Composable
fun PulseLight(pulse: State<Float>, color: Color, modifier: Modifier = Modifier, much: () -> Float = { 1f }) {
    val less = LocalLessMotion.current
    Spacer(
        modifier.fillMaxSize().graphicsLayer {
            val now = pulse.value
            alpha = now * PULSE_LIGHT * much()
            compositingStrategy = CompositingStrategy.ModulateAlpha
            val size = if (less) 1f else 1.2f - .2f * now
            scaleX = size
            scaleY = size
        }.drawWithCache {
            val r = size.width / 2
            val glow = Brush.radialGradient(.42f to color.copy(alpha = 0f), .72f to color.copy(alpha = .6f), 1f to color, center = Offset(r, r), radius = (r * 1.42f).coerceAtLeast(1f))
            onDrawBehind {
                withTransform({ scale(1f, size.height / size.width, Offset.Zero) }) { drawRect(glow, size = androidx.compose.ui.geometry.Size(size.width, size.width)) }
            }
        },
    )
}

/** How strong the light at the edge is on the first beat of a bar. */
internal const val PULSE_LIGHT = .5f
