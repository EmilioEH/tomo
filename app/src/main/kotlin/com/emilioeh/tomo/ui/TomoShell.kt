package com.emilioeh.tomo.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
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
import com.emilioeh.tomo.contracts.ExportedWav
import com.emilioeh.tomo.contracts.KeyStyle
import com.emilioeh.tomo.contracts.PlaySurface
import com.emilioeh.tomo.fm1.Fm1Page
import com.emilioeh.tomo.fm1.Fm1Screen
import com.emilioeh.tomo.fxsample.CatchingScreen
import com.emilioeh.tomo.fxsample.SoundActions
import com.emilioeh.tomo.fxsample.SoundFrom
import com.emilioeh.tomo.fxsample.SoundPage
import com.emilioeh.tomo.fxsample.SoundScreen
import com.emilioeh.tomo.fxsample.SoundsPane
import com.emilioeh.tomo.groove.GrooveScreen
import com.emilioeh.tomo.groove.LiveSide
import com.emilioeh.tomo.groove.PartPage
import com.emilioeh.tomo.groove.PartPanel
import com.emilioeh.tomo.groove.PartSheet
import com.emilioeh.tomo.kidlock.KidLockScreen
import com.emilioeh.tomo.play.PlayPage
import com.emilioeh.tomo.play.PlayScreen
import com.emilioeh.tomo.play.PlaySide
import com.emilioeh.tomo.play.PlaySideRow
import com.emilioeh.tomo.play.Under
import com.emilioeh.tomo.play.UnderChords
import com.emilioeh.tomo.tape.JamsUi
import com.emilioeh.tomo.tape.TapePage
import com.emilioeh.tomo.ui.parts.LinkLight
import com.emilioeh.tomo.ui.parts.Pressable
import com.emilioeh.tomo.ui.parts.SongTime
import com.emilioeh.tomo.ui.parts.rememberSongTime
import com.emilioeh.tomo.ui.theme.Glyph
import com.emilioeh.tomo.ui.theme.GlyphIcon
import com.emilioeh.tomo.ui.theme.Line
import com.emilioeh.tomo.ui.theme.LocalGrain
import com.emilioeh.tomo.ui.theme.Side
import com.emilioeh.tomo.ui.theme.Tomo
import com.emilioeh.tomo.ui.theme.lozenge
import com.emilioeh.tomo.ui.theme.pebble
import com.emilioeh.tomo.ui.theme.print

/** The four pages, in the order of the rail. */
enum class Page(val word: String, val glyph: Glyph, private val hue: Color?) {
    PLAY("Play", Glyph.PICK, Tomo.Coral),
    GROOVE("Groove", Glyph.GROOVE, null),
    SOUND("Sound", Glyph.FX, Tomo.Violet),
    FM1("FM-1", Glyph.FM, Tomo.Mint);

    /** No FM-1, no gold. */
    fun color(fm1: Boolean) = hue ?: Tomo.hot(fm1)
}

/** What the shell cannot do by itself. */
class ShellActions(
    val onCheckSetup: () -> Unit = {},
    /** Null when Tomo is already pinned to the screen. */
    val onPin: (() -> Unit)? = null,
    /** Asks for the microphone first where that is needed, and then goes on. */
    val withMicrophone: (then: () -> Unit) -> Unit = { it() },
    /** Has Android ask what to record, and goes on once that is allowed. */
    val onRecordApp: () -> Unit = {},
    val onPickFile: () -> Unit = {},
    val onSend: (ExportedWav) -> Unit = {},
)

/** Everything the pages draw from, gathered once. */
private class Now(val model: TomoModel, val ui: TomoUi, val time: SongTime, val play: PlayPage, val tape: TapePage, val jams: JamsUi, val sound: SoundPage, val status: StatusActions, val actions: ShellActions)

