package com.emilioeh.tomo.fxsample

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.emilioeh.tomo.audio.fx.EchoTime
import com.emilioeh.tomo.audio.fx.FxKnob
import com.emilioeh.tomo.audio.fx.FxPreset
import com.emilioeh.tomo.ui.parts.Pressable
import com.emilioeh.tomo.ui.parts.TallSlider
import com.emilioeh.tomo.ui.parts.fingers
import com.emilioeh.tomo.ui.theme.Glyph
import com.emilioeh.tomo.ui.theme.GlyphIcon
import com.emilioeh.tomo.ui.theme.Line
import com.emilioeh.tomo.ui.theme.LocalGrain
import com.emilioeh.tomo.ui.theme.Side
import com.emilioeh.tomo.ui.theme.Tomo
import com.emilioeh.tomo.ui.theme.mix
import com.emilioeh.tomo.ui.theme.pebble
import com.emilioeh.tomo.ui.theme.print
import com.emilioeh.tomo.ui.theme.widePebble
import kotlin.math.roundToInt

val FxPreset.words: String
    get() = when (this) {
        FxPreset.CLEAN -> "Clean"
        FxPreset.WARM_CASSETTE -> "Warm tape"
        FxPreset.DREAMY_HARP -> "Dreamy harp"
        FxPreset.DUB_ECHO -> "Big echo"
        FxPreset.LO_FI_TOY -> "Toy radio"
    }

val EchoTime.words: String
    get() = when (this) {
        EchoTime.EIGHTH -> "half a beat"
        EchoTime.DOTTED_EIGHTH -> "three quarters of a beat"
        EchoTime.QUARTER -> "beat"
        EchoTime.DOTTED_QUARTER -> "beat and a half"
        EchoTime.HALF -> "two beats"
    }

/** The knobs that have a slider of their own. The rest is one tap further away. */
val SLIDERS = listOf(FxKnob.FILTER, FxKnob.WARMTH, FxKnob.PUNCH, FxKnob.ECHO, FxKnob.SPACE)

/** Five sounds to start from, the X/Y pad and five sliders. [beside] stands next to the heading on the open screen, where there is one. */
@Composable
fun Effects(model: SoundModel, ui: SoundUi, onXy: () -> Unit, onMore: () -> Unit, modifier: Modifier = Modifier, beside: (@Composable () -> Unit)? = null) = Column(modifier) {
    if (beside != null) Row(Modifier.padding(start = 4.dp, bottom = 6.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Line("Effects", 21.sp, 800, Modifier.semantics { heading() })
            Line("On all the phone plays", 14.sp, 500, color = Tomo.QuietText)
        }
        beside()
    }
    Vibes(ui.vibe, model::setVibe, Modifier.fillMaxWidth().weight(70f).heightIn(min = 56.dp))
    XyPad(model, ui, Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 8.dp).weight(200f))
    Row(Modifier.fillMaxWidth().weight(166f)) {
        SLIDERS.forEach { knob ->
            Column(Modifier.weight(1f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                TallSlider(ui.fx.getValue(knob), { model.setFx(knob, it) }, knob.word, Modifier.width(56.dp).weight(1f), Tomo.Gold)
                Line(knob.word, 15.sp, 700, Modifier.padding(top = 4.dp))
            }
        }
    }
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) {
        More("The pad moves", "${ui.x.name}, ${ui.y.name}", "The pad moves ${ui.x.name} and ${ui.y.name}. Change", onXy, Modifier.weight(1f))
        More("Echo repeats every", ui.echoTime.words, "Echo repeats every ${ui.echoTime.words}. Change", onMore, Modifier.weight(1f))
    }
}

@Composable
private fun More(what: String, now: String, spoken: String, onClick: () -> Unit, modifier: Modifier) = Pressable(onClick, modifier, spoken = spoken) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Line(what, 14.sp, 500, color = Tomo.QuietText)
            Line(now, 14.sp, 700)
        }
        GlyphIcon(Glyph.MORE, 15.dp, Tomo.QuietText)
    }
}

