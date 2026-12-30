package com.emilioeh.tomo.play

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.emilioeh.tomo.contracts.DrumVoice
import com.emilioeh.tomo.contracts.FirmwareId
import com.emilioeh.tomo.contracts.LinkState
import com.emilioeh.tomo.contracts.PlaySurface
import com.emilioeh.tomo.TomoUi
import com.emilioeh.tomo.ui.Layout
import com.emilioeh.tomo.ui.parts.ButtonRow
import com.emilioeh.tomo.ui.parts.Harp
import com.emilioeh.tomo.ui.parts.PadLook
import com.emilioeh.tomo.ui.parts.PebbleGrid
import com.emilioeh.tomo.ui.parts.SoftButton
import com.emilioeh.tomo.ui.theme.Glyph
import com.emilioeh.tomo.ui.theme.Line
import com.emilioeh.tomo.ui.theme.Side
import com.emilioeh.tomo.ui.theme.Tomo

/** What the page needs to know beyond [PlayState]. */
class PlayPage(val ui: TomoUi, val state: PlayState, val model: PlayModel, val onKey: () -> Unit, val onSound: () -> Unit) {
    val fm1 get() = ui.fm1Ready
    private val firmware get() = (ui.link as? LinkState.Ready)?.profile

    /** FoMni-1 plays its own rhythm; with no FM-1 the phone does. No other firmware takes the message. */
    val hasRhythm get() = firmware == null || firmware?.id == FirmwareId.FOMNI
    val hasKeyLights get() = firmware?.hasKeyLights == true
}

private fun side(i: Int) = if (i % 2 == 0) Side.LEFT else Side.RIGHT

/** The page for whatever is plugged in, or for the phone alone. */
@Composable
fun PlayScreen(page: PlayPage, layout: Layout, modifier: Modifier = Modifier) = when (page.ui.surface) {
    PlaySurface.CHORDS_AND_RIBBON -> ChordsPage(page, layout, modifier)
    PlaySurface.SCALE_AND_DRUMS -> ScalePage(page, layout, modifier)
    PlaySurface.THROWS_AND_SCENES -> ThrowsPage(page, layout, modifier)
}

// ---- chords and strings

@Composable
private fun ChordsPage(page: PlayPage, layout: Layout, modifier: Modifier) {
    if (layout == Layout.COVER_SIDEWAYS) {
        Row(modifier.fillMaxSize(), Arrangement.spacedBy(16.dp)) {
            Column(Modifier.weight(1.1f)) {
                ChordPads(page, Modifier.weight(1f), 12.dp)
                ChordButtons(page, wide = false, Modifier.padding(top = 6.dp))
            }
            StringRibbon(page, Modifier.weight(1f).padding(top = 6.dp, bottom = 6.dp))
        }
    } else {
        val open = layout == Layout.UNFOLDED
        Column(modifier.fillMaxSize()) {
            ChordPads(page, Modifier.weight(if (open) 304f else 284f), if (open) 22.dp else 14.dp)
            ChordButtons(page, wide = open, Modifier.padding(horizontal = 4.dp, vertical = 10.dp))
            StringRibbon(page, Modifier.weight(if (open) 236f else 252f).padding(top = 8.dp))
        }
    }
}

@Composable
private fun ChordPads(page: PlayPage, modifier: Modifier, gap: Dp) {
    val state = page.state
    PebbleGrid(
        pads = CHORD_PADS.mapIndexed { i, pad ->
            val chord = state.changed(pad)
            PadLook(chord.name, chord.spoken, side(i), i * 4.3f + 1)
        },
        columns = 4,
        down = setOfNotNull(state.chord?.let(CHORD_PADS::indexOf)?.takeIf { it >= 0 }),
        color = Tomo.Coral,
        fm1 = page.fm1,
        onDown = { finger, i -> page.model.chordDown(finger, CHORD_PADS[i]) },
        onUp = page.model::chordUp,
        modifier = modifier.fillMaxWidth(),
        gapX = gap,
    )
}