/** Everything on the screen: the page, the bar above it, and what slides over it. [bars] is what Android keeps for itself. */
@Composable
fun TomoShell(model: TomoModel, actions: ShellActions, modifier: Modifier = Modifier, bars: PaddingValues = PaddingValues(0.dp)) {
    val ui by model.ui.collectAsState()
    val playing by model.play.state.collectAsState()
    val tape by model.tape.state.collectAsState()
    val groove by model.groove.state.collectAsState()
    val sound by model.sound.state.collectAsState()
    val jams by model.jams.state.collectAsState()
    val time = rememberSongTime(ui.beatRuns || ui.metronome || (playing.rhythm && !ui.fm1Ready), { model.phone.nanos }) { model.phone.clock }
    val soundActions = SoundActions(
        onMic = { actions.withMicrophone { model.sound.record(SoundFrom.MIC) } },
        onApp = { actions.withMicrophone(actions.onRecordApp) },
        onFile = actions.onPickFile,
        onKeysPlaySounds = model::letKeysPlaySounds,
        onRename = { model.open(Sheet.RENAME) },
    )
    val now = Now(
        model, ui, time,
        PlayPage(ui, playing, model.play, onKey = { model.open(Sheet.KEY) }, onSound = { model.open(Sheet.SOUND) }),
        TapePage(model, ui, tape, groove, sound, time),
        jams,
        SoundPage(model.sound, sound, ui.fm1Ready, ui.profile?.keyStyle == KeyStyle.STRUM, ui.keysPlaySounds, soundActions, onXy = { model.open(Sheet.XY) }, onMore = { model.open(Sheet.EFFECTS) }),
        StatusActions(model::openDevice, { model.open(Sheet.TEMPO) }, model::lock, { model.open(Sheet.OUTPUT) }, { model.letKeysPlaySounds(false) }),
        actions,
    )

    BoxWithConstraints(modifier.fillMaxSize().background(Tomo.Night)) {
        val layout = layoutFor(maxWidth.value, maxHeight.value)
        if (ui.kidLock) {
            KidLockScreen(model.play, playing, time.beat, pairs = if (layout == Layout.UNFOLDED) 3 else 2, strings = if (layout == Layout.UNFOLDED) 9 else 6, actions.onPin, model::unlock, bars)
            return@BoxWithConstraints
        }
        sound.catching?.let {
            CatchingScreen(it, model.sound::keep, model.sound::throwAway, bars = bars)
            return@BoxWithConstraints
        }
        if (layout == Layout.UNFOLDED) Unfolded(now, bars) else Cover(now, layout, bars)
        Sheets(now, Modifier.padding(bars))
    }
}

@Composable
private fun Sheets(now: Now, inside: Modifier) {
    val model = now.model
    val ui = now.ui
    when (ui.sheet) {
        Sheet.TEMPO -> TempoSheet(model, ui, now.time.beat, inside)
        Sheet.DEVICE -> DeviceSheet(ui, { model.open(Sheet.FIRMWARE) }, { model.open(Sheet.OUTPUT) }, { model.closeSheet(); now.actions.onCheckSetup() }, model::closeSheet, inside)
        Sheet.FIRMWARE -> FirmwareSheet(ui.link, model::chooseFirmware, model::closeSheet, inside)
        Sheet.KEY -> KeySheet(now.play.state.key, model.play::setKey, model::closeSheet, inside)
        Sheet.SOUND -> SoundSheet(ui.sound, model::setSound, model::closeSheet, inside)
        Sheet.OUTPUT -> OutputSheet(model, ui, { model.open(Sheet.LINE_UP) }, model::closeSheet, inside)
        Sheet.LINE_UP -> LineUpSheet(model, ui, model::closeSheet, inside)
        Sheet.JAMS -> JamsSheet(model.jams, now.jams, now.tape.hasMusic || now.sound.ui.sounds.any { it != null }, { model.open(Sheet.SHARE) }, model::closeSheet, inside)
        Sheet.SHARE -> ShareSheet(model.jams, now.jams, now.tape.hasMusic, model.jams::secondsOf, now.actions.onSend, model::closeSheet, inside)
        Sheet.PART -> PartSheet(now.tape, model::closeSheet, inside)
        Sheet.EFFECTS -> EffectsSheet(model.sound, now.sound.ui, model::closeSheet, inside)
        Sheet.XY -> XySheet(model.sound, now.sound.ui, ui.profile?.displayName, model::closeSheet, inside)
        Sheet.RENAME -> RenameSheet(model.sound, now.sound.ui, model::closeSheet, inside)
        null -> Unit
    }
}

// ---- unfolded