@Composable
private fun Vibes(chosen: FxPreset?, onChoose: (FxPreset) -> Unit, modifier: Modifier, size: TextUnit = 15.sp) = Row(modifier) {
    val grain = LocalGrain.current
    FxPreset.entries.forEachIndexed { i, preset ->
        val on = preset == chosen
        Pressable({ onChoose(preset) }, Modifier.weight(1f).fillMaxHeight().semantics { selected = on }, spoken = preset.words) {
            Spacer(
                Modifier.matchParentSize().drawWithCache {
                    val shape = pebble(if (i % 2 == 0) Side.LEFT else Side.RIGHT, i * 5f + 1, this.size.width / 2, this.size.height / 2, this.size.width - 6.dp.toPx(), this.size.height)
                    onDrawBehind { print(shape, if (on) Tomo.Gold else Tomo.DimGold, grain, much = if (on) .17f else .08f) }
                },
            )
            Column(Modifier.padding(horizontal = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                preset.words.split(" ").forEach { Line(it, size, 700, color = if (on) Tomo.Ink else Tomo.Text) }
            }
        }
    }
}

/** One finger moves two things. The pebble is where the finger is. */
@Composable
private fun XyPad(model: SoundModel, ui: SoundUi, modifier: Modifier) {
    val grain = LocalGrain.current
    val px = ui.positionOf(ui.x)
    val py = 1 - ui.positionOf(ui.y)
    // Tomo cannot see where the FM-1's knobs stand, so it shows no place before he has moved them.
    val known = listOf(ui.x, ui.y).all { !it.onFm1 || it.id in ui.fm1Knobs }
    Box(
        modifier
            .fingers(
                onTouch = { _, at, size ->
                    val edge = .1f
                    fun inside(v: Float) = ((v - edge) / (1 - 2 * edge)).coerceIn(0f, 1f)
                    model.moveXy(inside(at.x / size.width), 1 - inside(at.y / size.height))
                },
                onUp = {},
            )
            .semantics {
                contentDescription = "${ui.x.name} and ${ui.y.name}, slide your finger"
                stateDescription = "${ui.x.name} ${(px * 100).roundToInt()}, ${ui.y.name} ${((1 - py) * 100).roundToInt()}"
            }
            .drawWithCache {
                val shape = widePebble(Side.RIGHT, size.width / 2, size.height / 2, size.width, size.height)
                val z = 70.dp.toPx()
                val here = pebble(Side.LEFT, 4f, 0f, 0f, z * .8f, z * .86f)
                val rings = List(7) { mix(Tomo.Gold, Tomo.DimGold, .3f + it * .11f) }
                onDrawBehind {
                    print(shape, Tomo.DimGold, grain, much = .08f)
                    if (known) {
                        val x = size.width * (.1f + .8f * px)
                        val y = size.height * (.1f + .8f * py)
                        clipPath(shape) { rings.forEachIndexed { i, color -> drawCircle(color, (27 + i * 29).dp.toPx(), Offset(x, y), style = Stroke(2.5.dp.toPx())) } }
                        translate(x, y) { print(here, Tomo.Gold, grain) }
                    }
                }
            },
    ) {
        // A word makes room when the finger comes near it.
        fun ink(covered: Boolean) = if (covered && known) Color.Transparent else Tomo.Text
        val between = px in .3f..<.7f
        Line(ui.y.high, 14.sp, 600, Modifier.align(Alignment.TopCenter).padding(top = 14.dp), ink(py < .2f && between))
        Line(ui.y.low, 14.sp, 600, Modifier.align(Alignment.BottomCenter).padding(bottom = 14.dp), ink(py > .72f && between))
        Line(ui.x.low, 14.sp, 600, Modifier.align(Alignment.CenterStart).padding(start = 18.dp), ink(px < .12f && py in .25f..<.75f))
        Line(ui.x.high, 14.sp, 600, Modifier.align(Alignment.CenterEnd).padding(end = 18.dp), ink(px > .88f && py in .25f..<.75f))
    }
}
