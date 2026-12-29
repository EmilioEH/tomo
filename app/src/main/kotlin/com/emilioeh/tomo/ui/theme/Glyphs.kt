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
enum class Glyph { PICK, PLAY, STOP, LOCK, SOUND, NOTE, BACK, PLUS, MINUS, CLOSE, CHECK }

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
        Glyph.NOTE -> { dot(-4f, 7f, 4.4f); line(2.8f, -.8f, 7f, -.8f, -10f, 7f, -7f) }
        Glyph.BACK -> line(3.2f, 4f, -8f, -4f, 0f, 4f, 8f)
        Glyph.PLUS -> { block(-1.7f, -9f, 3.4f, 18f, 1.7f); block(-9f, -1.7f, 18f, 3.4f, 1.7f) }
        Glyph.MINUS -> block(-9f, -1.7f, 18f, 3.4f, 1.7f)
        Glyph.CLOSE -> { line(3.2f, -6f, -6f, 6f, 6f); line(3.2f, 6f, -6f, -6f, 6f) }
        Glyph.CHECK -> line(3.4f, -7f, 0f, -2f, 6f, 8f, -6f)
    }
}

/** Says nothing by itself, so whatever holds it needs words. */
@Composable
fun GlyphIcon(which: Glyph, size: Dp, color: Color, cut: Color = Tomo.Night, modifier: Modifier = Modifier) =
    Spacer(modifier.size(size).drawBehind { glyph(which, this.size.width / 2, this.size.height / 2, this.size.height, color, cut) })
