package com.emilioeh.tomo.tape

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.emilioeh.tomo.Sheet
import com.emilioeh.tomo.TomoModel
import com.emilioeh.tomo.TomoUi
import com.emilioeh.tomo.audio.fx.FxKnob
import com.emilioeh.tomo.audio.tape.LoopState
import com.emilioeh.tomo.audio.tape.TapeSnapshot
import com.emilioeh.tomo.fxsample.SoundUi
import com.emilioeh.tomo.ui.Layout
import com.emilioeh.tomo.ui.parts.Choice
import com.emilioeh.tomo.ui.parts.Choices
import com.emilioeh.tomo.ui.parts.Pressable
import com.emilioeh.tomo.ui.parts.SoftButton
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
import com.emilioeh.tomo.ui.theme.disc
import com.emilioeh.tomo.ui.theme.lozenge
import com.emilioeh.tomo.ui.theme.pebble
import com.emilioeh.tomo.ui.theme.print

private val BARS = listOf(2, 4, 8, 16)

/** Everything the Tape page shows. */
class TapePage(val model: TomoModel, val ui: TomoUi, val tape: TapeUi, val sound: SoundUi, val time: SongTime) {
    val loops get() = model.tape
    val hot get() = Tomo.hot(ui.fm1Ready)
}

@Composable
fun TapeScreen(page: TapePage, layout: Layout, modifier: Modifier = Modifier) = when (layout) {
    Layout.UNFOLDED -> Column(modifier.fillMaxSize().padding(horizontal = 8.dp)) {
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
            Line("Loop", 21.sp, 800, Modifier.semantics { heading() })
            LengthRow(page, Modifier.weight(1f))
            Line("bars", 17.sp, 600, color = Tomo.QuietText)
            SoftButton("Save", { page.model.open(Sheet.JAMS) }, Modifier.width(98.dp).height(48.dp), glyph = Glyph.SAVE, textSize = 15.sp, glyphSize = 17.dp)
            SoftButton("Share", { page.model.open(Sheet.SHARE) }, Modifier.width(100.dp).height(48.dp), glyph = Glyph.SHARE, textSize = 15.sp, glyphSize = 17.dp)
        }
        BarStrip(page.tape.now, page.time, page.hot, Modifier.fillMaxWidth().padding(vertical = 10.dp).height(15.dp))
        LoopGrid(page, onSettings = page.loops::choose, Modifier.weight(1f))
        Row(Modifier.fillMaxWidth().height(88.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
            PlayPebble(page, Modifier.size(90.dp, 86.dp))
            TapeStopButton(page, Modifier.weight(1.55f).height(78.dp))
            Column(Modifier.weight(1f)) {
                Line("Warmth", 17.sp, 700)
                Warmth(page, Modifier.fillMaxWidth())
            }
        }
    }

    Layout.COVER -> Column(modifier.fillMaxSize().padding(horizontal = 8.dp)) {
        CoverTop(page)
        BarStrip(page.tape.now, page.time, page.hot, Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 6.dp).height(13.dp))
        LoopGrid(page, onSettings = { page.loops.choose(it); page.model.open(Sheet.LOOP) }, Modifier.weight(1f))
        Row(Modifier.fillMaxWidth().height(82.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
            PlayPebble(page, Modifier.size(82.dp, 80.dp))
            TapeStopButton(page, Modifier.weight(1f).height(72.dp))
        }
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
            Line("Warmth", 16.sp, 700)
            Warmth(page, Modifier.weight(1f))
        }
    }

    Layout.COVER_SIDEWAYS -> Row(modifier.fillMaxSize().padding(horizontal = 8.dp), Arrangement.spacedBy(16.dp)) {
        LoopGrid(page, onSettings = { page.loops.choose(it); page.model.open(Sheet.LOOP) }, Modifier.weight(1.25f).fillMaxSize())
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                LengthRow(page, Modifier.weight(1f))
                Line("bars", 16.sp, 600, color = Tomo.QuietText)
            }
            BarStrip(page.tape.now, page.time, page.hot, Modifier.fillMaxWidth().height(13.dp))
            Row(Modifier.fillMaxWidth().height(82.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
                PlayPebble(page, Modifier.size(82.dp, 80.dp))
                TapeStopButton(page, Modifier.weight(1f).height(72.dp))
            }
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
                Line("Warmth", 16.sp, 700)
                Warmth(page, Modifier.weight(1f))
            }
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
                UndoButton(page, Modifier.weight(1f))
                SaveButton(page, Modifier.weight(1f), "Save or share")
            }
        }
    }
}

