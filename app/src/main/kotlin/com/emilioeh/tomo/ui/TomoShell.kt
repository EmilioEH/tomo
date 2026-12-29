package com.emilioeh.tomo.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.emilioeh.tomo.Sheet
import com.emilioeh.tomo.TomoModel
import com.emilioeh.tomo.TomoUi
import com.emilioeh.tomo.contracts.PlaySurface
import com.emilioeh.tomo.kidlock.KidLockScreen
import com.emilioeh.tomo.play.DrumsPanel
import com.emilioeh.tomo.play.PlayPage
import com.emilioeh.tomo.play.PlayScreen
import com.emilioeh.tomo.ui.parts.LinkLight
import com.emilioeh.tomo.ui.parts.Pressable
import com.emilioeh.tomo.ui.parts.rememberBeat
import com.emilioeh.tomo.ui.theme.Glyph
import com.emilioeh.tomo.ui.theme.GlyphIcon
import com.emilioeh.tomo.ui.theme.Line
import com.emilioeh.tomo.ui.theme.LocalGrain
import com.emilioeh.tomo.ui.theme.Side
import com.emilioeh.tomo.ui.theme.Tomo
import com.emilioeh.tomo.ui.theme.pebble
import com.emilioeh.tomo.ui.theme.print

/** The pages that are built. `Tape`, `Sound` and `FM-1` join in their own stages; until then they do not show. */
enum class Page(val word: String, val glyph: Glyph, val color: Color) { PLAY("Play", Glyph.PICK, Tomo.Coral) }

/** What the shell cannot do by itself. */
class ShellActions(
    val onCheckSetup: () -> Unit = {},
    /** Null when Tomo is already pinned to the screen. */
    val onPin: (() -> Unit)? = null,
)

/** Everything on the screen: the page, the bar above it, and what slides over it. [bars] is what Android keeps for itself. */
@Composable
fun TomoShell(model: TomoModel, actions: ShellActions, modifier: Modifier = Modifier, bars: PaddingValues = PaddingValues(0.dp)) {
    val ui by model.ui.collectAsState()
    val play by model.play.state.collectAsState()
    val beat = rememberBeat(ui.metronome || (play.rhythm && !ui.fm1Ready)) { model.phone.clock }
    val page = PlayPage(ui, play, model.play, onKey = { model.open(Sheet.KEY) }, onSound = { model.open(Sheet.SOUND) })
    val status = StatusActions(model::openDevice, { model.open(Sheet.TEMPO) }, model::lock)

    BoxWithConstraints(modifier.fillMaxSize().background(Tomo.Night)) {
        val layout = layoutFor(maxWidth.value, maxHeight.value)
        if (ui.kidLock) {
            KidLockScreen(model.play, play, beat, pairs = if (layout == Layout.UNFOLDED) 3 else 2, strings = if (layout == Layout.UNFOLDED) 9 else 6, actions.onPin, model::unlock, bars)
            return@BoxWithConstraints
        }
        if (layout == Layout.UNFOLDED) Unfolded(model, ui, beat, page, status, bars) else Cover(model, ui, beat, page, status, layout, bars)

        val inside = Modifier.padding(bars)
        when (ui.sheet) {
            Sheet.TEMPO -> TempoSheet(ui, beat, model::setBpm, model::tapTempo, model::setMetronome, model::closeSheet, inside)
            Sheet.DEVICE -> DeviceSheet(ui, { model.open(Sheet.FIRMWARE) }, { model.closeSheet(); actions.onCheckSetup() }, model::closeSheet, inside)
            Sheet.FIRMWARE -> FirmwareSheet(ui.link, model::chooseFirmware, model::closeSheet, inside)
            Sheet.KEY -> KeySheet(play.key, model.play::setKey, model::closeSheet, inside)
            Sheet.SOUND -> SoundSheet(ui.sound, model::setSound, model::closeSheet, inside)
            null -> Unit
        }
    }
}

