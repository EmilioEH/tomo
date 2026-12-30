package com.emilioeh.tomo.tape

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.emilioeh.tomo.audio.tape.LoopState
import com.emilioeh.tomo.audio.tape.RecordSource
import com.emilioeh.tomo.ui.parts.Choice
import com.emilioeh.tomo.ui.parts.Choices
import com.emilioeh.tomo.ui.parts.HoldButton
import com.emilioeh.tomo.ui.parts.Pressable
import com.emilioeh.tomo.ui.parts.SoftButton
import com.emilioeh.tomo.ui.parts.StringSlider
import com.emilioeh.tomo.ui.theme.Glyph
import com.emilioeh.tomo.ui.theme.Line
import com.emilioeh.tomo.ui.theme.LocalGrain
import com.emilioeh.tomo.ui.theme.PairOutline
import com.emilioeh.tomo.ui.theme.Side
import com.emilioeh.tomo.ui.theme.Tomo
import com.emilioeh.tomo.ui.theme.iconOutline
import com.emilioeh.tomo.ui.theme.mix
import com.emilioeh.tomo.ui.theme.pebble
import com.emilioeh.tomo.ui.theme.print
import com.emilioeh.tomo.ui.theme.toPath
import com.emilioeh.tomo.ui.theme.toPaths

/** Everything about the chosen loop that is not a tap on it. */
@Composable
fun LoopSettings(model: TapeModel, ui: TapeUi, fm1Ready: Boolean, keysPlaySounds: Boolean, modifier: Modifier = Modifier, behind: Color = Tomo.Panel) = Column(modifier, Arrangement.spacedBy(12.dp)) {
    val loop = ui.loop
    val there = loop.bars > 0
    if (fm1Ready) {
        Column {
            Label("Record from")
            if (keysPlaySounds) Line("Your sounds, while the FM-1's keys play them", 14.sp, 500, color = Tomo.QuietText)
            else SourceRow(ui.now.source, model::recordFrom, behind)
        }
    }
    SoftButton(
        if (loop.overdub) "Stop adding" else "Add a layer", { model.setLayer(!loop.overdub) },
        Modifier.fillMaxWidth().dim(!there), on = loop.overdub, fill = if (loop.overdub) Tomo.Coral else Tomo.Control, glyph = Glyph.LAYER,
    )
    SoftButton("Undo last take", model::undo, Modifier.fillMaxWidth().dim(!loop.canUndo), glyph = Glyph.UNDO)
    Column {
        Label("Loudness")
        var moving by remember { mutableStateOf<Float?>(null) }
        // The engine answers a moment later, so the slider shows the finger until then.
        if (moving != null && kotlin.math.abs(moving!! - loop.volume) < .004f) moving = null
        StringSlider(moving ?: loop.volume, { moving = it; model.setVolume(it) }, "Loudness of loop ${ui.chosen + 1}", Modifier.fillMaxWidth())
    }
    val lengths = lengthChoices(ui.now.loopBars)
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Label("Length")
        Choices(lengths.map { (_, bars) -> Choice(if (bars == 1) "1 bar" else "$bars bars") }, lengths.indexOfFirst { it.first == loop.times }, { model.setLength(lengths[it].first) }, Modifier.fillMaxWidth())
    }
    HoldButton("Hold to erase", model::erase, Modifier.fillMaxWidth().dim(!there && loop.state != LoopState.RECORDING), line = mix(Tomo.Coral, behind, .35f))
}

/** Nothing to do there right now. It can still be read. */
internal fun Modifier.dim(on: Boolean): Modifier = if (on) alpha(.45f) else this

@Composable
private fun Label(text: String) = Line(text, 16.sp, 700, color = Tomo.QuietText)

@Composable
private fun SourceRow(source: RecordSource, onSource: (RecordSource) -> Unit, behind: Color) = Row(Modifier.fillMaxWidth()) {
    listOf(Triple(RecordSource.FM1_AND_SAMPLER, "Both", Maker.BOTH), Triple(RecordSource.SAMPLER_ONLY, "Phone", Maker.PHONE), Triple(RecordSource.FM1_ONLY, "FM-1", Maker.FM1)).forEach { (which, word, maker) ->
        val on = which == source
        val grain = LocalGrain.current
        Pressable({ onSource(which) }, Modifier.weight(1f).height(96.dp).semantics { selected = on }, spoken = word) {
            Spacer(
                Modifier.matchParentSize().drawWithCache {
                    val back = pebble(Side.LEFT, 2f, size.width / 2, size.height / 2, minOf(size.width, 78.dp.toPx()), size.height)
                    val z = 58.dp.toPx()
                    val shift = if (maker == Maker.BOTH) 0f else if (maker == Maker.PHONE) 29 * z / 256 else -29 * z / 256
                    fun shape(side: Side) = iconOutline(side, Float.NaN).moved { x, y -> size.width / 2 + shift + (x - 128) * z / 256 to size.height * .38f + (y - 128) * z / 256 }
                    fun ink(color: Color) = if (on) color else mix(color, behind, .35f)
                    val pair = PairOutline(shape(Side.LEFT), shape(Side.RIGHT))
                    val both = if (maker == Maker.BOTH) pair.toPaths() else null
                    val one = if (maker == Maker.PHONE) pair.left.toPath() else pair.right.toPath()
                    onDrawBehind {
                        if (on) drawPath(back, Tomo.Control)
                        if (both != null) print(both, ink(Tomo.Coral), ink(Tomo.Mint), ink(Tomo.Gold), grain) else print(one, ink(if (maker == Maker.PHONE) Tomo.Coral else Tomo.Mint), grain)
                    }
                },
            )
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Spacer(Modifier.size(58.dp))
                Line(word, 15.sp, 700, color = if (on) Tomo.Text else Tomo.QuietText)
            }
        }
    }
}
