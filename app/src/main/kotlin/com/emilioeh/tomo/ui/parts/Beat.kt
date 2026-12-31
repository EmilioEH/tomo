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
import kotlin.math.abs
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

    /** The same for what comes off the tape. It stays behind or runs ahead while he drags it or holds Tape Stop. */
    val tape = mutableDoubleStateOf(0.0)

    /** The quarter notes as light and movement, see [pulseAt]. It follows the tape, so Tape Stop slows it down and lets it fade. */
    val pulse = mutableFloatStateOf(0f)
    private var lastBeats = 0.0
    private var lastAt = 0.0
    private var speed = 1.0

    /** [lateNanos] is how much later he hears than the phone thinks. [zero] is the beat on which the jam began. */
    fun follow(clock: BeatClock, nanos: Long, behind: Double = 0.0, lateNanos: Long = 0, zero: Double = 0.0) {
        beat.floatValue = beatAt(clock, nanos - lateNanos)
        if (!clock.running) {
            quiet()
            return
        }
        val now = (nanos - lateNanos - clock.barOneNanos) / 1e9 * clock.bpm / 60
        val at = now - behind - zero
        val went = now - lastBeats
        if (went > 0 && went < 1) speed += (((at - lastAt) / went).coerceIn(-1.5, 1.5) - speed) * minOf(1.0, went * 8) else speed = 1.0
        lastBeats = now
        lastAt = at
        show(pulseAt(at, clock.bpm) * abs(speed).coerceAtMost(1.0).toFloat())
        beats.doubleValue = (nanos - clock.barOneNanos) / 1e9 * clock.bpm / 60
        tape.doubleValue = beats.doubleValue - behind
    }

    /** The beat is over, and what is still lit goes out softly. Gives false once it is dark. */
    fun quiet(): Boolean {
        pulse.floatValue = (pulse.floatValue * .82f).takeIf { it > DARK } ?: 0f
        return pulse.floatValue > 0
    }

    /** Only changes that can be seen, because each one draws something again. */
    private fun show(much: Float) {
        val now = if (much < DARK) 0f else much
        if (now == 0f || abs(now - pulse.floatValue) > .004f) pulse.floatValue = now
    }
}

/** Less than this nobody sees. */
private const val DARK = .006f

/** Follows the sound's own clock, never a timer of its own. Costs nothing while [running] is false. */
@Composable
fun rememberSongTime(running: Boolean, nanos: () -> Long, behind: () -> Double = { 0.0 }, lateNanos: () -> Long = { 0L }, zero: () -> Double = { 0.0 }, clock: () -> BeatClock): SongTime {
    val time = remember { SongTime() }
    LaunchedEffect(running) {
        if (running) while (true) withFrameNanos { time.follow(clock(), nanos(), behind(), lateNanos(), zero()) }
        time.beat.floatValue = -1f
        while (time.quiet()) withFrameNanos { }
    }
    return time
}

/** A short squeeze right on the beat that is gone before the next one. */
fun squeeze(beat: Float): Float = if (beat < 0) 0f else exp(-(beat - floor(beat)) * 6)

/** Four picks, one for each beat. The one that sounds is bigger, colored, and lands with a squash. */
@Composable
fun BeatDots(beat: State<Float>, hot: Color, modifier: Modifier = Modifier, off: Color = Tomo.Control) {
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
                    drawPath(pick(x, y, r), off)
                }
            }
        },
    )
}