@Composable
private fun ChordButtons(page: PlayPage, wide: Boolean, modifier: Modifier) = ButtonRow(modifier.fillMaxWidth()) {
    val state = page.state
    SoftButton("Minor", { page.model.setMinor(!state.minor) }, Modifier.weight(1f), on = state.minor)
    SoftButton("+7th", { page.model.setSeventh(!state.seventh) }, Modifier.weight(1f), on = state.seventh, spoken = "Add a seventh")
    SoftButton("Hold", { page.model.setHold(!state.hold) }, Modifier.weight(1f), on = state.hold)
    if (page.hasRhythm) RhythmButton(page, Modifier.weight(1.2f))
    // The FM-1 has its own sounds, so this is only here while the phone plays.
    if (!page.fm1) {
        val sound = page.ui.sound.title
        SoftButton(if (wide) sound else "", page.onSound, if (wide) Modifier.weight(1.6f) else Modifier.width(56.dp), glyph = Glyph.NOTE, spoken = "Sound: $sound")
    }
}

@Composable
private fun RhythmButton(page: PlayPage, modifier: Modifier) = SoftButton(
    "Drums",
    { page.model.setRhythm(!page.state.rhythm) },
    modifier,
    on = page.state.rhythm,
    fill = if (page.state.rhythm) Tomo.hot(page.fm1) else Tomo.Control,
    glyph = if (page.state.rhythm) Glyph.STOP else Glyph.PLAY,
    glyphSize = 18.dp,
)

@Composable
private fun StringRibbon(page: PlayPage, modifier: Modifier) =
    Harp(List(16) { Tomo.Violet }, Tomo.hot(page.fm1), page.model::strum, page.model::stringUp, modifier.fillMaxWidth())

// ---- scale pads and drums

@Composable
private fun ScalePage(page: PlayPage, layout: Layout, modifier: Modifier) {
    if (layout == Layout.COVER_SIDEWAYS) {
        Column(modifier.fillMaxSize()) {
            KeyRow(page)
            Row(Modifier.weight(1f), Arrangement.spacedBy(16.dp)) {
                ScalePads(page, Modifier.weight(2f), 12.dp)
                DrumPads(page, 2, Modifier.weight(1f))
            }
        }
    } else {
        Column(modifier.fillMaxSize()) {
            KeyRow(page)
            ScalePads(page, Modifier.weight(312f).padding(top = 6.dp), if (layout == Layout.UNFOLDED) 22.dp else 14.dp)
            DrumPads(page, 4, Modifier.weight(206f).padding(top = 14.dp))
        }
    }
}

@Composable
private fun KeyRow(page: PlayPage) = Row(
    Modifier.fillMaxWidth().padding(start = 4.dp),
    Arrangement.spacedBy(16.dp),
    Alignment.CenterVertically,
) {
    val key = page.state.key
    SoftButton(key.name, page.onKey, Modifier.widthIn(min = 164.dp), glyph = Glyph.NOTE, spoken = "Key: ${key.spoken}")
    Line("Every pad fits together", 15.sp, 500, Modifier.weight(1f), Tomo.QuietText)
    if (page.hasKeyLights) SoftButton("Key lights", { page.model.setKeyLights(!page.state.keyLights) }, on = page.state.keyLights)
}

@Composable
private fun ScalePads(page: PlayPage, modifier: Modifier, gap: Dp) {
    val key = page.state.key
    PebbleGrid(
        pads = List(SCALE_PADS) { i ->
            val name = key.label(i)
            PadLook(name, spokenNote(name) + if (i == SCALE_PADS - 1) ", higher" else "", side(i + 1), (i + 3) * 4.3f + 1)
        },
        columns = 4,
        down = page.state.pads,
        color = Tomo.Coral,
        fm1 = page.fm1,
        onDown = page.model::padDown,
        onUp = page.model::padUp,
        modifier = modifier.fillMaxWidth(),
        gapX = gap,
    )
}

private val DRUM_NAMES = mapOf(DrumVoice.KICK to "Kick", DrumVoice.SNARE to "Snare", DrumVoice.CLOSED_HAT to "Hat", DrumVoice.CLAP to "Clap")

@Composable
fun DrumPads(page: PlayPage, columns: Int, modifier: Modifier) = PebbleGrid(
    pads = DrumVoice.entries.mapIndexed { i, voice -> DRUM_NAMES.getValue(voice).let { PadLook(it, it, side(i), i * 7f + 3) } },
    columns = columns,
    down = page.state.drums.map { it.ordinal }.toSet(),
    color = Tomo.Violet,
    fm1 = page.fm1,
    onDown = { finger, i -> page.model.drumDown(finger, DrumVoice.entries[i]) },
    onUp = page.model::drumUp,
    modifier = modifier.fillMaxWidth(),
    labelSize = 25.sp,
    gapX = 17.dp,
)