@Composable
private fun Unfolded(now: Now, bars: PaddingValues) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val wide = maxWidth > maxHeight
    val page = now.ui.page
    // How the room is shared between the page and what lies beside it, as in the pictures.
    val (left, right) = when (page) {
        Page.PLAY -> 560f to 262f
        Page.GROOVE -> when (now.tape.groove.page) {
            PartPage.STEPS -> 1f to 0f // the squares need the whole width
            else -> 584f to 240f
        }
        Page.SOUND -> 410f to 430f
        Page.FM1 -> 1f to 0f
    }
    val beside = right > 0 && (wide || page != Page.PLAY) && !(page == Page.PLAY && now.ui.surface == PlaySurface.THROWS_AND_SCENES && !wide)
    val rail = 88.dp
    if (beside) SidePanel(Modifier.align(Alignment.CenterEnd).fillMaxHeight().width((maxWidth - rail) * (right / (left + right)) + 26.dp))
    Row(Modifier.fillMaxSize().padding(bars)) {
        Rail(now, Modifier.width(rail).fillMaxHeight())
        Column(Modifier.weight(left).fillMaxHeight().padding(start = 6.dp, end = 6.dp, bottom = 14.dp)) {
            WideStatusBar(now.ui, now.time.beat, now.status, narrow = page == Page.SOUND, Modifier.padding(horizontal = 4.dp))
            Tips(now)
            when (page) {
                Page.PLAY -> {
                    PlayScreen(now.play, Layout.UNFOLDED, Modifier.weight(1f))
                    if (!beside) PlaySideRow(now.play, now.tape, now.sound.actions.onMic, Modifier.height(230.dp).padding(top = 14.dp))
                }
                Page.GROOVE -> GrooveScreen(now.tape, Layout.UNFOLDED, Modifier.weight(1f))
                Page.SOUND -> SoundScreen(now.sound, Layout.UNFOLDED, Modifier.weight(1f))
                Page.FM1 -> Fm1Screen(fm1Page(now), Layout.UNFOLDED, Modifier.weight(1f))
            }
        }
        if (beside) Box(Modifier.weight(right).fillMaxHeight().padding(start = if (page == Page.SOUND) 34.dp else 36.dp, end = 18.dp, top = 22.dp, bottom = 14.dp)) {
            when (page) {
                Page.PLAY -> PlaySide(now.play, now.tape, now.sound.actions.onMic)
                Page.GROOVE -> if (now.tape.groove.page == PartPage.LIVE) LiveSide(now.tape) else PartPanel(now.tape)
                else -> SoundsPane(now.sound)
            }
        }
    }
}

@Composable
private fun fm1Page(now: Now): Fm1Page {
    val readout by now.model.readout.collectAsState()
    val knobs = now.sound.ui.fm1Knobs.mapKeys { it.key.removePrefix("fm1:") }
    return Fm1Page(now.ui, readout, now.model.play, now.play.state, knobs, now.model.sound::turn, now.time, { now.model.openPage(Page.PLAY) }, now.model::openDevice)
}

// ---- folded

@Composable
private fun Cover(now: Now, layout: Layout, bars: PaddingValues) = Column(Modifier.fillMaxSize().padding(bars).padding(horizontal = 8.dp)) {
    var under by rememberSaveable { mutableStateOf(Under.STRINGS) }
    NarrowStatusBar(now.ui, now.time.beat, now.status)
    Tips(now)
    val body = Modifier.weight(1f).padding(top = 4.dp, bottom = 6.dp)
    when (now.ui.page) {
        Page.PLAY -> PlayScreen(now.play, layout, body, under, { under = it }) { m -> UnderChords(now.play, now.tape, under, now.sound.actions.onMic, m) }
        Page.GROOVE -> GrooveScreen(now.tape, layout, body)
        Page.SOUND -> SoundScreen(now.sound, layout, body)
        Page.FM1 -> Fm1Screen(fm1Page(now), layout, body)
    }
    BottomBar(now, low = layout == Layout.COVER_SIDEWAYS)
}

