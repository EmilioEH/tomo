package com.emilioeh.tomo.tape

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.emilioeh.tomo.audio.tape.LoopSnapshot
import com.emilioeh.tomo.audio.tape.LoopState
import com.emilioeh.tomo.audio.tape.RecordSource
import com.emilioeh.tomo.ui.parts.Pressable
import com.emilioeh.tomo.ui.parts.SongTime
import com.emilioeh.tomo.ui.parts.squeeze
import com.emilioeh.tomo.ui.theme.Glyph
import com.emilioeh.tomo.ui.theme.GlyphIcon
import com.emilioeh.tomo.ui.theme.Line
import com.emilioeh.tomo.ui.theme.LocalGrain
import com.emilioeh.tomo.ui.theme.LocalLessMotion
import com.emilioeh.tomo.ui.theme.Side
import com.emilioeh.tomo.ui.theme.Tomo
import com.emilioeh.tomo.ui.theme.bar
import com.emilioeh.tomo.ui.theme.disc
import com.emilioeh.tomo.ui.theme.drawWord
import com.emilioeh.tomo.ui.theme.glyph
import com.emilioeh.tomo.ui.theme.iconOutline
import com.emilioeh.tomo.ui.theme.mix
import com.emilioeh.tomo.ui.theme.oneLine
import com.emilioeh.tomo.ui.theme.print
import com.emilioeh.tomo.ui.theme.toPath
import com.emilioeh.tomo.ui.theme.words
import kotlin.math.ceil

/** Whose sound is on a loop: coral for him, mint for the FM-1. */
enum class Maker(val phone: Boolean, val fm1: Boolean) {
    BOTH(true, true), PHONE(true, false), FM1(false, true);

    companion object {
        fun of(loop: LoopSnapshot, source: RecordSource, fm1Ready: Boolean): Maker = when {
            loop.state == LoopState.PLAYING || loop.state == LoopState.MUTED -> when {
                loop.hasPhone && loop.hasFm1 -> BOTH
                loop.hasFm1 -> FM1
                else -> PHONE
            }
            !fm1Ready || source == RecordSource.SAMPLER_ONLY -> PHONE
            source == RecordSource.FM1_ONLY -> FM1
            else -> BOTH
        }
    }
}

/** The state in one word, and whatever goes under it. */
fun LoopSnapshot.word(): String = when (state) {
    LoopState.EMPTY -> "Tap to record"
    LoopState.WAITING -> "Get ready"
    LoopState.RECORDING -> if (overdub) "Adding a layer" else "Recording"
    LoopState.PLAYING -> "Playing"
    LoopState.MUTED -> "Muted"
    LoopState.SAVING -> "Saving"
    LoopState.NO_ROOM -> "No room"
}

fun LoopSnapshot.under(name: String, beats: Double): String = when (state) {
    LoopState.RECORDING -> if (overdub) name else {
        val bars = ((untilBeat - fromBeat) / 4).toInt().coerceAtLeast(1)
        "Bar ${((beats - fromBeat) / 4).toInt().coerceIn(0, bars - 1) + 1} of $bars"
    }
    LoopState.WAITING -> {
        val left = fromBeat - beats
        if (left > 4) "Starts in ${ceil(left / 4).toInt()} bars" else "Starts on the one"
    }
    LoopState.PLAYING, LoopState.MUTED -> name
    LoopState.SAVING -> "One moment"
    LoopState.NO_ROOM -> "Erase a loop first"
    LoopState.EMPTY -> ""
}

