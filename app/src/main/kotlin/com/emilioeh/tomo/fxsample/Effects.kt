package com.emilioeh.tomo.fxsample

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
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
import com.emilioeh.tomo.ui.parts.Choice
import com.emilioeh.tomo.ui.parts.Choices
import com.emilioeh.tomo.ui.parts.Moving
import com.emilioeh.tomo.ui.parts.Pressable
import com.emilioeh.tomo.ui.parts.WideSlider
import com.emilioeh.tomo.ui.parts.fingers
import com.emilioeh.tomo.ui.parts.padShape
import com.emilioeh.tomo.ui.theme.Glyph
import com.emilioeh.tomo.ui.theme.GlyphIcon
import com.emilioeh.tomo.ui.theme.Line
import com.emilioeh.tomo.ui.theme.LocalGrain
import com.emilioeh.tomo.ui.theme.LocalSizes
import com.emilioeh.tomo.ui.theme.Side
import com.emilioeh.tomo.ui.theme.Tomo
import com.emilioeh.tomo.ui.theme.fitsHeight
import com.emilioeh.tomo.ui.theme.mix
import com.emilioeh.tomo.ui.theme.pebble
import com.emilioeh.tomo.ui.theme.print
import kotlin.math.roundToInt

val FxPreset.words: String
    get() = when (this) {
        FxPreset.CLEAN -> "Clean"
        FxPreset.WARM_CASSETTE -> "Warm tape"
        FxPreset.DREAMY_HARP -> "Dreamy harp"
        FxPreset.DUB_ECHO -> "Big echo"
        FxPreset.LO_FI_TOY -> "Toy radio"
        FxPreset.BLOWN_AMP -> "Blown amp"
        FxPreset.OLD_GAME -> "Old game"
    }

/** As it is written in music, and what that is. */
val EchoTime.note: String get() = when (this) { EchoTime.EIGHTH -> "1/8"; EchoTime.DOTTED_EIGHTH -> "1/8."; EchoTime.QUARTER -> "1/4"; EchoTime.DOTTED_QUARTER -> "1/4."; EchoTime.HALF -> "1/2" }
val EchoTime.inBeats: String get() = when (this) { EchoTime.EIGHTH -> "1/2 beat"; EchoTime.DOTTED_EIGHTH -> "3/4 beat"; EchoTime.QUARTER -> "1 beat"; EchoTime.DOTTED_QUARTER -> "1 1/2"; EchoTime.HALF -> "2 beats" }

/** The knobs that have a slider of their own. The rest is one tap further away. */
val SLIDERS = listOf(FxKnob.FILTER, FxKnob.DIRT, FxKnob.WARMTH, FxKnob.PUNCH, FxKnob.ECHO, FxKnob.SPACE)

/** What a knob for the whole song does, in a word or two. */
private fun FxKnob.says(value: Float): String {
    fun of(none: String, little: String, much: String) = if (value < .01f) none else if (value < .5f) little else much
    return when (this) {
        FxKnob.FILTER -> if (value < .49f) "muffled" else if (value > .51f) "thin" else "off"
        FxKnob.DIRT -> of("clean", "a bit rough", "rough")
        FxKnob.WARMTH -> of("plain", "a bit warm", "warm")
        FxKnob.PUNCH -> of("off", "a bit punchy", "punchy")
        FxKnob.ECHO -> of("no echo", "a bit of echo", "echo")
        else -> of("no room", "small room", "big room")
    }
}