@Composable
private fun Unfolded(model: TomoModel, ui: TomoUi, beat: State<Float>, page: PlayPage, status: StatusActions, bars: PaddingValues) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val drums = ui.surface == PlaySurface.CHORDS_AND_RIBBON && !ui.fm1Ready
    val beside = drums && maxWidth > maxHeight
    if (beside) SidePanel(Modifier.align(Alignment.CenterEnd).fillMaxHeight().width(maxWidth * .31f))
    Row(Modifier.fillMaxSize().padding(bars)) {
        Rail(ui, beat, status, Modifier.width(88.dp).fillMaxHeight())
        Column(Modifier.weight(if (beside) 560f else 1f).fillMaxHeight().padding(start = 6.dp, end = 6.dp, bottom = 14.dp)) {
            WideStatusBar(ui, beat, status, Modifier.padding(horizontal = 4.dp))
            Problem(model, ui)
            PlayScreen(page, Layout.UNFOLDED, Modifier.weight(1f))
            if (drums && !beside) DrumsPanel(page, 4, Modifier.height(210.dp).padding(top = 14.dp))
        }
        if (beside) DrumsPanel(page, 1, Modifier.weight(290f).fillMaxHeight().padding(start = 36.dp, end = 18.dp, top = 28.dp, bottom = 14.dp))
    }
}

@Composable
private fun Cover(model: TomoModel, ui: TomoUi, beat: State<Float>, page: PlayPage, status: StatusActions, layout: Layout, bars: PaddingValues) =
    Column(Modifier.fillMaxSize().padding(bars).padding(horizontal = 8.dp)) {
        NarrowStatusBar(ui, beat, status)
        Problem(model, ui)
        PlayScreen(page, layout, Modifier.weight(1f).padding(top = 4.dp, bottom = 10.dp))
    }

@Composable
private fun Problem(model: TomoModel, ui: TomoUi) {
    ui.soundProblem?.let { SoundProblem(it, if (ui.soundNeedsATap) model::startSoundAgain else null, Modifier.padding(horizontal = 6.dp, vertical = 4.dp)) }
}

/** One huge pebble that runs off the edge, never a straight line. */
@Composable
private fun SidePanel(modifier: Modifier) {
    val grain = LocalGrain.current
    Spacer(
        modifier.drawWithCache {
            val shape = pebble(Side.RIGHT, 6f, size.width * 1.42f, size.height * .5f, size.width * 2.97f, size.height * 2.3f)
            onDrawBehind { print(shape, Tomo.Panel, grain, much = .1f) }
        },
    )
}

@Composable
private fun Rail(ui: TomoUi, beat: State<Float>, status: StatusActions, modifier: Modifier) =
    Column(modifier.padding(vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Pressable(status.onDevice, spoken = "FM-1 details") { LinkLight(ui.link.closeness(), beat, Modifier.size(84.dp, 76.dp)) }
        Spacer(Modifier.height(24.dp))
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) { Page.entries.forEach { RailItem(it, chosen = it == Page.PLAY) } }
        Spacer(Modifier.weight(1f))
        Pressable(status.onKidLock, Modifier.width(80.dp).height(76.dp), spoken = "Kid Lock") {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(9.dp)) {
                GlyphIcon(Glyph.LOCK, 26.dp, Tomo.QuietText)
                Line("Kid Lock", 14.sp, 700, color = Tomo.QuietText)
            }
        }
    }

@Composable
private fun RailItem(page: Page, chosen: Boolean) {
    val grain = LocalGrain.current
    val ink = if (chosen) Tomo.Ink else Tomo.QuietText
    val side = if (page.ordinal % 2 == 0) Side.LEFT else Side.RIGHT
    Pressable({}, Modifier.size(78.dp, 92.dp).semantics { selected = chosen }, spoken = page.word) {
        Spacer(
            Modifier.matchParentSize().drawWithCache {
                val shape = pebble(side, page.ordinal * 3f + 2, size.width / 2, size.height / 2, 71.dp.toPx(), 88.dp.toPx())
                onDrawBehind { if (chosen) print(shape, page.color, grain) }
            },
        )
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            GlyphIcon(page.glyph, 26.dp, ink, if (chosen) page.color else Tomo.Night)
            Line(page.word, 14.sp, 700, color = ink)
        }
    }
}
