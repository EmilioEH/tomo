package com.emilioeh.tomo.ui.theme

import com.emilioeh.tomo.groove.shortened
import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.getTextLayoutResult
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp

fun words(size: TextUnit, weight: Int, color: Color = Tomo.Text) =
    TextStyle(color = color, fontSize = size, fontWeight = FontWeight(weight), fontFamily = Gabarito)

/**
 * One line that gets smaller when it has less than its full width. Tomo's own words always fit like that. A name that he made up
 * may still be too long, and then its end is left out, because nobody can read it any smaller.
 */
fun TextMeasurer.oneLine(text: String, style: TextStyle, maxWidth: Float): TextLayoutResult {
    val full = measure(AnnotatedString(text), style, softWrap = false, maxLines = 1)
    if (full.size.width <= maxWidth) return full
    val smaller = style.fontSize.value * (maxWidth / full.size.width) * .98f
    val least = minOf(style.fontSize.value, SMALLEST / full.layoutInput.density.fontScale)
    if (smaller >= least || text.length <= 2) return measure(AnnotatedString(text), style.copy(fontSize = smaller.coerceAtLeast(1f).sp), softWrap = false, maxLines = 1)
    val small = style.copy(fontSize = least.sp)
    var fits = (text.length * smaller / least).toInt().coerceIn(1, text.length - 1)
    while (true) {
        val cut = measure(AnnotatedString(text.shortened(fits) + if (fits > 1) "…" else ""), small, softWrap = false, maxLines = 1)
        if (cut.size.width <= maxWidth || fits == 1) return cut
        fits--
    }
}

/** The first of [names] that can still be read when it has to fit into [maxWidth], and else the last one, however it fits. */
fun TextMeasurer.firstThatFits(names: List<String>, style: TextStyle, maxWidth: Float): TextLayoutResult {
    for (name in names.dropLast(1).filter { it != names.last() }) {
        val full = measure(AnnotatedString(name), style, softWrap = false, maxLines = 1)
        if (style.fontSize.value * minOf(1f, maxWidth / full.size.width) >= minOf(style.fontSize.value, SMALLEST / full.layoutInput.density.fontScale)) return oneLine(name, style, maxWidth)
    }
    return oneLine(names.last(), style, maxWidth)
}

/** In dp: what he can still read without holding the phone closer. */
private const val SMALLEST = 10f

/** Centered on ([cx], [cy]) by the height of its capitals, as in the approved pictures. */
fun DrawScope.drawWord(measured: TextLayoutResult, cx: Float, cy: Float, color: Color = Color.Unspecified) {
    val size = measured.layoutInput.style.fontSize.toPx()
    drawText(measured, color, topLeft = Offset(cx - measured.size.width / 2f, cy + size * .36f - measured.firstBaseline))
}

@Composable
fun Line(text: String, size: TextUnit, weight: Int, modifier: Modifier = Modifier, color: Color = Tomo.Text) {
    val measurer = rememberTextMeasurer()
    val style = words(LocalSizes.current.words(size), weight, color)
    val now = remember { arrayOfNulls<TextLayoutResult>(1) }
    Spacer(
        modifier
            .semantics {
                this.text = AnnotatedString(text)
                getTextLayoutResult { all -> now[0]?.let(all::add) ?: false }
            }
            // Names what it draws, so that another word or color of the same size is drawn at once.
            .drawBehind { if (text.isNotEmpty()) now[0]?.let { drawText(it, color) } }
            .layout { measurable, constraints ->
                val fit = measurer.oneLine(text, style, if (constraints.hasBoundedWidth) constraints.maxWidth.toFloat() else Float.MAX_VALUE)
                now[0] = fit
                val w = fit.size.width.coerceIn(constraints.minWidth, constraints.maxWidth)
                val h = fit.size.height.coerceIn(constraints.minHeight, constraints.maxHeight)
                val placeable = measurable.measure(Constraints.fixed(w, h))
                layout(w, h) { placeable.place(0, 0) }
            },
    )
}
