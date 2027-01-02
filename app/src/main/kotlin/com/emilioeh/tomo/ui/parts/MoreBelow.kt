package com.emilioeh.tomo.ui.parts

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.emilioeh.tomo.ui.theme.Tomo
import com.emilioeh.tomo.ui.theme.bar

/**
 * The one way to more, everywhere: it goes on below. While it does, its last line fades into the ground, and at the right edge a
 * thin line shows where he is in it. To stand in front of verticalScroll.
 */
@Composable
fun Modifier.moreBelow(scroll: ScrollState, ground: Color = Tomo.Bar): Modifier = drawWithContent {
    drawContent()
    val most = scroll.maxValue
    if (most <= 0 || most == Int.MAX_VALUE) return@drawWithContent
    val fade = 26.dp.toPx()
    if (scroll.canScrollForward) drawRect(Brush.verticalGradient(listOf(ground.copy(alpha = 0f), ground), size.height - fade, size.height), Offset(0f, size.height - fade), Size(size.width, fade))
    if (scroll.canScrollBackward) drawRect(Brush.verticalGradient(listOf(ground, ground.copy(alpha = 0f)), 0f, fade / 2), Offset.Zero, Size(size.width, fade / 2))
    val long = size.height * size.height / (size.height + most)
    val wide = 3.dp.toPx()
    bar(Tomo.QuietText, size.width + 3.dp.toPx(), (size.height - long) * scroll.value / most, wide, long, wide / 2)
}
