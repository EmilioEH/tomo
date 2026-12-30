package com.emilioeh.tomo.ui.theme

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import com.emilioeh.tomo.fxsample.SLIDERS

/** Small symbols, drawn from the icon's own shapes (docs/design/source/parts.js). */
enum class Glyph {
    PICK, PLAY, PAUSE, STOP, LOCK, SOUND, MUTE, NOTE, BACK, PLUS, MINUS, CLOSE, CHECK, MORE,
    TAPE, FX, FM, MIC, FILE, PADS, KEYS, UNDO, LAYER, SAVE, SHARE, MIX, PEN, GROOVE, NEXT, IDEA, SLIDERS, PHONE, MARKS,
}

private val GROOVE = listOf("x..x", ".xx.", "x.x.")

/** [cut] is the color behind it, for the holes. */
fun DrawScope.glyph(which: Glyph, x: Float, y: Float, tall: Float, color: Color, cut: Color) {
    val u = tall / 24
    fun block(a: Float, b: Float, w: Float, h: Float, r: Float) = bar(color, x + a * u, y + b * u, w * u, h * u, r * u)
    fun dot(a: Float, b: Float, r: Float, c: Color = color) = disc(c, x + a * u, y + b * u, r * u)
    fun line(width: Float, vararg p: Float) {
        val path = Path()
        for (i in p.indices step 2) if (i == 0) path.moveTo(x + p[0] * u, y + p[1] * u) else path.lineTo(x + p[i] * u, y + p[i + 1] * u)
        drawPath(path, color, style = Stroke(width * u, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
    fun arc(a: Float, b: Float, r: Float, from: Float, sweep: Float, width: Float) =
        drawArc(color, from, sweep, false, Offset(x + (a - r) * u, y + (b - r) * u), Size(2 * r * u, 2 * r * u), style = Stroke(width * u, cap = StrokeCap.Round))
    when (which) {
        Glyph.PICK -> drawPath(pick(x, y + 1.2f * u, 11.5f * u), color)
        Glyph.PLAY -> drawPath(pick(x + .5f * u, y, 10.5f * u, 90f), color)
        Glyph.STOP -> block(-8f, -8f, 16f, 16f, 4f)
        Glyph.LOCK -> {
            val shackle = Path().apply {
                moveTo(x - 5 * u, y + u)
                lineTo(x - 5 * u, y - 3.4f * u)
                arcTo(androidx.compose.ui.geometry.Rect(Offset(x, y - 3.4f * u), 5 * u), 180f, 180f, false)
                lineTo(x + 5 * u, y + u)
            }
            drawPath(shackle, color, style = Stroke(2.6f * u, cap = StrokeCap.Round, join = StrokeJoin.Round))
            block(-9f, -1.5f, 18f, 13f, 5f)
            dot(0f, 5f, 2f, cut)
        }
        Glyph.SOUND -> {
            val horn = Path().apply {
                moveTo(x - 11 * u, y - 4 * u); lineTo(x - 6 * u, y - 4 * u); lineTo(x, y - 9 * u); lineTo(x, y + 9 * u)
                lineTo(x - 6 * u, y + 4 * u); lineTo(x - 11 * u, y + 4 * u); close()
            }
            drawPath(horn, color)
            drawPath(horn, color, style = Stroke(1.6f * u, join = StrokeJoin.Round))
            for (r in floatArrayOf(5.5f, 10f)) arc(1f, 0f, r, -45.8f, 91.6f, 2.3f)
        }
        Glyph.MUTE -> {
            val horn = Path().apply {
                moveTo(x - 11 * u, y - 4 * u); lineTo(x - 6 * u, y - 4 * u); lineTo(x, y - 9 * u); lineTo(x, y + 9 * u)
                lineTo(x - 6 * u, y + 4 * u); lineTo(x - 11 * u, y + 4 * u); close()
            }
            drawPath(horn, color)
            drawPath(horn, color, style = Stroke(1.6f * u, join = StrokeJoin.Round))
            line(2.4f, 5f, -4f, 12f, 4f); line(2.4f, 12f, -4f, 5f, 4f)
        }
        Glyph.PAUSE -> { block(-8f, -9f, 6f, 18f, 2.6f); block(2f, -9f, 6f, 18f, 2.6f) }
        Glyph.MARKS -> { dot(-7f, 6f, 4.4f); block(3f, 2f, 8f, 8f, 1.6f); drawPath(pick(x, y - 6 * u, 5.2f * u), color) }
        Glyph.MORE -> { dot(-7f, 0f, 2.5f); dot(0f, 0f, 2.5f); dot(7f, 0f, 2.5f) }
        Glyph.TAPE -> { dot(-6f, -1f, 6.2f); dot(6f, -1f, 6.2f); block(-6f, 3f, 12f, 2.4f, 0f); dot(-6f, -1f, 2.2f, cut); dot(6f, -1f, 2.2f, cut) }
        Glyph.FX -> floatArrayOf(5f, 11f, 18f, 9f, 14f).forEachIndexed { i, h -> block(-11 + i * 4.9f, -h / 2, 3.1f, h, 1.55f) }
        Glyph.FM -> {
            block(-12f, -8f, 24f, 16f, 4.5f)
            bar(cut, x - 3.4f * u, y - 5.6f * u, 6.8f * u, 5.4f * u, 1.6f * u)
            dot(-8f, -3f, 1.9f, cut); dot(8f, -3f, 1.9f, cut)
            for (i in 0 until 6) bar(cut, x + (-9.4f + i * 3.35f) * u, y + 1.8f * u, 2 * u, 4 * u, u)
        }
        Glyph.MIC -> { block(-4.2f, -12f, 8.4f, 15f, 4.2f); arc(0f, -1f, 7.6f, 0f, 180f, 2.4f); line(2.4f, 0f, 7f, 0f, 11f) }
        Glyph.FILE -> { block(-8f, -11f, 16f, 22f, 4f); bar(cut, x - 4.6f * u, y - 4.1f * u, 9.2f * u, 2.2f * u, 1.1f * u); bar(cut, x - 4.6f * u, y + .9f * u, 9.2f * u, 2.2f * u, 1.1f * u) }
        Glyph.PADS -> for (a in floatArrayOf(-5.5f, 5.5f)) for (b in floatArrayOf(-5.5f, 5.5f)) block(a - 4.4f, b - 4.4f, 8.8f, 8.8f, 3.6f)
        Glyph.KEYS -> { block(-11f, -8f, 22f, 16f, 3.6f); for (i in 0 until 3) bar(cut, x + (-7.4f + i * 5.6f) * u, y - 8 * u, 3.4f * u, 9 * u, 1.4f * u) }
        Glyph.UNDO -> { arc(1f, 1f, 7.6f, -143f, 269f, 2.8f); drawPath(pick(x - 6.6f * u, y - 4.8f * u, 4.6f * u, -125f), color) }
        Glyph.LAYER -> { dot(-4f, 3f, 7.4f); drawCircle(color, 7 * u, Offset(x + 4 * u, y - 3 * u), style = Stroke(2.4f * u)) }
        Glyph.SAVE -> { line(2.8f, 0f, -10f, 0f, 3f); drawPath(pick(x, y + 2.4f * u, 5.6f * u, 180f), color); line(2.8f, -9f, 6f, -9f, 10f, 9f, 10f, 9f, 6f) }
        Glyph.SHARE -> { line(2.8f, 0f, -6f, 0f, 6f); drawPath(pick(x, y - 6 * u, 5.4f * u), color); line(2.8f, -9f, 3f, -9f, 10f, 9f, 10f, 9f, 3f) }
        Glyph.MIX -> { line(2.4f, -10f, -5f, 10f, -5f); line(2.4f, -10f, 5f, 10f, 5f); dot(3f, -5f, 4f); dot(-4f, 5f, 4f) }
        Glyph.PEN -> { line(4.6f, -6f, 6f, 6f, -6f); drawPath(pick(x - 8 * u, y + 8 * u, 3.4f * u, -135f), color) }
        Glyph.GROOVE -> for (row in 0 until 3) for (column in 0 until 4) dot(-10.5f + column * 7, -7f + row * 7, if (GROOVE[row][column] == 'x') 3f else 1.35f)
        Glyph.NOTE -> { dot(-4f, 7f, 4.4f); line(2.8f, -.8f, 7f, -.8f, -10f, 7f, -7f) }
        Glyph.BACK -> line(3.2f, 4f, -8f, -4f, 0f, 4f, 8f)
        Glyph.NEXT -> line(3.2f, -4f, -8f, 4f, 0f, -4f, 8f)
        Glyph.PLUS -> { block(-1.7f, -9f, 3.4f, 18f, 1.7f); block(-9f, -1.7f, 18f, 3.4f, 1.7f) }
        Glyph.MINUS -> block(-9f, -1.7f, 18f, 3.4f, 1.7f)
        Glyph.CLOSE -> { line(3.2f, -6f, -6f, 6f, 6f); line(3.2f, 6f, -6f, -6f, 6f) }
        Glyph.CHECK -> line(3.4f, -7f, 0f, -2f, 6f, 8f, -6f)
        Glyph.SLIDERS -> for ((a, b) in listOf(-8f to 3f, 0f to -4f, 8f to 5f)) { line(2.6f, a, -10f, a, 10f); block(a - 4, b - 3, 8f, 6f, 3f) }
        Glyph.PHONE -> { block(-7f, -11f, 14f, 22f, 3.5f); bar(cut, x - 4.6f * u, y - 8 * u, 9.2f * u, 14 * u, u) }
        Glyph.IDEA -> {
            dot(0f, -2f, 6.2f)
            block(-3.2f, 3.2f, 6.4f, 5f, 1.8f)
            block(-2.4f, 9.2f, 4.8f, 2f, 1f)
            dot(0f, -2f, 2.2f, cut)
        }
    }
}

/** Says nothing by itself, so whatever holds it needs words. */
@Composable
fun GlyphIcon(which: Glyph, size: Dp, color: Color, cut: Color = Tomo.Night, modifier: Modifier = Modifier) =
    Spacer(modifier.size(size).drawBehind { glyph(which, this.size.width / 2, this.size.height / 2, this.size.height, color, cut) })
