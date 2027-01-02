package com.emilioeh.tomo.ui.parts

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.emilioeh.tomo.tape.dim
import com.emilioeh.tomo.ui.theme.Glyph
import com.emilioeh.tomo.ui.theme.GlyphIcon
import com.emilioeh.tomo.ui.theme.Line
import com.emilioeh.tomo.ui.theme.LocalSizes
import com.emilioeh.tomo.ui.theme.Tomo
import com.emilioeh.tomo.ui.theme.fitsHeight
import com.emilioeh.tomo.ui.theme.lozenge

/** A whole number that he sets: minus, what it is now under its name, and plus. */
@Composable
fun Stepper(
    name: String, shown: String, lessSpoken: String, moreSpoken: String, canLess: Boolean, canMore: Boolean, onLess: () -> Unit, onMore: () -> Unit,
    modifier: Modifier = Modifier, state: String? = null, color: Color = Tomo.Text,
) {
    val air = LocalSizes.current.air
    Row(modifier.drawBehind { drawPath(lozenge(0f, air.toPx(), size.width, size.height - 2 * air.toPx()), Tomo.Control) }, verticalAlignment = Alignment.CenterVertically) {
        val key = Modifier.width(48.dp).fillMaxHeight()
        Pressable({ if (canLess) onLess() }, key.dim(!canLess), spoken = lessSpoken, state = state) { GlyphIcon(Glyph.MINUS, 15.dp, Tomo.Text, Tomo.Control) }
        Column(Modifier.weight(1f).fitsHeight(air + 2.dp), Arrangement.Center, Alignment.CenterHorizontally) {
            Line(name, 12.sp, 600, color = Tomo.QuietText)
            Line(shown, 15.sp, 800, color = color)
        }
        Pressable({ if (canMore) onMore() }, key.dim(!canMore), spoken = moreSpoken, state = state) { GlyphIcon(Glyph.PLUS, 15.dp, Tomo.Text, Tomo.Control) }
    }
}
