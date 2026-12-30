package com.emilioeh.tomo.tape

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.emilioeh.tomo.TomoModel
import com.emilioeh.tomo.TomoUi
import com.emilioeh.tomo.audio.fx.FxKnob
import com.emilioeh.tomo.audio.tape.TapeSnapshot
import com.emilioeh.tomo.contracts.GroovePart
import com.emilioeh.tomo.fxsample.SoundUi
import com.emilioeh.tomo.groove.GrooveUi
import com.emilioeh.tomo.ui.parts.Choice
import com.emilioeh.tomo.ui.parts.Choices
import com.emilioeh.tomo.ui.parts.Pressable
import com.emilioeh.tomo.ui.parts.SongTime
import com.emilioeh.tomo.ui.parts.StringSlider
import com.emilioeh.tomo.ui.parts.fingers
import com.emilioeh.tomo.ui.theme.Glyph
import com.emilioeh.tomo.ui.theme.GlyphIcon
import com.emilioeh.tomo.ui.theme.Line
import com.emilioeh.tomo.ui.theme.LocalGrain
import com.emilioeh.tomo.ui.theme.Side
import com.emilioeh.tomo.ui.theme.Tomo
import com.emilioeh.tomo.ui.theme.bar
import com.emilioeh.tomo.ui.theme.lozenge
import com.emilioeh.tomo.ui.theme.pebble
import com.emilioeh.tomo.ui.theme.print

private val BARS = listOf(2, 4, 8, 16)

/** Everything the Groove page shows. */
class TapePage(val model: TomoModel, val ui: TomoUi, val tape: TapeUi, val groove: GrooveUi, val sound: SoundUi, val time: SongTime) {
    val loops get() = model.tape
    val parts get() = model.groove
    val hot get() = Tomo.hot(ui.fm1Ready)
    val part get() = GroovePart.entries[tape.chosen]

    /** There is something to hear, save or share. */
    val hasMusic get() = tape.now.hasLoops || groove.hasAnyNotes
}

@Composable
fun LengthRow(page: TapePage, modifier: Modifier) =
    Choices(BARS.map { Choice("$it", spoken = "$it bars") }, BARS.indexOf(page.tape.now.loopBars), { page.loops.setBars(BARS[it]) }, modifier, color = page.hot, textSize = 18.sp)

@Composable
fun PlayPebble(page: TapePage, modifier: Modifier) {
    val grain = LocalGrain.current
    val playing = page.tape.now.playing
    Pressable(page.parts::playOrPause, modifier, spoken = if (playing) "Pause the jam" else "Play the jam") {
        Spacer(
            Modifier.matchParentSize().drawWithCache {
                val shape = pebble(Side.LEFT, 3f, size.width / 2, size.height / 2, size.width, size.height)
                onDrawBehind { print(shape, page.hot, grain) }
            },
        )
        GlyphIcon(if (playing) Glyph.PAUSE else Glyph.PLAY, 29.dp, Tomo.Ink, page.hot)
    }
}

@Composable
fun Warmth(page: TapePage, modifier: Modifier) =
    StringSlider(page.sound.fx.getValue(FxKnob.WARMTH), { page.model.sound.setFx(FxKnob.WARMTH, it) }, "Warmth", modifier)

/** The loops slow down like a cassette under a thumb, for as long as he holds it. */
@Composable
fun TapeStopButton(page: TapePage, modifier: Modifier) {
    val held = page.tape.now.braking
    val down = remember { booleanArrayOf(false) }
    val grain = LocalGrain.current
    val fill = if (held) Tomo.Violet else Tomo.Control
    val ink = if (held) Tomo.Ink else Tomo.Text
    Box(
        modifier
            .fingers(
                onTouch = { _, _, _ -> if (!down[0]) { down[0] = true; page.loops.tapeStop(true) } },
                onUp = { down[0] = false; page.loops.tapeStop(false) },
            )
            .semantics(mergeDescendants = true) {
                role = Role.Button
                contentDescription = "Tape Stop. Hold to slow it down"
                stateDescription = if (held) "Slowing down" else "Off"
                onClick { page.loops.tapeStop(!held); true }
            }
            .drawWithCache {
                val shape = lozenge(0f, 0f, size.width, size.height)
                onDrawBehind { print(shape, fill, grain.takeIf { held }) }
            },
        Alignment.Center,
    ) {
        Column(Modifier.padding(horizontal = 14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(horizontalArrangement = Arrangement.spacedBy(9.dp), verticalAlignment = Alignment.CenterVertically) {
                GlyphIcon(Glyph.TAPE, 29.dp, ink, fill)
                Line("Tape Stop", 20.sp, 700, Modifier.weight(1f, fill = false), ink)
            }
            Line("Hold to slow it down", 14.sp, 500, color = if (held) Tomo.Ink else Tomo.QuietText)
        }
    }
}

/** One stripe for each bar, filling up as the music goes. */
@Composable
fun BarStrip(now: TapeSnapshot, time: SongTime, hot: Color, modifier: Modifier = Modifier, gap: Dp = 6.dp) {
    val grain = LocalGrain.current
    Spacer(
        modifier.semantics { contentDescription = "${now.loopBars} bars" }.drawBehind {
            val between = if (now.loopBars > 8) gap.toPx() / 2 else gap.toPx()
            val w = (size.width - between * (now.loopBars - 1)) / now.loopBars
            val r = size.height / 2
            val at = now.beatsIn(time.beats.doubleValue)?.let { if (it < 0) null else (it / 4).mod(now.loopBars.toDouble()) }
            for (i in 0 until now.loopBars) {
                val x = i * (w + between)
                bar(Tomo.Control, x, 0f, w, size.height, r)
                val full = if (at == null) 0f else (at - i).toFloat().coerceIn(0f, 1f)
                if (full > 0) {
                    bar(hot, x, 0f, maxOf(size.height, w * full), size.height, r)
                    if (grain != null) drawRoundRect(grain, androidx.compose.ui.geometry.Offset(x, 0f), androidx.compose.ui.geometry.Size(maxOf(size.height, w * full), size.height), androidx.compose.ui.geometry.CornerRadius(r, r), alpha = .12f, blendMode = androidx.compose.ui.graphics.BlendMode.Overlay)
                }
            }
        },
    )
}
