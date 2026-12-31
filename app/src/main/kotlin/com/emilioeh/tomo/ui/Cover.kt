package com.emilioeh.tomo.ui

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import com.emilioeh.tomo.contracts.GroovePart
import com.emilioeh.tomo.contracts.JamKey
import com.emilioeh.tomo.contracts.RecordingDoc
import com.emilioeh.tomo.contracts.SessionSummary
import com.emilioeh.tomo.groove.color
import com.emilioeh.tomo.ui.theme.GRAIN
import com.emilioeh.tomo.ui.theme.LocalGrain
import com.emilioeh.tomo.ui.theme.PairPaths
import com.emilioeh.tomo.ui.theme.Tomo
import com.emilioeh.tomo.ui.theme.grainBrush
import com.emilioeh.tomo.ui.theme.iconPair
import com.emilioeh.tomo.ui.theme.jpegOf
import com.emilioeh.tomo.ui.theme.mix
import com.emilioeh.tomo.ui.theme.pick
import com.emilioeh.tomo.ui.theme.print
import com.emilioeh.tomo.ui.theme.toPaths
import com.emilioeh.tomo.ui.theme.turned
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** All that a cover is drawn from, so a song always has the same one, and another when its tracks, key or tempo change. */
data class CoverLook(val tracks: List<GroovePart>, val key: JamKey?, val bpm: Double) {
    constructor(song: SessionSummary) : this(song.tracks, song.key, song.bpm)
    constructor(recording: RecordingDoc) : this(recording.tracks, recording.key, recording.bpm)

    /** One for each track. The second bass is a lighter blue, as everywhere. */
    val colors: List<Color> = tracks.mapIndexed { i, kind -> mix(kind.color, Color.White, minOf(tracks.take(i).count { it == kind } * .34f, .7f)) }
}

/** Tomo's two shapes in the colors of the first two tracks. The key colors what is behind them, the tempo sets how they stand, and every other track is a small pick around them. */
private class CoverPaths(look: CoverLook, val side: Float) {
    private val fifth = look.key?.let { it.root * 7 % 12 } ?: 0
    val behind = mix(Tomo.Rhythm.turned(fifth * 30f), Tomo.Night, if (look.key?.minor == true) .72f else .5f)
    val glow = mix(behind, Tomo.Rhythm.turned(fifth * 30f + 40), .35f)
    val colors = look.colors
    /** From 0 at 60 to 1 at 180. */
    private val fast = ((look.bpm - 60) / 120).toFloat().coerceIn(0f, 1f)
    val lean = fifth * 37 % 80 - 40f
    val pair: PairPaths = iconPair(1f + fifth * 1.7f + fast * 5, gap = .02f + .16f * (1 - fast)).into(side * .5f, side * .5f, side * (.62f + .1f * fast), side * .56f).toPaths()
    val picks: List<Path> = List((colors.size - 2).coerceIn(0, 6)) { i ->
        val turn = (fifth * 30 + 40 + i * 360f / (colors.size - 2)) * PI.toFloat() / 180
        pick(side * (.5f + .41f * cos(turn)), side * (.5f + .41f * sin(turn)), side * .055f, turn * 180 / PI.toFloat() + 90)
    }
}

private fun DrawScope.cover(paths: CoverPaths, grain: Brush?) {
    val side = paths.side
    drawRect(Brush.radialGradient(listOf(paths.glow, paths.behind), Offset(side * .3f, side * .25f), side * .9f))
    val colors = paths.colors
    if (colors.isEmpty()) {
        val line = Stroke(side * .02f)
        drawPath(paths.pair.left, Tomo.QuietText, style = line)
        drawPath(paths.pair.right, Tomo.QuietText, style = line)
    } else {
        val left = colors[0]
        val right = colors.getOrElse(1) { mix(left, Color.White, .45f) }
        rotate(paths.lean) { print(paths.pair, left, right, mix(mix(left, right, .5f), Color.White, .5f), grain) }
    }
    paths.picks.forEachIndexed { i, path -> print(path, colors[i + 2], grain) }
    if (grain != null) drawRect(grain, alpha = GRAIN * .6f, blendMode = androidx.compose.ui.graphics.BlendMode.Overlay)
}

@Composable
fun SongCover(look: CoverLook, side: Dp, modifier: Modifier = Modifier) {
    val grain = LocalGrain.current
    Spacer(
        modifier.size(side).drawWithCache {
            val paths = CoverPaths(look, size.width)
            val edge = Path().apply { addRoundRect(RoundRect(0f, 0f, size.width, size.height, CornerRadius(size.width * .2f))) }
            onDrawBehind { clipPath(edge) { cover(paths, grain) } }
        },
    )
}

/** The same cover as a square picture, for other apps. */
fun coverImage(look: CoverLook, side: Int): ImageBitmap = ImageBitmap(side, side).also { image ->
    CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(image), Size(side.toFloat(), side.toFloat())) { cover(CoverPaths(look, side.toFloat()), grainBrush(2f)) }
}

/** For inside a file. A file without its picture is still his song. */
fun coverJpeg(recording: RecordingDoc): ByteArray? = runCatching { jpegOf(coverImage(CoverLook(recording), 600)) }.getOrNull()