/** One of the four big loops: a shape to tap, and its state in words. A tap on the words opens its settings. */
@Composable
fun LoopPad(
    track: Int,
    ui: TapeUi,
    fm1Ready: Boolean,
    time: SongTime,
    onTap: () -> Unit,
    /** Null leaves the words out, for the small ones beside Play. */
    onWords: (() -> Unit)?,
    modifier: Modifier = Modifier,
    behind: Color = Tomo.Night,
    wordSize: TextUnit = 19.sp,
) {
    val loop = ui.now.loops[track]
    val name = ui.nameOf(track)
    val under by remember(loop, name) { derivedStateOf { loop.under(name, time.beats.doubleValue) } }
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Pressable(onTap, Modifier.weight(1f).fillMaxWidth(), spoken = "Loop ${track + 1}", state = listOf(loop.word(), under).filter { it.isNotEmpty() }.joinToString(", ")) {
            LoopShape(track, loop, Maker.of(loop, ui.now.source, fm1Ready), ui, time, behind, Modifier.matchParentSize())
        }
        val small = wordSize.value < 17
        val words: @Composable () -> Unit = {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Row(Modifier.padding(horizontal = 6.dp), Arrangement.spacedBy((wordSize.value * .35f).dp), Alignment.CenterVertically) {
                    val ink = if (loop.state == LoopState.EMPTY || loop.state == LoopState.MUTED) Tomo.QuietText else Tomo.Text
                    StateMark(loop.state, (wordSize.value * .95f).dp, ink, behind)
                    Line(loop.word(), wordSize, 700, Modifier.weight(1f, fill = false), ink)
                    if (onWords != null) GlyphIcon(Glyph.MORE, (wordSize.value * .95f).dp, Tomo.QuietText, behind)
                }
                if (!small) Line(under, wordSize * .8f, 500, color = Tomo.QuietText)
            }
        }
        if (onWords == null) words() else Pressable(onWords, Modifier.fillMaxWidth(), spoken = "Loop ${track + 1} settings") { words() }
    }
}

@Composable
private fun StateMark(state: LoopState, size: Dp, ink: Color, behind: Color) = when (state) {
    LoopState.PLAYING -> GlyphIcon(Glyph.PLAY, size, ink, behind)
    LoopState.MUTED -> GlyphIcon(Glyph.MUTE, size, ink, behind)
    LoopState.RECORDING -> Spacer(Modifier.size(size).drawBehind { disc(Tomo.Coral, this.size.width / 2, this.size.height / 2, this.size.height * .48f) })
    else -> Unit
}

/** Both outlines at one size, ready to print. They slide apart without being worked out again. */
private class LoopPaths(moment: Float, private val cx: Float, private val cy: Float, private val k: Float, sx: Float, sy: Float) {
    val left = iconOutline(Side.LEFT, moment).moved { x, y -> cx + (x - 128) * k * sx to cy + (y - 128) * k * sy }.toPath()
    val right = iconOutline(Side.RIGHT, moment).moved { x, y -> cx + (x - 128) * k * sx to cy + (y - 128) * k * sy }.toPath()
    val either: Path = Path.combine(PathOperation.Union, left, right)

    fun DrawScope.print(gap: Float, l: Color?, r: Color?, both: Color, grain: Brush?) {
        val d = gap * 62 * k
        if (l != null) translate(-d) { print(left, l, grain) }
        if (r != null) translate(d) { print(right, r, grain) }
        if (l != null && r != null) translate(-d) { clipPath(left) { translate(2 * d) { print(right, both, grain) } } }
    }

    fun DrawScope.outline(l: Boolean, r: Boolean, color: Color, width: Float) {
        val dotted = Stroke(width, cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(width * .4f, width * 3)))
        if (l) drawPath(left, color, style = dotted)
        if (r) drawPath(right, color, style = dotted)
    }
}

private const val STRIPES = 15

