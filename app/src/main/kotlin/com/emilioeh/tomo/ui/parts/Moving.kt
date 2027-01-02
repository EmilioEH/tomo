package com.emilioeh.tomo.ui.parts

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.emilioeh.tomo.fxsample.MovesModel
import com.emilioeh.tomo.fxsample.MovesUi
import com.emilioeh.tomo.tape.dim
import com.emilioeh.tomo.ui.theme.Glyph
import com.emilioeh.tomo.ui.theme.Line
import com.emilioeh.tomo.ui.theme.LocalSizes
import com.emilioeh.tomo.ui.theme.Tomo
import com.emilioeh.tomo.ui.theme.fitsHeight
import kotlin.math.roundToInt

/** A [TallSlider] that he can record: it moves by itself while the jam goes round, until he takes it. */
@Composable
fun MovingSlider(
    moves: MovesModel, ui: MovesUi, what: String, playing: Boolean, value: Float, onValue: (Float) -> Unit, spoken: String,
    modifier: Modifier = Modifier, color: Color = Tomo.Chosen,
) = Goes(moves, ui, what, playing, value, onValue, color) { now, put, ink, up -> TallSlider(now, put, spoken, modifier, ink, up) }

/** The same for where a track stands between left and right. */
@Composable
fun MovingSides(
    moves: MovesModel, ui: MovesUi, what: String, playing: Boolean, value: Float, onValue: (Float) -> Unit, spoken: String,
    modifier: Modifier = Modifier, color: Color = Tomo.Chosen,
) = Goes(moves, ui, what, playing, value, onValue, color) { now, put, ink, up -> SideSlider(now, put, spoken, modifier, ink, onUp = up) }

/** And for any other slider: it gets what it stands at now, where to put it, its color, and what to do when the finger lets go. */
@Composable
fun Moving(
    moves: MovesModel, ui: MovesUi, what: String, playing: Boolean, value: Float, onValue: (Float) -> Unit, color: Color,
    slider: @Composable (now: Float, put: (Float) -> Unit, ink: Color, onUp: () -> Unit) -> Unit,
) = Goes(moves, ui, what, playing, value, onValue, color, slider)

@Composable
private fun Goes(
    moves: MovesModel, ui: MovesUi, what: String, playing: Boolean, value: Float, onValue: (Float) -> Unit, color: Color,
    slider: @Composable (now: Float, put: (Float) -> Unit, ink: Color, onUp: () -> Unit) -> Unit,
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
    // Red while it keeps what he does.
    slider(moved ?: value, { moved = null; moves.touch(what, it, value) { back -> put(back) }; put(it) }, if (what in ui.held) Tomo.Record else color) { moves.letGo(what) }
}

/** Beside the sliders, always in the same place: what the red button does here, and once there are moves of [these], the way back. */
@Composable
fun MovesHelp(moves: MovesModel, ui: MovesUi, these: Collection<String>, modifier: Modifier = Modifier, /** Without words, where there is little room. */ small: Boolean = false) = Row(modifier.height(48.dp), Arrangement.spacedBy(4.dp), Alignment.CenterVertically) {
    if (!ui.canUndo && !ui.hasAny(these)) {
        if (small) return@Row
        Column(Modifier.weight(1f).padding(start = 4.dp).fitsHeight(start = true)) {
            Line("Record keeps what you", 14.sp, 600, color = Tomo.QuietText)
            Line("do with the sliders too", 14.sp, 600, color = Tomo.QuietText)
        }
        return@Row
    }
    SoftButton("", moves::undo, Modifier.width(48.dp).height(48.dp).dim(!ui.canUndo), glyph = Glyph.UNDO, glyphSize = 18.dp, spoken = "Undo the last slider move")
    SoftButton(if (small) "" else "Forget moves", { moves.forget(these) }, (if (small) Modifier.width(48.dp) else Modifier.weight(1f)).height(48.dp).dim(!ui.hasAny(these)), textSize = 14.sp, glyph = Glyph.CLOSE.takeIf { small }, glyphSize = 14.dp, spoken = "Forget the moves of these sliders")
}