/** Some sounds to start from, and then the sliders, or the pad for one finger. [named] says what all of it is for where nothing else does. */
@Composable
fun Effects(model: SoundModel, ui: SoundUi, moves: MovesUi, playing: Boolean, onXy: () -> Unit, onMore: () -> Unit, modifier: Modifier = Modifier, named: Boolean = false) = Column(modifier, Arrangement.spacedBy(7.dp)) {
    val closed = LocalSizes.current.air > 0.dp
    var pad by rememberSaveable { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        if (named) Line("Effects on the whole song", 17.sp, 800, Modifier.weight(1f).padding(start = 4.dp).semantics { heading() }, Tomo.Gold)
        Choices(listOf(Choice("Sliders"), Choice("XY pad", spoken = "XY pad, one finger for two effects")), if (pad) 1 else 0, { pad = it == 1 }, Modifier.weight(1f), color = Tomo.Gold, tall = 46.dp, textSize = 15.sp)
    }
    Vibes(ui.vibe, model::setVibe, Modifier.fillMaxWidth().height(if (closed) 52.dp else 54.dp))
    if (pad) {
        XyPad(model, ui, Modifier.fillMaxWidth().weight(1f))
        return@Column More("The pad moves", "${ui.x.name}, ${ui.y.name}", "The pad moves ${ui.x.name} and ${ui.y.name}. Change", onXy, Modifier.fillMaxWidth())
    }
    Column(Modifier.fillMaxWidth().weight(1f), Arrangement.spacedBy(5.dp, Alignment.CenterVertically)) {
        SLIDERS.chunked(2).forEach { some ->
            Row(Modifier.fillMaxWidth().weight(1f, fill = false).heightIn(max = 76.dp), Arrangement.spacedBy(14.dp)) {
                some.forEach { knob ->
                    Moving(model.moves, moves, knob.id, playing, ui.fx.getValue(knob), { model.setFx(knob, it) }, Tomo.Gold) { now, put, ink, up ->
                        WideSlider(knob.word, knob.says(now), now, put, knob.word, Modifier.weight(1f).fillMaxHeight(), ink, rest = knob.start, twoWays = knob == FxKnob.FILTER, onUp = up)
                    }
                }
            }
        }
    }
    More("More effects", "Distortion type, Delay time, Resonance", "More effects: ${ui.dirtKind.word}, delay time ${ui.echoTime.note}, resonance", onMore, Modifier.fillMaxWidth())
}

@Composable
private fun More(what: String, now: String, spoken: String, onClick: () -> Unit, modifier: Modifier) = Pressable(onClick, modifier, spoken = spoken) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
        Column(Modifier.weight(1f).fitsHeight(start = true)) {
            Line(what, 14.sp, 500, color = Tomo.QuietText)
            Line(now, 14.sp, 700)
        }
        GlyphIcon(Glyph.MORE, 15.dp, Tomo.QuietText)
    }
}

/** All side by side, and where that would be too narrow for a finger, they slide sideways. */
@Composable
private fun Vibes(chosen: FxPreset?, onChoose: (FxPreset) -> Unit, modifier: Modifier, size: TextUnit = 15.sp) = BoxWithConstraints(modifier) {
    val each = (maxWidth / FxPreset.entries.size).let { if (it < 50.dp) maxWidth / 5.5f else it }
    val grain = LocalGrain.current
    Row(Modifier.fillMaxHeight().horizontalScroll(rememberScrollState())) { FxPreset.entries.forEach { preset ->
        val on = preset == chosen
        Pressable({ onChoose(preset) }, Modifier.width(each).fillMaxHeight().semantics { selected = on }, spoken = preset.words) {
            Spacer(
                Modifier.matchParentSize().drawWithCache {
                    val shape = padShape(3.dp.toPx(), 1.dp.toPx(), this.size.width - 6.dp.toPx(), this.size.height - 2.dp.toPx())
                    onDrawBehind { print(shape, if (on) Tomo.Gold else Tomo.DimGold, grain, much = if (on) .17f else .08f) }
                },
            )
            Column(Modifier.fitsHeight(4.dp).padding(horizontal = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                preset.words.split(" ").forEach { Line(it, size, 700, color = if (on) Tomo.Ink else Tomo.Text) }
            }
        }
    } }
}

/** One finger moves two things. The gold one is where the finger is. */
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
                onUp = { model.leaveXy() },
            )
            .semantics {
                contentDescription = "${ui.x.name} and ${ui.y.name}, slide your finger"
                stateDescription = "${ui.x.name} ${(px * 100).roundToInt()}, ${ui.y.name} ${((1 - py) * 100).roundToInt()}"
            }
            .drawWithCache {
                val shape = padShape(0f, 0f, size.width, size.height)
                // Never bigger than the pad is flat, or it would hang out.
                val z = minOf(70.dp.toPx(), size.height * .42f)
                val here = pebble(Side.LEFT, 4f, 0f, 0f, z * .8f, z * .86f)
                val rings = List(7) { mix(Tomo.Gold, Tomo.DimGold, .3f + it * .11f) }
                onDrawBehind {
                    print(shape, Tomo.DimGold, grain, much = .08f)
                    if (known) {
                        val x = size.width * (.1f + .8f * px)
                        val y = size.height * (.1f + .8f * py)
                        clipPath(shape) { rings.forEachIndexed { i, color -> drawCircle(color, (27 + i * 29).dp.toPx(), Offset(x, y), style = Stroke(2.5.dp.toPx())) } }
                        translate(x, y.coerceIn(z * .45f, size.height - z * .45f)) { print(here, Tomo.Gold, grain) }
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
