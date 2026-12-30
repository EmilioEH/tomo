package com.emilioeh.tomo.ui.theme

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp

/** Small symbols, drawn from the icon's own shapes (docs/design/source/parts.js). */
enum class Glyph {
    PICK, PLAY, STOP, LOCK, SOUND, NOTE, BACK, PLUS, MINUS, CLOSE, CHECK,
    TAPE, MIX, FM1, PAUSE, MUTE, MIC, FILE, PHONE, UNDO, LAYER, MORE, KEYS, PADS, SAVE, SHARE, USB,
}

/** [cut] is the color behind it, for the holes. */
fun DrawScope.glyph(which: Glyph, x: Float, y: Float, tall: Float, color: Color, cut: Color) {
    val u = tall / 24
    fun block(a: Float, b: Float, w: Float, h: Float, r: Float, c: Color = color) = bar(c, x + a * u, y + b * u, w * u, h * u, r * u)
    fun dot(a: Float, b: Float, r: Float, c: Color = color) = disc(c, x + a * u, y + b * u, r * u)
    fun line(width: Float, vararg p: Float, c: Color = color) {
        val path = Path()
        for (i in p.indices step 2) if (i == 0) path.moveTo(x + p[0] * u, y + p[1] * u) else path.lineTo(x + p[i] * u, y + p[i + 1] * u)
        drawPath(path, c, style = Stroke(width * u, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
    fun arc(a: Float, b: Float, r: Float, from: Float, sweep: Float, width: Float) =
        drawArc(color, from, sweep, false, Offset(x + (a - r) * u, y + (b - r) * u), Size(2 * r * u, 2 * r * u), style = Stroke(width * u, cap = StrokeCap.Round))
    fun horn() {
        val horn = Path().apply {
            moveTo(x - 11 * u, y - 4 * u); lineTo(x - 6 * u, y - 4 * u); lineTo(x, y - 9 * u); lineTo(x, y + 9 * u)
            lineTo(x - 6 * u, y + 4 * u); lineTo(x - 11 * u, y + 4 * u); close()
        }
        drawPath(horn, color)
        drawPath(horn, color, style = Stroke(1.6f * u, join = StrokeJoin.Round))
    }
    when (which) {
        Glyph.PICK -> drawPath(pick(x, y + 1.2f * u, 11.5f * u), color)
        Glyph.PLAY -> drawPath(pick(x + .5f * u, y, 10.5f * u, 90f), color)
        Glyph.STOP -> block(-8f, -8f, 16f, 16f, 4f)
        Glyph.PAUSE -> { block(-8f, -9f, 6f, 18f, 2.6f); block(2f, -9f, 6f, 18f, 2.6f) }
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
            horn()
            for (r in floatArrayOf(5.5f, 10f)) arc(1f, 0f, r, -45.8f, 91.6f, 2.3f)
        }
        Glyph.MUTE -> {
            horn()
            line(2.4f, 5f, -4f, 12f, 4f)
            line(2.4f, 12f, -4f, 5f, 4f)
        }
        Glyph.NOTE -> { dot(-4f, 7f, 4.4f); line(2.8f, -.8f, 7f, -.8f, -10f, 7f, -7f) }
        Glyph.BACK -> line(3.2f, 4f, -8f, -4f, 0f, 4f, 8f)
        Glyph.PLUS -> { block(-1.7f, -9f, 3.4f, 18f, 1.7f); block(-9f, -1.7f, 18f, 3.4f, 1.7f) }
        Glyph.MINUS -> block(-9f, -1.7f, 18f, 3.4f, 1.7f)
        Glyph.CLOSE -> { line(3.2f, -6f, -6f, 6f, 6f); line(3.2f, 6f, -6f, -6f, 6f) }
        Glyph.CHECK -> line(3.4f, -7f, 0f, -2f, 6f, 8f, -6f)
        Glyph.TAPE -> {
            dot(-6f, -1f, 6.2f)
            dot(6f, -1f, 6.2f)
            dot(-6f, -1f, 2.2f, cut)
            dot(6f, -1f, 2.2f, cut)
            block(-6f, 3f, 12f, 2.4f, 0f)
        }
        Glyph.MIX -> {
            line(2.4f, -10f, -5f, 10f, -5f)
            line(2.4f, -10f, 5f, 10f, 5f)
            dot(3f, -5f, 4f)
            dot(-4f, 5f, 4f)
        }
        Glyph.FM1 -> {
            block(-12f, -8f, 24f, 16f, 4.5f)
            block(-3.4f, -5.6f, 6.8f, 5.4f, 1.6f, cut)
            dot(-8f, -3f, 1.9f, cut)
            dot(8f, -3f, 1.9f, cut)
            for (i in 0..5) block(-9.4f + i * 3.35f, 1.8f, 2f, 4f, 1f, cut)
        }
        Glyph.MIC -> {
            block(-4.2f, -12f, 8.4f, 15f, 4.2f)
            arc(0f, -1f, 7.6f, 0f, 180f, 2.4f)
            line(2.4f, 0f, 7f, 0f, 11f)
        }
        Glyph.FILE -> {
            block(-8f, -11f, 16f, 22f, 4f)
            line(2.2f, -3.5f, -3f, 3.5f, -3f, c = cut)
            line(2.2f, -3.5f, 2f, 3.5f, 2f, c = cut)
        }
        Glyph.PHONE -> {
            block(-10.5f, -11f, 10f, 22f, 3f)
            block(0.5f, -11f, 10f, 22f, 3f)
        }
        Glyph.UNDO -> {
            arc(1f, 1f, 7.6f, -143.2f, 269.3f, 2.8f)
            drawPath(pick(x - 6.6f * u, y - 4.8f * u, 4.6f * u, -125f), color)
        }
        Glyph.LAYER -> {
            dot(-4f, 3f, 7.4f)
            drawCircle(color, 7f * u, Offset(x + 4f * u, y - 3f * u), style = Stroke(2.4f * u))
        }
        Glyph.MORE -> { dot(-7f, 0f, 2.5f); dot(0f, 0f, 2.5f); dot(7f, 0f, 2.5f) }
        Glyph.KEYS -> {
            block(-11f, -8f, 22f, 16f, 3.6f)
            for (i in 0..2) block(-7.4f + i * 5.6f, -8f, 3.4f, 9f, 1.4f, cut)
        }
        Glyph.PADS -> {
            for (a in floatArrayOf(-5.5f, 5.5f)) {
                for (b in floatArrayOf(-5.5f, 5.5f)) block(a - 4.4f, b - 4.4f, 8.8f, 8.8f, 3.6f)
            }
        }
        Glyph.SAVE -> {
            line(2.8f, 0f, -10f, 0f, 3f)
            drawPath(pick(x, y + 2.4f * u, 5.6f * u, 180f), color)
            line(2.8f, -9f, 6f, -9f, 10f, 9f, 10f, 9f, 6f)
        }
        Glyph.SHARE -> {
            line(2.8f, 0f, -6f, 0f, 6f)
            drawPath(pick(x, y - 6f * u, 5.4f * u, 0f), color)
            line(2.8f, -9f, 3f, -9f, 10f, 9f, 10f, 9f, 3f)
        }
        Glyph.USB -> {
            line(2.6f, 0f, -12f, 0f, -5f)
            block(-5.5f, -5f, 11f, 12f, 3.4f)
            line(3.2f, 0f, 7f, 0f, 12f)
        }
    }
}

/** Says nothing by itself, so whatever holds it needs words. */
@Composable
fun GlyphIcon(which: Glyph, size: Dp, color: Color, cut: Color = Tomo.Night, modifier: Modifier = Modifier) =
    Spacer(modifier.size(size).drawBehind { glyph(which, this.size.width / 2, this.size.height / 2, this.size.height, color, cut) })
