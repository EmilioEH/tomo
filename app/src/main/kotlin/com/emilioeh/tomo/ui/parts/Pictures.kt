package com.emilioeh.tomo.ui.parts

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.emilioeh.tomo.FASTEST_BPM
import com.emilioeh.tomo.SLOWEST_BPM
import com.emilioeh.tomo.contracts.Chord
import com.emilioeh.tomo.play.Key
import com.emilioeh.tomo.play.Scale
import com.emilioeh.tomo.ui.theme.Tomo
import com.emilioeh.tomo.ui.theme.bar
import com.emilioeh.tomo.ui.theme.disc
import com.emilioeh.tomo.ui.theme.drawWord
import com.emilioeh.tomo.ui.theme.mix
import com.emilioeh.tomo.ui.theme.oneLine
import com.emilioeh.tomo.ui.theme.pick
import com.emilioeh.tomo.ui.theme.words
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

// What a song is, drawn: the small pictures beside the real words.

/** Major is the sun and minor the moon. [r] is how far it reaches. */
fun DrawScope.sunOrMoon(minor: Boolean, x: Float, y: Float, r: Float, color: Color) {
    if (minor) {
        val full = Path().apply { addOval(Rect(Offset(x, y), r * .86f)) }
        val bite = Path().apply { addOval(Rect(Offset(x + r * .42f, y - r * .24f), r * .72f)) }
        drawPath(Path().apply { op(full, bite, PathOperation.Difference) }, color)
        return
    }
    disc(color, x, y, r * .5f)
    for (i in 0 until 8) {
        val turn = i * PI.toFloat() / 4
        drawPath(pick(x + sin(turn) * r * .84f, y - cos(turn) * r * .84f, r * .17f, i * 45f), color)
    }
}

@Composable
fun SunOrMoon(minor: Boolean, size: Dp, color: Color, modifier: Modifier = Modifier) =
    Spacer(modifier.size(size).drawBehind { sunOrMoon(minor, this.size.width / 2, this.size.height / 2, this.size.minDimension / 2, color) })

/** How much a chord wants to go on, from 0 for home to 3. It is what he hears, drawn as how high it stands. */
fun Chord.pull(key: Key): Float {
    val steps = quality.steps.toSet()
    val seventh = 10 in steps
    return when {
        3 in steps && 6 in steps -> 3f
        4 in steps && seventh -> if (1 in steps || 3 in steps || 8 in steps) 3f else 2f
        root == key.root && (3 in steps) == (key.scale == Scale.MINOR) -> 0f
        3 in steps -> 1f
        4 in steps -> .7f
        else -> 1.5f
    }
}

/** A progression as hills: home lies low, and what pulls most stands highest. The one at [now] is bigger. */
fun DrawScope.hills(pulls: List<Float>, x: Float, y: Float, w: Float, h: Float, color: Color, now: Int = -1) {
    if (pulls.isEmpty()) return
    val r = minOf(h * .1f, w / pulls.size * .3f, 7.dp.toPx())
    val each = (w - 2 * r) / (pulls.size - 1).coerceAtLeast(1)
    val points = pulls.mapIndexed { i, pull -> Offset(x + r + i * each, y + h - r * 1.4f - (h - r * 2.8f) * pull / 3f) }
    val line = Path().apply { points.forEachIndexed { i, at -> if (i == 0) moveTo(at.x, at.y) else lineTo(at.x, at.y) } }
    drawPath(line, color, alpha = .8f, style = Stroke(r * .42f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    points.forEachIndexed { i, at -> drawPath(pick(at.x, at.y, if (i == now) r * 1.7f else r), color) }
}

/** The marks of a metronome, from slow to fast. The fast ones stand close together, and the lit ones are where he is. */
fun DrawScope.ticks(bpm: Int, x: Float, y: Float, w: Float, h: Float, color: Color) {
    val at = ((bpm - SLOWEST_BPM) / (FASTEST_BPM - SLOWEST_BPM).toFloat()).coerceIn(0f, 1f)
    val many = 12
    val wide = minOf(4.dp.toPx(), w / many * .3f)
    // Each gap is a little smaller than the one before it.
    val places = (0 until many).runningFold(0f) { sum, i -> sum + 1f - i * .05f }.let { all -> all.take(many).map { it / all[many - 1] } }
    val near = places.indices.minBy { abs(places[it] - at) }
    places.forEachIndexed { i, place ->
        bar(if (abs(i - near) <= 1) color else mix(Tomo.QuietText, Tomo.Control, .45f), x + place * (w - wide), y, wide, h * .68f, wide / 2)
    }
    drawPath(pick(x + at * (w - wide) + wide / 2, y + h * .9f, h * .13f), Tomo.Text)
}

/** Every length that a loop can have, each twice as long as the one before, and the one it has in [color]. */
fun DrawScope.steps(lengths: List<Int>, now: Int, where: Rect, color: Color, measurer: TextMeasurer) {
    val each = where.width / lengths.size
    val gap = 3.dp.toPx()
    val line = 2.dp.toPx()
    lengths.forEachIndexed { i, bars ->
        val on = bars == now
        val ink = if (on) Tomo.Ink else Tomo.Text
        val box = Rect(Offset(where.left + i * each + gap, where.top), Size(each - 2 * gap, where.height))
        drawRoundRect(if (on) color else mix(Tomo.QuietText, Tomo.Control, .78f), box.topLeft, box.size, CornerRadius(10.dp.toPx()))
        val number = measurer.oneLine("$bars", words(20.sp, 800, ink), box.width)
        drawWord(number, box.center.x, box.top + 6.dp.toPx() + number.size.height / 2f)
        // So many bars, in rows of four, like on paper.
        val from = box.top + number.size.height + 10.dp.toPx()
        val high = minOf((box.bottom - 7.dp.toPx() - from) / 4, 14.dp.toPx())
        val wide = (box.width - 10.dp.toPx()) / 4
        if (high > 3 * line) for (bar in 0 until bars) drawRoundRect(ink, Offset(box.left + 5.dp.toPx() + (bar % 4) * wide + line / 2, from + (bar / 4) * high + line / 2), Size(wide - line, high - line), CornerRadius(line), alpha = .6f)
    }
}

/** An octave of a keyboard, every key as wide as the others to the touch. The one at [root] is in [color]. */
fun DrawScope.octave(root: Int, where: Rect, color: Color) {
    val each = where.width / 12
    val line = 1.dp.toPx()
    val round = CornerRadius(4.dp.toPx())
    val black = setOf(1, 3, 6, 8, 10)
    // A white key goes on under the black ones beside it.
    for (i in 0 until 12) if (i !in black) {
        val from = if (i - 1 in black) i - .5f else i.toFloat()
        val until = if (i + 1 in black) i + 1.5f else i + 1f
        drawRoundRect(if (i == root) color else mix(Tomo.Text, Tomo.Control, .22f), Offset(where.left + from * each + line, where.top), Size((until - from) * each - 2 * line, where.height), round)
    }
    for (i in black) {
        drawRoundRect(Tomo.Bar, Offset(where.left + i * each - line, where.top), Size(each + 2 * line, where.height * .62f + line), round)
        drawRoundRect(if (i == root) color else Tomo.Night, Offset(where.left + i * each + line, where.top), Size(each - 2 * line, where.height * .62f), round)
    }
}
