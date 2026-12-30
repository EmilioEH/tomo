package com.emilioeh.tomo.tape

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.emilioeh.tomo.TomoUi
import com.emilioeh.tomo.ui.parts.SoftButton
import com.emilioeh.tomo.ui.theme.Line

/** Compact 4-loop strip displayed beside Play when Unfolded. */
@Composable
fun MiniTapeStrip(
    ui: TomoUi,
    beat: State<Float>,
    onTapTrack: (Int) -> Unit,
    onOpenTape: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Line("Loops", 20.sp, 800, Modifier.weight(1f).semantics { heading() })
            SoftButton("Open", onOpenTape, textSize = 14.sp, spoken = "Open Tape page")
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            for (i in 0 until ui.tape.loops.size) {
                LoopPad(
                    index = i,
                    loop = ui.tape.loops[i],
                    selected = i == ui.selectedTrack,
                    fm1Ready = ui.fm1Ready,
                    beat = beat,
                    onTap = { onTapTrack(i) },
                    modifier = Modifier.weight(1f),
                    compact = true,
                )
            }
        }
    }
}
