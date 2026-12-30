package com.emilioeh.tomo.fxsample

import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.emilioeh.tomo.audio.sampler.SampleEdits
import com.emilioeh.tomo.ui.theme.Tomo
import com.emilioeh.tomo.ui.theme.pick
import kotlin.math.roundToInt
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue

/** Waveform display with draggable 48 dp start and end trim handles. */
@Composable
fun Waveform(
    edits: SampleEdits,
    onTrim: (from: Float, to: Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val bars = remember(edits.sound) { edits.sound.wave(48) }
    val total = edits.sound.frames.coerceAtLeast(1).toFloat()
    val startFrac = (edits.start / total).coerceIn(0f, 1f)
    val endFrac = (edits.end / total).coerceIn(0f, 1f)
    val currentStart by rememberUpdatedState(startFrac)
    val currentEnd by rememberUpdatedState(endFrac)
    val currentOnTrim by rememberUpdatedState(onTrim)
    var widthPx by remember { mutableIntStateOf(1) }

    Box(
        modifier
            .fillMaxWidth()
            .height(92.dp)
            .onSizeChanged { widthPx = it.width.coerceAtLeast(1) }
            .drawBehind {
                val padX = 24.dp.toPx()
                val usableW = (size.width - padX * 2f).coerceAtLeast(1f)
                val barW = usableW / bars.size * 0.6f
                val maxH = size.height * 0.8f
                val cy = size.height / 2f

                val selX0 = padX + startFrac * usableW
                val selX1 = padX + endFrac * usableW
                drawRoundRect(
                    color = Tomo.DimViolet.copy(alpha = 0.55f),
                    topLeft = Offset(selX0, 4.dp.toPx()),
                    size = Size((selX1 - selX0).coerceAtLeast(4f), size.height - 8.dp.toPx()),
                    cornerRadius = CornerRadius(12.dp.toPx(), 12.dp.toPx()),
                )

                bars.forEachIndexed { i, amp ->
                    val frac = i.toFloat() / (bars.size - 1).coerceAtLeast(1)
                    val inside = frac in startFrac..endFrac
                    val h = maxOf(barW, amp * maxH)
                    val x = padX + frac * usableW - barW / 2f
                    drawRoundRect(
                        color = if (inside) Tomo.Coral else Tomo.Line,
                        topLeft = Offset(x, cy - h / 2f),
                        size = Size(barW, h),
                        cornerRadius = CornerRadius(barW / 2f, barW / 2f),
                    )
                }

                // Vertical trim bars at handle positions.
                drawRoundRect(Tomo.Text, Offset(selX0 - 2.dp.toPx(), 6.dp.toPx()), Size(4.dp.toPx(), size.height - 12.dp.toPx()), CornerRadius(2.dp.toPx(), 2.dp.toPx()))
                drawRoundRect(Tomo.Text, Offset(selX1 - 2.dp.toPx(), 6.dp.toPx()), Size(4.dp.toPx(), size.height - 12.dp.toPx()), CornerRadius(2.dp.toPx(), 2.dp.toPx()))
            },
    ) {
        val handlePx = 48.dp
        val handleWidthPx = with(androidx.compose.ui.platform.LocalDensity.current) { handlePx.roundToPx() }
        val startOffset = ((startFrac * (widthPx - handleWidthPx).coerceAtLeast(1))).roundToInt()
        val endOffset = ((endFrac * (widthPx - handleWidthPx).coerceAtLeast(1))).roundToInt()

        Box(
            Modifier
                .offset { IntOffset(startOffset, 0) }
                .size(handlePx)
                .fillMaxHeight()
                .align(Alignment.BottomStart)
                .semantics { contentDescription = "Trim start" }
                .pointerInput(Unit) {
                    detectHorizontalDragGestures { change, dragAmount ->
                        change.consume()
                        val next = (currentStart + dragAmount / widthPx.toFloat()).coerceIn(0f, (currentEnd - 0.02f).coerceAtLeast(0f))
                        currentOnTrim(next, currentEnd)
                    }
                }
                .drawBehind {
                    drawPath(pick(size.width / 2f, size.height - 10.dp.toPx(), 9.dp.toPx(), 0f), Tomo.Text)
                },
        )

        Box(
            Modifier
                .offset { IntOffset(endOffset, 0) }
                .size(handlePx)
                .fillMaxHeight()
                .align(Alignment.BottomStart)
                .semantics { contentDescription = "Trim end" }
                .pointerInput(Unit) {
                    detectHorizontalDragGestures { change, dragAmount ->
                        change.consume()
                        val next = (currentEnd + dragAmount / widthPx.toFloat()).coerceIn((currentStart + 0.02f).coerceAtMost(1f), 1f)
                        currentOnTrim(currentStart, next)
                    }
                }
                .drawBehind {
                    drawPath(pick(size.width / 2f, size.height - 10.dp.toPx(), 9.dp.toPx(), 0f), Tomo.Text)
                },
        )
    }
}
