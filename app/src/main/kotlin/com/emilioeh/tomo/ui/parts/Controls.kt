package com.emilioeh.tomo.ui.parts

import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.emilioeh.tomo.ui.theme.Glyph
import com.emilioeh.tomo.ui.theme.GlyphIcon
import com.emilioeh.tomo.ui.theme.Line
import com.emilioeh.tomo.ui.theme.LocalGrain
import com.emilioeh.tomo.ui.theme.Tomo
import com.emilioeh.tomo.ui.theme.lozenge
import com.emilioeh.tomo.ui.theme.pick
import com.emilioeh.tomo.ui.theme.print
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

/** A tapered string-shaped slider with a pick thumb (`docs/design/source/parts.js`). */
@Composable
fun TaperedSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    label: String,
    color: Color = Tomo.Violet,
    modifier: Modifier = Modifier,
    vertical: Boolean = false,
    spoken: String = label,
) {
    val current by rememberUpdatedState(onValueChange)
    val clamped = value.coerceIn(0f, 1f)
    val pct = (clamped * 100f).roundToInt()
    val grain = LocalGrain.current

    val pointerMod = if (vertical) {
        Modifier
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    val h = size.height.toFloat().coerceAtLeast(1f)
                    current((1f - offset.y / h).coerceIn(0f, 1f))
                }
            }
            .pointerInput(Unit) {
                detectVerticalDragGestures { change, _ ->
                    change.consume()
                    val h = size.height.toFloat().coerceAtLeast(1f)
                    current((1f - change.position.y / h).coerceIn(0f, 1f))
                }
            }
    } else {
        Modifier
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    val w = size.width.toFloat().coerceAtLeast(1f)
                    current((offset.x / w).coerceIn(0f, 1f))
                }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures { change, _ ->
                    change.consume()
                    val w = size.width.toFloat().coerceAtLeast(1f)
                    current((change.position.x / w).coerceIn(0f, 1f))
                }
            }
    }

    val baseModifier = if (vertical) {
        modifier.sizeIn(minWidth = 48.dp, minHeight = 96.dp)
    } else {
        modifier.sizeIn(minWidth = 96.dp, minHeight = 48.dp)
    }

    Spacer(
        baseModifier
            .semantics {
                contentDescription = spoken
                stateDescription = "$pct percent"
                progressBarRangeInfo = ProgressBarRangeInfo(clamped, 0f..1f)
                setProgress { target ->
                    current(target.coerceIn(0f, 1f))
                    true
                }
            }
            .then(pointerMod)
            .drawBehind {
                if (vertical) {
                    val padY = 14.dp.toPx()
                    val cx = size.width / 2f
                    val h = (size.height - padY * 2f).coerceAtLeast(1f)
                    val trackW = 18.dp.toPx()
                    val track = verticalTaper(cx, padY, h, trackW, 1f)
                    val fill = verticalTaper(cx, padY, h, trackW, clamped)
                    print(track, Tomo.Control)
                    if (clamped > 0.005f) print(fill, color, grain)
                    val thumbY = padY + h * (1f - clamped)
                    drawPath(pick(cx, thumbY, trackW * 0.62f, 0f), Tomo.Text)
                } else {
                    val padX = 14.dp.toPx()
                    val cy = size.height / 2f
                    val w = (size.width - padX * 2f).coerceAtLeast(1f)
                    val trackH = 16.dp.toPx()
                    val track = horizontalTaper(padX, cy, w, trackH, 1f)
                    val fill = horizontalTaper(padX, cy, w, trackH, clamped)
                    print(track, Tomo.Control)
                    if (clamped > 0.005f) print(fill, color, grain)
                    val thumbX = padX + w * clamped
                    drawPath(pick(thumbX, cy, trackH * 0.85f, 90f), Tomo.Text)
                }
            },
    )
}