/** Beside the loops on the open screen: the chosen loop's settings. */
@Composable
fun LoopPanel(page: TapePage, modifier: Modifier = Modifier) = Column(modifier.verticalScroll(rememberScrollState())) {
    LoopHeading(page)
    Spacer(Modifier.height(18.dp))
    LoopSettings(page.loops, page.tape, page.ui.fm1Ready, page.ui.keysPlaySounds)
}

@Composable
fun LoopHeading(page: TapePage, big: Boolean = true) {
    val loop = page.tape.loop
    if (big) Line("Loop ${page.tape.chosen + 1}", 23.sp, 800, Modifier.semantics { heading() })
    Row(Modifier.padding(top = 2.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        if (loop.state == LoopState.RECORDING) Spacer(Modifier.size(14.dp).drawBehind { disc(Tomo.Coral, size.width / 2, size.height / 2, size.width / 2) })
        Line(if (loop.state == LoopState.EMPTY) "Empty" else loop.word(), 16.sp, 600, color = Tomo.QuietText)
    }
}

@Composable
private fun CoverTop(page: TapePage) = Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
    LengthRow(page, Modifier.weight(1f))
    Line("bars", 16.sp, 600, color = Tomo.QuietText)
    UndoButton(page, Modifier.width(104.dp))
    SaveButton(page, Modifier.width(52.dp), "")
}

@Composable
private fun UndoButton(page: TapePage, modifier: Modifier) =
    SoftButton("Undo", page.loops::undo, modifier.height(48.dp).dim(!page.tape.loop.canUndo), glyph = Glyph.UNDO, textSize = 15.sp, glyphSize = 17.dp, spoken = "Undo the last take of loop ${page.tape.chosen + 1}")

@Composable
private fun SaveButton(page: TapePage, modifier: Modifier, label: String) =
    SoftButton(label, { page.model.open(Sheet.JAMS) }, modifier.height(48.dp), glyph = Glyph.SAVE, textSize = 15.sp, glyphSize = 19.dp, spoken = "Save or share")

@Composable
private fun LengthRow(page: TapePage, modifier: Modifier) =
    Choices(BARS.map { Choice("$it", spoken = "$it bars") }, BARS.indexOf(page.tape.now.loopBars), { page.loops.setBars(BARS[it]) }, modifier, color = page.hot, textSize = 18.sp)

@Composable
private fun LoopGrid(page: TapePage, onSettings: (Int) -> Unit, modifier: Modifier) = Column(modifier) {
    for (row in 0..1) Row(Modifier.weight(1f)) {
        for (column in 0..1) {
            val track = row * 2 + column
            LoopPad(track, page.tape, page.ui.fm1Ready, page.time, { page.loops.tap(track) }, { onSettings(track) }, Modifier.weight(1f).fillMaxSize())
        }
    }
}

@Composable
private fun PlayPebble(page: TapePage, modifier: Modifier) {
    val grain = LocalGrain.current
    val playing = page.tape.now.playing
    val ready = playing || page.tape.now.hasLoops
    Pressable(page.loops::playOrPause, modifier.dim(!ready), spoken = if (playing) "Pause the loops" else "Play the loops") {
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
private fun Warmth(page: TapePage, modifier: Modifier) =
    StringSlider(page.sound.fx.getValue(FxKnob.WARMTH), { page.model.sound.setFx(FxKnob.WARMTH, it) }, "Warmth", modifier)

/** The loops slow down like a cassette under a thumb, for as long as he holds it. */
@Composable
private fun TapeStopButton(page: TapePage, modifier: Modifier) {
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