@Composable
private fun BottomBar(now: Now, low: Boolean) = Row(Modifier.fillMaxWidth().padding(bottom = 6.dp), Arrangement.SpaceEvenly) {
    val grain = LocalGrain.current
    Page.entries.forEach { page ->
        val chosen = page == now.ui.page
        val color = page.color(now.ui.fm1Ready)
        val ink = if (chosen) Tomo.Ink else Tomo.QuietText
        Pressable({ now.model.openPage(page) }, Modifier.size(104.dp, if (low) 50.dp else 62.dp).semantics { selected = chosen }, spoken = page.word) {
            Spacer(
                Modifier.matchParentSize().drawWithCache {
                    val shape = lozenge(0f, 0f, size.width, size.height)
                    onDrawBehind { if (chosen) print(shape, color, grain) }
                },
            )
            val word: @Composable () -> Unit = {
                GlyphIcon(page.glyph, 22.dp, ink, if (chosen) color else Tomo.Night)
                Line(page.word, 14.sp, 700, color = ink)
            }
            if (low) Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) { word() }
            else Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp)) { word() }
        }
    }
}

// ---- what he should know

/** At most one line above a page: what is wrong first, then what just happened, then an offer, then a tip. */
@Composable
private fun ColumnScope.Tips(now: Now) {
    val ui = now.ui
    val model = now.model
    val spot = Modifier.padding(start = 4.dp, end = 4.dp, bottom = 8.dp)
    val problem = ui.soundProblem
    when {
        problem != null -> if (ui.soundNeedsATap) Tip(problem, spot, "Sound on", model::startSoundAgain) else Tip(problem, spot)
        ui.message != null -> Tip(ui.message, spot, onClose = { model.tell(null) })
        now.jams.message != null && ui.sheet == null -> Tip(now.jams.message, spot, onClose = model.jams::quietMessage)
        now.jams.lastJam != null && (ui.page == Page.GROOVE || ui.page == Page.PLAY) -> Tip("Tomo kept your last jam.", spot, "Open it", model.jams::takeLastJam, model.jams::dropLastJam)
        ui.page == Page.GROOVE && ui.deafTo != null -> Tip(ui.deafTo.orEmpty(), spot, "Let Tomo listen", { now.actions.withMicrophone {} })
        ui.page == Page.GROOVE && ui.clockTip != null -> Tip(ui.clockTip.orEmpty(), spot, onClose = model::hideClockTip)
    }
}

// ---- the frame

/** One huge pebble that runs off the edge, never a straight line. */
@Composable
private fun SidePanel(modifier: Modifier) {
    val grain = LocalGrain.current
    Spacer(
        modifier.drawWithCache {
            val shape = pebble(Side.RIGHT, 6f, size.height * .66f, size.height * .5f, size.height * 1.32f, size.height * 2.3f)
            onDrawBehind { print(shape, Tomo.Panel, grain, much = .1f) }
        },
    )
}

@Composable
private fun Rail(now: Now, modifier: Modifier) =
    Column(modifier.padding(vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Pressable(now.status.onDevice, spoken = "FM-1 details") { LinkLight(now.ui.link.closeness(), now.time.beat, Modifier.size(84.dp, 76.dp)) }
        Spacer(Modifier.height(24.dp))
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) { Page.entries.forEach { RailItem(it, now.ui.fm1Ready, chosen = it == now.ui.page) { now.model.openPage(it) } } }
        Spacer(Modifier.weight(1f))
        Pressable(now.status.onKidLock, Modifier.width(80.dp).height(76.dp), spoken = "Kid Lock") {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(9.dp)) {
                GlyphIcon(Glyph.LOCK, 26.dp, Tomo.QuietText)
                Line("Kid Lock", 14.sp, 700, color = Tomo.QuietText)
            }
        }
    }

@Composable
private fun RailItem(page: Page, fm1: Boolean, chosen: Boolean, onClick: () -> Unit) {
    val grain = LocalGrain.current
    val color = page.color(fm1)
    val ink = if (chosen) Tomo.Ink else Tomo.QuietText
    val side = if (page.ordinal % 2 == 0) Side.LEFT else Side.RIGHT
    Pressable(onClick, Modifier.size(78.dp, 92.dp).semantics { selected = chosen }, spoken = page.word) {
        Spacer(
            Modifier.matchParentSize().drawWithCache {
                val shape = pebble(side, page.ordinal * 3f + 2, size.width / 2, size.height / 2, 71.dp.toPx(), 88.dp.toPx())
                onDrawBehind { if (chosen) print(shape, color, grain) }
            },
        )
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            GlyphIcon(page.glyph, 26.dp, ink, if (chosen) color else Tomo.Night)
            Line(page.word, 14.sp, 700, color = ink)
        }
    }
}