private fun horizontalTaper(startX: Float, cy: Float, width: Float, fullHeight: Float, k: Float): Path = Path().apply {
    val endX = startX + width * k
    val a = 2.5f
    val b = a + (fullHeight / 2f - a) * k
    moveTo(startX, cy - a)
    cubicTo(startX + width * k * 0.4f, cy - a, startX + width * k * 0.7f, cy - b, endX, cy - b)
    arcTo(Rect(endX - b, cy - b, endX + b, cy + b), -90f, 180f, false)
    cubicTo(startX + width * k * 0.7f, cy + b, startX + width * k * 0.4f, cy + a, startX, cy + a)
    arcTo(Rect(startX - a, cy - a, startX + a, cy + a), 90f, 180f, false)
    close()
}

private fun verticalTaper(cx: Float, topY: Float, height: Float, fullWidth: Float, k: Float): Path = Path().apply {
    val bottomY = topY + height
    val endY = bottomY - height * k
    val a = 3f
    val b = a + (fullWidth / 2f - a) * k
    moveTo(cx - a, bottomY)
    cubicTo(cx - a, bottomY - height * k * 0.4f, cx - b, bottomY - height * k * 0.6f, cx - b, endY)
    arcTo(Rect(cx - b, endY - b, cx + b, endY + b), 180f, 180f, false)
    cubicTo(cx + b, bottomY - height * k * 0.6f, cx + a, bottomY - height * k * 0.4f, cx + a, bottomY)
    arcTo(Rect(cx - a, bottomY - a, cx + a, bottomY + a), 0f, 180f, false)
    close()
}

data class ChoiceItem(val label: String, val glyph: Glyph? = null, val spoken: String = label)

/** A segmented lozenge choice. Selected item uses [Tomo.Ink] on [color]. */
@Composable
fun SegmentedChoice(
    items: List<ChoiceItem>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    color: Color = Tomo.Gold,
    modifier: Modifier = Modifier,
    textSize: TextUnit = 15.sp,
) {
    val grain = LocalGrain.current
    Row(
        modifier
            .heightIn(min = 48.dp)
            .drawWithCache {
                val track = lozenge(0f, 0f, size.width, size.height)
                onDrawBehind { print(track, Tomo.Control) }
            }
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        items.forEachIndexed { index, item ->
            val chosen = index == selectedIndex
            val ink = if (chosen) Tomo.Ink else Tomo.QuietText
            Pressable(
                onClick = { onSelect(index) },
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .semantics { selected = chosen },
                spoken = item.spoken,
                state = if (chosen) "Selected" else "Not selected",
            ) {
                Box(
                    Modifier
                        .matchParentSize()
                        .drawWithCache {
                            val pill = lozenge(0f, 0f, size.width, size.height)
                            onDrawBehind { if (chosen) print(pill, color, grain) }
                        },
                )
                Row(
                    Modifier.padding(horizontal = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (item.glyph != null) GlyphIcon(item.glyph, 16.dp, ink, if (chosen) color else Tomo.Control)
                    Line(item.label, textSize, 700, Modifier.weight(1f, fill = false), ink)
                }
            }
        }
    }
}

/** First tap arms and shows [confirmLabel]; second tap runs [onConfirm]. Resets after 4 s. Never shown in Kid Lock. */
@Composable
fun TwoStepButton(
    label: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    modifier: Modifier = Modifier,
    glyph: Glyph? = null,
    fill: Color = Tomo.Control,
    confirmFill: Color = Tomo.Coral,
    textSize: TextUnit = 16.sp,
) {
    var armed by remember { mutableStateOf(false) }
    LaunchedEffect(armed) {
        if (armed) {
            delay(4_000L)
            armed = false
        }
    }
    SoftButton(
        label = if (armed) confirmLabel else label,
        onClick = {
            if (armed) {
                armed = false
                onConfirm()
            } else {
                armed = true
            }
        },
        modifier = modifier,
        fill = if (armed) confirmFill else fill,
        glyph = glyph,
        textSize = textSize,
        spoken = if (armed) confirmLabel else label,
    )
}