@Composable
private fun LoopShape(track: Int, loop: LoopSnapshot, maker: Maker, ui: TapeUi, time: SongTime, behind: Color, modifier: Modifier) {
    val grain = LocalGrain.current
    val less = LocalLessMotion.current
    val measurer = rememberTextMeasurer()
    // Each change of state lands with a little bounce.
    val land = remember { Animatable(1f) }
    LaunchedEffect(loop.state) {
        if (less) return@LaunchedEffect
        land.snapTo(.86f)
        land.animateTo(1f, spring(dampingRatio = .35f, stiffness = 380f))
    }
    val now = ui.now
    val peaks = loop.peaks
    val stripes = remember(peaks, loop.state) { peaks?.let(::stripesOf) }
    Spacer(
        modifier.drawWithCache {
            val z = minOf(size.height / .85f, size.width / .96f)
            val solo = maker != Maker.BOTH
            val cx = size.width / 2 + if (solo) (if (maker == Maker.FM1) -29 else 29) * z / 256 else 0f
            // Never far above its words, however tall the room is.
            val cy = maxOf(size.height / 2, size.height - z * .5f)
            val moment = (track + 1) * 5.3f + 1
            val muted = loop.state == LoopState.MUTED
            val waiting = loop.state == LoopState.WAITING
            val oy = if (muted) cy + z * .19f else cy
            val paths = LoopPaths(moment, cx, oy, z / 256 * if (waiting) .84f else 1f, if (muted) 1.08f else 1f, if (muted) .56f else 1f)
            fun shade(color: Color) = when {
                muted -> mix(color, behind, .62f)
                waiting -> mix(color, behind, .7f)
                else -> color
            }
            val l = if (maker.phone) shade(Tomo.Coral) else null
            val r = if (maker.fm1) shade(Tomo.Mint) else null
            val gold = if (waiting) behind else shade(Tomo.Gold)
            val clip = if (l != null && r != null) paths.either else if (l != null) paths.left else paths.right
            val wide = z * if (solo) .36f else .56f
            val countStyle = words((z * .36f / density / fontScale).sp, 900)
            val middle = Offset(size.width / 2, oy)
            onDrawBehind {
                val beats = time.beats.doubleValue
                val on = squeeze(time.beat.floatValue).takeIf { !less && now.playing && loop.state == LoopState.PLAYING } ?: 0f
                val s = land.value
                val past = now.progressOf(loop, beats)
                scale(s * (1 + .035f * on), s * (1 - .03f * on), middle) {
                    with(paths) {
                        when (loop.state) {
                            LoopState.EMPTY, LoopState.NO_ROOM -> outline(maker.phone, maker.fm1, mix(Tomo.QuietText, behind, .45f), maxOf(2.2.dp.toPx(), z * .009f))
                            LoopState.WAITING -> print(if (solo) 0f else .95f, l, r, gold, grain)
                            LoopState.RECORDING -> print(if (solo || loop.overdub) 0f else .62f * (1 - past), l, r, gold, grain)
                            LoopState.PLAYING, LoopState.MUTED, LoopState.SAVING -> print(0f, l, r, gold, grain)
                        }
                    }
                    if (loop.state == LoopState.EMPTY) glyph(Glyph.PLUS, size.width / 2, cy, z * .2f, Tomo.Text, behind)
                    if (stripes != null && loop.state != LoopState.EMPTY && loop.state != LoopState.WAITING && loop.state != LoopState.NO_ROOM) {
                        val recording = loop.state == LoopState.RECORDING && !loop.overdub
                        val draw: DrawScope.() -> Unit = {
                            for (i in 0 until STRIPES) {
                                val at = i / (STRIPES - 1f)
                                val gone = if (now.playing) at <= past else false
                                if (recording && !gone) continue
                                val w = wide / STRIPES * .56f
                                val h = maxOf(w, z * if (muted) .035f else .07f + .3f * stripes[i])
                                bar(if (gone) Tomo.Ink else Tomo.Ink.copy(alpha = .36f), size.width / 2 - wide / 2 + at * wide - w / 2, oy - h / 2, w, h, w / 2)
                            }
                        }
                        if (recording) draw() else clipPath(clip) { draw() }
                    }
                    if (waiting) {
                        val left = ceil(loop.fromBeat - beats).toInt().coerceAtLeast(1)
                        if (left <= 4) drawWord(measurer.oneLine("$left", countStyle, z), size.width / 2, cy) else glyph(Glyph.MORE, size.width / 2, cy, z * .2f, Tomo.Text, behind)
                    }
                }
            }
        },
    )
}

/** Fifteen stripes from the engine's finer picture, with the loudest as tall as it may be. */
private fun stripesOf(peaks: FloatArray): FloatArray {
    val most = peaks.max().coerceAtLeast(.02f)
    return FloatArray(STRIPES) { i ->
        val from = i * peaks.size / STRIPES
        val until = ((i + 1) * peaks.size / STRIPES).coerceAtLeast(from + 1)
        (from until until).maxOf { peaks[it] } / most
    }
}