/** The side panel while the tape is not built yet: the phone's own drums, next to its chords and strings. */
@Composable
fun DrumsPanel(page: PlayPage, columns: Int, modifier: Modifier = Modifier) = Column(modifier) {
    Line("Drums", 23.sp, 800, Modifier.padding(start = 4.dp).semantics { heading() })
    Spacer(Modifier.height(10.dp))
    DrumPads(page, columns, Modifier.weight(1f))
}

/** Quick sampler strip (`S1`–`S4`, expandable to `S1`–`S8`) shown beside Play when Unfolded. */
@Composable
fun QuickSampleStrip(
    loadedMask: Int,
    playingMask: Int,
    expanded: Boolean,
    onToggleExpand: () -> Unit,
    onTrigger: (Int) -> Unit,
    onOpenSound: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val count = if (expanded) 8 else 4
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Line("Sounds", 18.sp, 800, Modifier.weight(1f).semantics { heading() })
            SoftButton(if (expanded) "Less" else "More", onToggleExpand, textSize = 13.sp, spoken = if (expanded) "Show 4 sounds" else "Show all 8 sounds")
            SoftButton("Open", onOpenSound, textSize = 13.sp, spoken = "Open Sound page")
        }
        (0 until count).chunked(4).forEach { row ->
            ButtonRow(Modifier.fillMaxWidth()) {
                row.forEach { slot ->
                    val loaded = (loadedMask and (1 shl slot)) != 0
                    val playing = (playingMask and (1 shl slot)) != 0
                    SoftButton(
                        label = if (loaded) "S${slot + 1} •" else "S${slot + 1}",
                        onClick = { onTrigger(slot) },
                        modifier = Modifier.weight(1f),
                        fill = when {
                            playing -> Tomo.Gold
                            loaded -> Tomo.Coral
                            else -> Tomo.Control
                        },
                        textSize = 14.sp,
                        spoken = "Play sound ${slot + 1}" + if (loaded) "" else ", empty",
                    )
                }
            }
        }
    }
}

// ---- LOOM-8

@Composable
private fun ThrowsPage(page: PlayPage, layout: Layout, modifier: Modifier) {
    val state = page.state
    val model = page.model
    val pads: @Composable (Modifier) -> Unit = { m ->
        PebbleGrid(
            pads = THROWS.mapIndexed { i, name -> PadLook(name, "$name effect", side(i), i * 4.3f + 1) },
            columns = 4,
            down = state.throws,
            color = Tomo.Violet,
            fm1 = true,
            onDown = model::throwDown,
            onUp = model::throwUp,
            modifier = m.fillMaxWidth(),
            labelSize = 21.sp,
        )
    }
    val choices: @Composable () -> Unit = {
        ButtonRow(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 8.dp)) {
            SoftButton("On the drums", { model.setThrowsOnMelody(false) }, Modifier.weight(1f), on = !state.throwsOnMelody)
            SoftButton("On the melody", { model.setThrowsOnMelody(true) }, Modifier.weight(1f), on = state.throwsOnMelody)
            SoftButton("Hold", { model.setHold(!state.hold) }, Modifier.weight(.7f), on = state.hold)
        }
    }
    val scenes: @Composable (Modifier) -> Unit = { m ->
        Column(m, Arrangement.spacedBy(8.dp)) {
            Line("Scenes", 20.sp, 800, Modifier.padding(start = 4.dp).semantics { heading() })
            (0..7).chunked(4).forEach { four ->
                ButtonRow(Modifier.fillMaxWidth()) {
                    four.forEach { i ->
                        val on = state.scene == i
                        SoftButton("${i + 1}", { model.scene(i) }, Modifier.weight(1f), on = on, fill = if (on) Tomo.Mint else Tomo.Control, textSize = 20.sp, spoken = "Scene ${i + 1}")
                    }
                }
            }
        }
    }
    if (layout == Layout.COVER_SIDEWAYS) {
        Row(modifier.fillMaxSize(), Arrangement.spacedBy(16.dp)) {
            pads(Modifier.weight(1.3f).fillMaxHeight())
            Column(Modifier.weight(1f)) { choices(); scenes(Modifier) }
        }
    } else {
        Column(modifier.fillMaxSize()) {
            choices()
            pads(Modifier.weight(1f))
            scenes(Modifier.padding(top = 12.dp))
        }
    }
}
