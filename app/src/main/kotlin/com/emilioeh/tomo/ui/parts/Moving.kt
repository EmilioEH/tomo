package com.emilioeh.tomo.ui.parts

import com.emilioeh.tomo.ui.theme.LocalSizes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.emilioeh.tomo.fxsample.MovesModel
import com.emilioeh.tomo.fxsample.MovesUi
import com.emilioeh.tomo.ui.theme.Tomo
import kotlin.math.roundToInt

/** A [TallSlider] that he can record: it moves by itself while the jam goes round, until he takes it. */
@Composable
fun MovingSlider(
    moves: MovesModel, ui: MovesUi, what: String, playing: Boolean, value: Float, onValue: (Float) -> Unit, spoken: String,
    modifier: Modifier = Modifier, color: Color = Tomo.Chosen, fat: Dp = LocalSizes.current.slider,
) {
    val put by rememberUpdatedState(onValue)
    var moved by remember(what) { mutableStateOf<Float?>(null) }
    if (playing && what in ui.moves) LaunchedEffect(what) {
        try {
            while (true) withFrameNanos { moved = moves.now(what)?.let { now -> (now * 200).roundToInt() / 200f } }
        } finally {
            moved = null
        }
    }
    TallSlider(moved ?: value, { moved = null; moves.touch(what, it, value) { back -> put(back) }; put(it) }, spoken, modifier, color, fat) { moves.letGo(what) }
}

/** Records what he does with the sliders next to it, [these], and forgets it again. */
@Composable
fun MovesRow(moves: MovesModel, ui: MovesUi, these: Collection<String>, modifier: Modifier = Modifier, more: @Composable RowScope.() -> Unit = {}) = Row(modifier, Arrangement.spacedBy(6.dp)) {
    SoftButton(
        if (ui.recording) "Recording" else "Record moves", { moves.record(!ui.recording) }, Modifier.weight(1.7f).height(48.dp),
        on = ui.recording, fill = if (ui.recording) Tomo.Record else Tomo.Control, textSize = 15.sp, spoken = if (ui.recording) "Stop recording moves" else "Record moves of the sliders",
    )
    if (ui.hasAny(these)) SoftButton("Forget", { moves.forget(these) }, Modifier.weight(1f).height(48.dp), textSize = 15.sp, spoken = "Forget the moves of these sliders")
    more()
}
