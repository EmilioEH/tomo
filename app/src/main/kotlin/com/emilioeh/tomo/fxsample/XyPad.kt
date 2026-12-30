package com.emilioeh.tomo.fxsample

import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.emilioeh.tomo.contracts.XyPreset
import com.emilioeh.tomo.ui.parts.ChoiceItem
import com.emilioeh.tomo.ui.parts.SegmentedChoice
import com.emilioeh.tomo.ui.parts.SoftButton
import com.emilioeh.tomo.ui.theme.Line
import com.emilioeh.tomo.ui.theme.Tomo
import com.emilioeh.tomo.ui.theme.pick

/** 2D X/Y pad controlling phone effects or live FM-1 knobs (hidden when no live knob exists). */
@Composable
fun XyPad(
    x: Float,
    y: Float,
    xLabel: String,
    yLabel: String,
    fm1Mode: Boolean,
    fm1Available: Boolean,
    presets: List<XyPreset>,
    onModeChange: (Boolean) -> Unit,
    onMove: (x: Float, y: Float) -> Unit,
    onSavePreset: () -> Unit,
    onApplyPreset: (XyPreset) -> Unit,
    modifier: Modifier = Modifier,
) {
    val currentMove by rememberUpdatedState(onMove)
    val clampedX = x.coerceIn(0f, 1f)
    val clampedY = y.coerceIn(0f, 1f)

    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Line("X/Y pad", 17.sp, 800, Modifier.weight(1f))
            SoftButton("Save set", onSavePreset, textSize = 14.sp, spoken = "Save X/Y set")
        }

        if (fm1Available) {
            SegmentedChoice(
                items = listOf(
                    ChoiceItem("Phone sound", spoken = "X/Y controls phone sound"),
                    ChoiceItem("FM-1 knobs", spoken = "X/Y controls FM-1 knobs"),
                ),
                selectedIndex = if (fm1Mode) 1 else 0,
                onSelect = { onModeChange(it == 1) },
                color = if (fm1Mode) Tomo.Mint else Tomo.Violet,
                modifier = Modifier.fillMaxWidth(),
                textSize = 14.sp,
            )
        }

        Box(
            Modifier
                .fillMaxWidth()
                .height(140.dp)
                .background(Tomo.DimViolet, RoundedCornerShape(28.dp))
                .semantics { contentDescription = "X/Y pad, $xLabel across, $yLabel up and down" }
                .pointerInput(Unit) {
                    detectTapGestures { offset ->
                        val w = size.width.toFloat().coerceAtLeast(1f)
                        val h = size.height.toFloat().coerceAtLeast(1f)
                        currentMove((offset.x / w).coerceIn(0f, 1f), (1f - offset.y / h).coerceIn(0f, 1f))
                    }
                }
                .pointerInput(Unit) {
                    detectDragGestures { change, _ ->
                        change.consume()
                        val w = size.width.toFloat().coerceAtLeast(1f)
                        val h = size.height.toFloat().coerceAtLeast(1f)
                        currentMove((change.position.x / w).coerceIn(0f, 1f), (1f - change.position.y / h).coerceIn(0f, 1f))
                    }
                }
                .drawBehind {
                    val px = clampedX * size.width
                    val py = (1f - clampedY) * size.height
                    drawLine(Tomo.Line, Offset(px, 0f), Offset(px, size.height), strokeWidth = 2f)
                    drawLine(Tomo.Line, Offset(0f, py), Offset(size.width, py), strokeWidth = 2f)
                    drawPath(pick(px, py, 14.dp.toPx(), 0f), if (fm1Mode) Tomo.Mint else Tomo.Gold)
                }
                .padding(12.dp),
        ) {
            Line(yLabel, 13.sp, 700, Modifier.align(Alignment.TopStart), Tomo.QuietText)
            Line(xLabel, 13.sp, 700, Modifier.align(Alignment.BottomEnd), Tomo.QuietText)
        }

        if (presets.isNotEmpty()) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                presets.take(4).forEach { preset ->
                    SoftButton(
                        label = preset.name,
                        onClick = { onApplyPreset(preset) },
                        modifier = Modifier.weight(1f),
                        textSize = 13.sp,
                        spoken = "Use X/Y set ${preset.name}",
                    )
                }
            }
        }
    }
}
