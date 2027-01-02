package com.emilioeh.tomo.ui.parts

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.emilioeh.tomo.ui.theme.Glyph
import com.emilioeh.tomo.ui.theme.GlyphIcon
import com.emilioeh.tomo.ui.theme.Line
import com.emilioeh.tomo.ui.theme.LocalGrain
import com.emilioeh.tomo.ui.theme.LocalSizes
import com.emilioeh.tomo.ui.theme.Tomo
import com.emilioeh.tomo.ui.theme.fitsHeight
import com.emilioeh.tomo.ui.theme.lozenge
import com.emilioeh.tomo.ui.theme.print

class Choice(val label: String, val glyph: Glyph? = null, val spoken: String = label, /** A few small words below it. */ val under: String? = null)

/** One of a few, side by side. The chosen one lies on a pebble. [tall] is how it looks; the touch is never lower than 48 dp. */
@Composable
fun Choices(
    choices: List<Choice>,
    chosen: Int,
    onChoose: (Int) -> Unit,
    modifier: Modifier = Modifier,
    color: Color = Tomo.Chosen,
    base: Color = Tomo.Control,
    tall: Dp = 46.dp,
    textSize: TextUnit = 16.sp,
    /** A long word gets more room than a short one. */
    byWord: Boolean = false,
) {
    val grain = LocalGrain.current
    if (byWord) return BoxWithConstraints(modifier) {
        // Each has what a finger needs, and what is left goes to the long words.
        val long = choices.map { (it.label.length - 3).coerceAtLeast(1) }
        val left = (maxWidth - 48.dp * choices.size).coerceAtLeast(0.dp)
        InShares(choices, chosen, onChoose, Modifier.fillMaxWidth(), color, base, tall, textSize, grain, long.map { 48f + left.value * it / long.sum() })
    }
    InShares(choices, chosen, onChoose, modifier, color, base, tall, textSize, grain, choices.map { 1f })
}

@Composable
private fun InShares(choices: List<Choice>, chosen: Int, onChoose: (Int) -> Unit, modifier: Modifier, color: Color, base: Color, tall: Dp, textSize: TextUnit, grain: Brush?, shares: List<Float>) {
    val air = LocalSizes.current.air
    Row(
        modifier.height(maxOf(tall, 48.dp)).drawWithCache {
            val h = minOf(tall.toPx(), size.height - 2 * air.toPx())
            val top = (size.height - h) / 2
            val one = size.width / shares.sum()
            val edge = 3.dp.toPx()
            val back = lozenge(0f, top, size.width, h)
            val on = if (chosen in choices.indices) lozenge(shares.take(chosen).sum() * one + edge, top + edge, shares[chosen] * one - 2 * edge, h - 2 * edge) else null
            onDrawBehind {
                drawPath(back, base)
                on?.let { print(it, color, grain) }
            }
        },
    ) {
        choices.forEachIndexed { i, choice ->
            val ink = if (i == chosen) Tomo.Ink else Tomo.QuietText
            Pressable({ onChoose(i) }, Modifier.weight(shares[i]).fillMaxHeight().semantics { selected = i == chosen }, spoken = choice.spoken) {
                Row(Modifier.padding(horizontal = if (air > 0.dp) 5.dp else 7.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
                    if (choice.glyph != null) GlyphIcon(choice.glyph, (textSize.value * 1.1f).dp, ink, if (i == chosen) color else base)
                    if (choice.under != null) Column(Modifier.fitsHeight(5.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Line(choice.label, textSize, 700, color = ink)
                        Line(choice.under, 12.sp, 500, color = ink)
                    } else if (choice.label.isNotEmpty()) Line(choice.label, textSize, 700, Modifier.weight(1f, fill = false), ink)
                }
            }
        }
    }
}

/** On or off, with a pebble that slides over. */
@Composable
fun Switch(on: Boolean, modifier: Modifier = Modifier, color: Color = Tomo.Mint) {
    val grain = LocalGrain.current
    Box(modifier) {
        Spacer(
            Modifier.padding(0.dp).then(
                Modifier.drawWithCache {
                    val back = lozenge(0f, 0f, size.width, size.height)
                    val knob = com.emilioeh.tomo.ui.theme.pebble(com.emilioeh.tomo.ui.theme.Side.RIGHT, 3f, if (on) size.width * .7f else size.width * .3f, size.height / 2, size.height * .8f, size.height * .8f)
                    onDrawBehind {
                        print(back, if (on) color else Tomo.Line, grain.takeIf { on })
                        drawPath(knob, if (on) Tomo.Ink else Tomo.QuietText)
                    }
                },
            ).matchParentSize(),
        )
    }
}
