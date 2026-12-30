package com.emilioeh.tomo.ui.parts

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import com.emilioeh.tomo.contracts.BeatClock
import com.emilioeh.tomo.ui.theme.LocalGrain
import com.emilioeh.tomo.ui.theme.LocalLessMotion
import com.emilioeh.tomo.ui.theme.Tomo
import com.emilioeh.tomo.ui.theme.iconPair
import com.emilioeh.tomo.ui.theme.mix
import com.emilioeh.tomo.ui.theme.pick
import com.emilioeh.tomo.ui.theme.print
import com.emilioeh.tomo.ui.theme.toPaths
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.sin

/** Where in the bar we are: 0 up to 4, or -1 while no beat runs. */
fun beatAt(clock: BeatClock, nanos: Long): Float {
    if (!clock.running) return -1f
    val beats = (nanos - clock.barOneNanos) / 1e9 * clock.bpm / 60
    return (beats - floor(beats / 4) * 4).toFloat()
}

/** Where the music is right now, for whatever moves with it. */
@Stable
class SongTime {
    /** As in [beatAt]. */
    val beat = mutableFloatStateOf(-1f)

    /** Beats since bar 1. Below zero while counting in. */
    val beats = mutableDoubleStateOf(0.0)

    fun follow(clock: BeatClock, nanos: Long) {
        beat.floatValue = beatAt(clock, nanos)
        if (clock.running) beats.doubleValue = (nanos - clock.barOneNanos) / 1e9 * clock.bpm / 60
    }
}

/** Follows the sound's own clock, never a timer of its own. Costs nothing while [running] is false. */
@Composable
fun rememberSongTime(running: Boolean, nanos: () -> Long, clock: () -> BeatClock): SongTime {
    val time = remember { SongTime() }
    LaunchedEffect(running) {
        if (running) while (true) withFrameNanos { time.follow(clock(), nanos()) }
        time.beat.floatValue = -1f
    }
    return time
}

/** A short squeeze right on the beat that is gone before the next one. */
fun squeeze(beat: Float): Float = if (beat < 0) 0f else exp(-(beat - floor(beat)) * 6)

/** Four picks, one for each beat. The one that sounds is bigger, colored, and lands with a squash. */
@Composable
fun BeatDots(beat: State<Float>, hot: Color, modifier: Modifier = Modifier) {
    val grain = LocalGrain.current
    val less = LocalLessMotion.current
    Spacer(
        modifier.drawBehind {
            val step = size.width / 4
            val r = size.height * .36f
            val now = beat.value
            for (i in 0 until 4) {
                val x = step * (i + .5f)
                val y = size.height * .56f
                if (now >= 0 && floor(now).toInt() == i) {
                    val s = if (less) 0f else squeeze(now)
                    val hop = if (less) 0f else sin(((now - i) * PI).toFloat()) * r * .35f
                    translate(top = -hop) {
                        scale(1 + .3f * s, 1 - .28f * s, Offset(x, y + r)) { print(pick(x, y, r * 1.28f), hot, grain) }
                    }
                } else {
                    drawPath(pick(x, y, r), Tomo.Control)
                }
            }
        },
    )
}

enum class Closeness(val gap: Float) { APART(1.05f), TOUCHING(.55f), TOGETHER(0f) }

/** The connection light: you in coral, the FM-1 in mint. They snap together when it is plugged in. */
@Composable
fun LinkLight(closeness: Closeness, beat: State<Float>, modifier: Modifier = Modifier) {
    val less = LocalLessMotion.current
    val gap by animateFloatAsState(closeness.gap, if (less) androidx.compose.animation.core.snap() else spring(dampingRatio = .35f, stiffness = 260f), label = "gap")
    val grain = LocalGrain.current
    val mint = if (closeness == Closeness.APART) mix(Tomo.Mint, Tomo.Night, .55f) else Tomo.Mint
    // The shapes are worked out again only while they move.
    val paths = remember(gap) { iconPair(gap = gap).toPaths() }
    Spacer(
        modifier.drawBehind {
            // 256 units is the icon with its margins. Apart, the pair is wider, so it is drawn a little smaller.
            val k = size.height / 256 * 1.22f * (1 - .3f * gap.coerceIn(0f, 1.1f))
            val s = if (less) 0f else squeeze(beat.value) * .07f
            translate(size.width / 2, size.height / 2) {
                scale(k * (1 + s), k * (1 - s), Offset.Zero) { translate(-128f, -128f) { print(paths, Tomo.Coral, mint, Tomo.Gold, grain) } }
            }
        },
    )
}
