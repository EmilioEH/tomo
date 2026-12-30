package com.emilioeh.tomo.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import com.emilioeh.tomo.fm1.Fm1Head
import com.emilioeh.tomo.fxsample.SoundHead
import com.emilioeh.tomo.groove.GrooveHead
import com.emilioeh.tomo.groove.Moment
import com.emilioeh.tomo.groove.PartForms
import com.emilioeh.tomo.groove.color
import com.emilioeh.tomo.groove.rememberPartFrames
import com.emilioeh.tomo.play.OwnPadsHead
import com.emilioeh.tomo.play.PartPlay
import com.emilioeh.tomo.play.PlayHead
import com.emilioeh.tomo.play.PlayTools
import com.emilioeh.tomo.tape.beatsIn
import com.emilioeh.tomo.ui.being.Around
import com.emilioeh.tomo.ui.being.Spot
import com.emilioeh.tomo.ui.being.TomoOnTop
import com.emilioeh.tomo.ui.parts.rememberTaffy
import com.emilioeh.tomo.ui.parts.taffyPath
import com.emilioeh.tomo.ui.theme.LocalLessMotion
import com.emilioeh.tomo.ui.theme.mix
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
import com.emilioeh.tomo.fm1.Fm1Page
import com.emilioeh.tomo.fm1.Fm1Screen
import com.emilioeh.tomo.fxsample.CatchingScreen
import com.emilioeh.tomo.fxsample.SoundActions
import com.emilioeh.tomo.fxsample.SoundFrom
import com.emilioeh.tomo.fxsample.SoundPage
import com.emilioeh.tomo.fxsample.SoundScreen
import com.emilioeh.tomo.fxsample.SoundsPane
import com.emilioeh.tomo.groove.GrooveScreen
import com.emilioeh.tomo.groove.PartPanel
import com.emilioeh.tomo.groove.PartSheet
import com.emilioeh.tomo.kidlock.KidLockScreen
import com.emilioeh.tomo.play.PlayPage
import com.emilioeh.tomo.play.PlayScreen
import com.emilioeh.tomo.tape.JamsUi
import com.emilioeh.tomo.tape.TapePage
import com.emilioeh.tomo.ui.parts.Pressable
import com.emilioeh.tomo.ui.parts.SongTime
import com.emilioeh.tomo.ui.parts.rememberSongTime
import com.emilioeh.tomo.ui.theme.Glyph
import com.emilioeh.tomo.ui.theme.GlyphIcon
import com.emilioeh.tomo.ui.theme.Line
import com.emilioeh.tomo.ui.theme.LocalGrain
import com.emilioeh.tomo.ui.theme.Side
import com.emilioeh.tomo.ui.theme.Tomo
import com.emilioeh.tomo.ui.theme.pebble
import com.emilioeh.tomo.ui.theme.print

/** The four pages, in the order of the rail. */
enum class Page(val word: String, val glyph: Glyph) {
    PLAY("Play", Glyph.PICK),
    GROOVE("Groove", Glyph.GROOVE),
    SOUND("Sound", Glyph.FX),
    FM1("FM-1", Glyph.FM),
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
private class Now(val model: TomoModel, val ui: TomoUi, val time: SongTime, val play: PlayPage, val tape: TapePage, val jams: JamsUi, val sound: SoundPage, val status: StatusActions, val actions: ShellActions, val forms: PartForms, val frame: State<Long>) {
    /** Pages are about the chosen part, so they carry its color. The FM-1's own page is mint. */
    val color get() = if (ui.page == Page.FM1) Tomo.Mint else tape.part.color

    /** Only an FM-1 whose parts cannot be told apart keeps pads of its own on Play. */
    val hasOwnPads get() = ui.fm1Ready && tape.groove.fm1Channels.isEmpty()
    fun openPage(page: Page) { model.showMixer(false); model.openPage(page) }
}

/**
 * Everything on the screen: the page, the bar under it that never changes, Tomo in its corner, and what slides over all
 * of it. [bars] is what Android keeps for itself. [opening] is the app's first moment.
 */
@Composable
fun TomoShell(model: TomoModel, actions: ShellActions, modifier: Modifier = Modifier, bars: PaddingValues = PaddingValues(0.dp), opening: Boolean = false, onOpened: () -> Unit = {}) {
    val ui by model.ui.collectAsState()
    val playing by model.play.state.collectAsState()
    val tape by model.tape.state.collectAsState()
    val groove by model.groove.state.collectAsState()
    val sound by model.sound.state.collectAsState()
    val jams by model.jams.state.collectAsState()
    val less = LocalLessMotion.current
    val time = rememberSongTime(ui.beatRuns || ui.metronome || (playing.rhythm && !ui.fm1Ready), { model.phone.nanos }, { model.phone.now.tape.beatsBehind }) { model.phone.clock }
    val forms = remember { PartForms() }
    val frame = rememberPartFrames(forms, groove, tape, time, less, always = ui.page == Page.GROOVE && !groove.steps)
    val soundActions = SoundActions(
        onMic = { actions.withMicrophone { model.sound.record(SoundFrom.MIC) } },
        onApp = { actions.withMicrophone(actions.onRecordApp) },
        onFile = actions.onPickFile,
        onKeysPlaySounds = model::letKeysPlaySounds,
        onRename = { model.open(Sheet.RENAME) },
    )
    val jam = TapePage(model, ui, tape, groove, sound, time)
    val now = Now(
        model, ui, time,
        PlayPage(ui, playing, model.play),
        jam,
        jams,
        SoundPage(model.sound, sound, ui.fm1Ready, ui.profile?.keyStyle == KeyStyle.STRUM, ui.keysPlaySounds, soundActions, onXy = { model.open(Sheet.XY) }, onMore = { model.open(Sheet.EFFECTS) }, jam),
        StatusActions(model::openDevice, { model.open(Sheet.TEMPO) }, { model.open(Sheet.KEY) }, model::lock, { model.letKeysPlaySounds(false) }),
        actions, forms, frame,
    )
    val being = model.being
    LaunchedEffect(model, less) {
        if (!less) model.moments.collect {
            when (it) {
                Moment.TOOK -> being.catchTake()
                Moment.SAVED -> being.clap()
                Moment.SWAPPED -> being.spin()
                Moment.CLEARED -> being.shake()
            }
        }
    }
    val tint = mix(Tomo.Night, now.color, .06f)
    val night by animateColorAsState(tint, if (less) snap() else tween(350), label = "night")

    BoxWithConstraints(modifier.fillMaxSize().drawBehind { drawRect(if (ui.kidLock) Tomo.Night else night) }) {
        val layout = layoutFor(maxWidth.value, maxHeight.value)
        if (ui.kidLock) {
            KidLockScreen(model.play, playing, time.beat, pairs = if (layout == Layout.UNFOLDED) 3 else 2, strings = if (layout == Layout.UNFOLDED) 9 else 6, actions.onPin, model::unlock, bars)
            return@BoxWithConstraints
        }
        sound.catching?.let {
            CatchingScreen(it, model.sound::keep, model.sound::throwAway, model.sound::startNow, bars = bars)
            return@BoxWithConstraints
        }
        when (layout) {
            Layout.UNFOLDED -> Unfolded(now, bars)
            Layout.COVER -> Cover(now, bars)
            Layout.COVER_SIDEWAYS -> Sideways(now, bars)
        }

        val way = LocalLayoutDirection.current
        val left = bars.calculateLeftPadding(way).value
        val top = bars.calculateTopPadding().value
        val across = maxWidth.value - left - bars.calculateRightPadding(way).value
        val down = maxHeight.value - top - bars.calculateBottomPadding().value
        // With nothing plugged in, the FM-1's page is all about waiting for it, and there Tomo has the floor.
        val waits = ui.page == Page.FM1 && ui.profile == null && !ui.mixer
        val home = when (layout) {
            Layout.UNFOLDED -> if (waits) Spot(RAIL + (across - RAIL) / 2, down * .32f, 400f) else Spot(62f, 68f, 122f)
            Layout.COVER -> if (waits) Spot(across / 2, 112 + (down - 112 - 160) * .37f, minOf(330f, (down - 272) * .66f)) else Spot(62f, 66f, 112f)
            Layout.COVER_SIDEWAYS -> if (waits) Spot(LOW_RAIL + (across - LOW_RAIL) * .27f, (down - 84) / 2, minOf(230f, down - 100)) else Spot(LOW_RAIL / 2, 37f, 68f)
        }
        val bpm = ui.tempo
        TomoOnTop(
            being,
            Spot(home.x + left, home.y + top, home.big),
            Spot(maxWidth.value / 2, maxHeight.value / 2, minOf(maxWidth.value, maxHeight.value) * .62f),
            Around(
                together = ui.fm1Ready, recording = jam.recording, braking = tape.now.braking,
                beat = { model.tape.state.value.now.beatsIn(time.tape.doubleValue) ?: -1.0 },
                swapIn = { model.groove.swapBeat.takeIf { it.isFinite() }?.let { (it - time.beats.doubleValue) * 60 / bpm } },
            ),
            opening, onOpened,
        )
        Sheets(now, Modifier.padding(bars))
    }
}

private const val RAIL = 98f
private const val LOW_RAIL = 82f

@Composable
private fun Sheets(now: Now, inside: Modifier) {
    val model = now.model
    val ui = now.ui
    when (ui.sheet) {
        Sheet.TEMPO -> TempoSheet(model, ui, now.time.beat, inside)
        Sheet.DEVICE -> DeviceSheet(ui, { model.open(Sheet.FIRMWARE) }, { model.open(Sheet.OUTPUT) }, { model.closeSheet(); now.actions.onCheckSetup() }, model::closeSheet, inside)
        Sheet.FIRMWARE -> FirmwareSheet(ui.link, model::chooseFirmware, model::closeSheet, inside)
        Sheet.KEY -> KeySheet(now.play.state.key, model.play::setKey, model::closeSheet, inside)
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

// ---- the page, however it is folded

/** What stands beside Tomo at the top of every page: what this page is about. */
@Composable
private fun Head(now: Now, wide: Boolean, own: Boolean, onOwn: (Boolean) -> Unit, tab: Int, onTab: (Int) -> Unit, modifier: Modifier) = when {
    now.ui.mixer -> MixerHead(now.tape, modifier)
    now.ui.page == Page.PLAY && now.hasOwnPads -> OwnPadsHead(now.tape, now.ui.profile?.displayName.orEmpty(), own, onOwn, modifier)
    now.ui.page == Page.PLAY -> PlayHead(now.tape, modifier)
    now.ui.page == Page.GROOVE -> GrooveHead(now.tape, wide, modifier)
    now.ui.page == Page.SOUND -> SoundHead(now.sound, wide, tab, onTab, modifier)
    else -> Fm1Head(fm1Page(now), modifier)
}

@Composable
private fun Body(now: Now, layout: Layout, own: Boolean, tab: Int, modifier: Modifier) = when (now.ui.page) {
    Page.PLAY -> if (own) PlayScreen(now.play, layout, modifier) else PartPlay(now.tape, layout, { slot -> now.model.sound.choose(slot); now.sound.actions.onMic() }, modifier)
    Page.GROOVE -> GrooveScreen(now.tape, now.forms, now.frame, layout, modifier)
    Page.SOUND -> SoundScreen(now.sound, layout, tab, modifier)
    Page.FM1 -> Fm1Screen(fm1Page(now), layout, modifier)
}

/** Which pads Play has while an FM-1 without parts is plugged in: its own, or the jam's. A take always needs the jam's. */
@Composable
private fun rememberOwnPads(now: Now): Pair<Boolean, (Boolean) -> Unit> {
    var wanted by rememberSaveable { mutableStateOf(true) }
    return (now.hasOwnPads && wanted && !now.tape.recording) to { wanted = it }
}

/** The mixer lies over [content], never over the bar. */
@Composable
private fun UnderMixer(now: Now, wide: Boolean, modifier: Modifier, content: @Composable () -> Unit) = Box(modifier) {
    content()
    val less = LocalLessMotion.current
    AnimatedVisibility(
        now.ui.mixer, Modifier.matchParentSize(),
        enter = if (less) EnterTransition.None else slideInVertically(spring(dampingRatio = .7f, stiffness = 420f)) { it / 3 } + fadeIn(tween(120)),
        exit = if (less) ExitTransition.None else slideOutVertically(tween(160)) { it / 4 } + fadeOut(tween(140)),
    ) { Mixer(now.tape, wide) }
}

@Composable
private fun Unfolded(now: Now, bars: PaddingValues) {
    val (own, onOwn) = rememberOwnPads(now)
    // How the room is shared between the page and what lies beside it.
    val (left, right) = when {
        now.ui.page == Page.PLAY && !own -> 590f to 262f
        now.ui.page == Page.GROOVE && !now.tape.groove.steps -> 590f to 262f
        now.ui.page == Page.SOUND -> 416f to 436f
        else -> 1f to 0f
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        if (right > 0 && !now.ui.mixer) SidePanel(Modifier.align(Alignment.CenterEnd).fillMaxHeight().width((maxWidth - RAIL.dp) * (right / (left + right)) + 22.dp))
        Row(Modifier.fillMaxSize().padding(bars)) {
            Rail(now, Modifier.width(RAIL.dp).fillMaxHeight())
            Column(Modifier.weight(1f).fillMaxHeight().padding(end = 10.dp, bottom = 10.dp)) {
                UnderMixer(now, wide = true, Modifier.fillMaxWidth().weight(1f).padding(top = 14.dp, bottom = 10.dp)) {
                    Row(Modifier.fillMaxSize()) {
                        Column(Modifier.weight(left).fillMaxHeight()) {
                            // Tomo reaches a little into the page here.
                            if (!now.ui.mixer) Head(now, wide = true, own, onOwn, 0, {}, Modifier.fillMaxWidth().padding(start = 36.dp, end = 8.dp))
                            Tips(now, Modifier.padding(start = 36.dp))
                            Body(now, Layout.UNFOLDED, own, 0, Modifier.weight(1f))
                        }
                        if (right > 0) Box(Modifier.weight(right).fillMaxHeight().padding(start = if (now.ui.page == Page.SOUND) 30.dp else 26.dp, end = 8.dp, top = 6.dp)) {
                            when (now.ui.page) {
                                Page.PLAY -> PlayTools(now.tape, { now.openPage(Page.SOUND) }, Modifier.fillMaxSize().verticalScroll(rememberScrollState()))
                                Page.GROOVE -> PartPanel(now.tape, Modifier.fillMaxSize().verticalScroll(rememberScrollState()))
                                else -> SoundsPane(now.sound)
                            }
                        }
                    }
                }
                JamBar(now.tape, now.forms, now.frame, wide = true, { now.model.showMixer(!now.ui.mixer) }) { BarStatus(now.ui, now.tape.groove.key, now.time.beat, now.status) }
            }
        }
    }
}

@Composable
private fun fm1Page(now: Now): Fm1Page {
    val readout by now.model.readout.collectAsState()
    val knobs = now.sound.ui.fm1Knobs.mapKeys { it.key.removePrefix("fm1:") }
    return Fm1Page(now.ui, readout, now.model.play, now.play.state, knobs, now.model.sound::turn, now.time, { now.openPage(Page.PLAY) }, now.model::openDevice, now.tape)
}

@Composable
private fun Cover(now: Now, bars: PaddingValues) = Column(Modifier.fillMaxSize().padding(bars).padding(horizontal = 8.dp)) {
    val (own, onOwn) = rememberOwnPads(now)
    var tab by rememberSaveable { mutableIntStateOf(0) }
    // Two rows share their height with Tomo, so its size costs the pages nothing.
    TopRow(now.ui, now.tape.groove.key, now.time.beat, now.status, Modifier.padding(start = 114.dp, top = 4.dp))
    Head(now, wide = false, own, onOwn, tab, { tab = it }, Modifier.fillMaxWidth().padding(start = 114.dp, top = 3.dp))
    Spacer(Modifier.height(5.dp))
    Tips(now)
    UnderMixer(now, wide = false, Modifier.fillMaxWidth().weight(1f).padding(bottom = 8.dp)) { Body(now, Layout.COVER, own, tab, Modifier.fillMaxSize()) }
    JamBar(now.tape, now.forms, now.frame, wide = false, { now.model.showMixer(!now.ui.mixer) })
    BottomBar(now)
}

/** On its side the screen is low, so the page buttons go beside the page. */
@Composable
private fun Sideways(now: Now, bars: PaddingValues) = Row(Modifier.fillMaxSize().padding(bars)) {
    val (own, onOwn) = rememberOwnPads(now)
    var tab by rememberSaveable { mutableIntStateOf(0) }
    Column(Modifier.width(LOW_RAIL.dp).fillMaxHeight().padding(top = 62.dp, bottom = 5.dp)) {
        val (name, below) = now.ui.link.inWords(narrow = true)
        Pressable(now.status.onDevice, Modifier.fillMaxWidth().padding(horizontal = 3.dp), spoken = "$name. $below") { Line(name, 14.sp, 700) }
        PageButtons(now, 21.dp, Modifier.fillMaxSize())
    }
    Column(Modifier.weight(1f).fillMaxHeight().padding(end = 8.dp, bottom = 5.dp)) {
        Row(Modifier.fillMaxWidth().padding(top = 3.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Head(now, wide = false, own, onOwn, tab, { tab = it }, Modifier.weight(1f).padding(start = 14.dp))
            TopRow(now.ui, now.tape.groove.key, now.time.beat, now.status, named = false)
        }
        Tips(now)
        UnderMixer(now, wide = false, Modifier.fillMaxWidth().weight(1f).padding(vertical = 5.dp)) { Body(now, Layout.COVER_SIDEWAYS, own, tab, Modifier.fillMaxSize()) }
        JamBar(now.tape, now.forms, now.frame, wide = false, { now.model.showMixer(!now.ui.mixer) })
    }
}

@Composable
private fun BottomBar(now: Now) {
    val taffy = rememberTaffy(now.ui.page.ordinal)
    val shape = remember { Path() }
    val color = now.color
    val grain = LocalGrain.current
    Row(
        Modifier.fillMaxWidth().padding(vertical = 6.dp).height(62.dp).drawBehind {
            val each = size.width / 4
            print(taffyPath(each * (taffy.lead.value + .5f), each * (taffy.tail.value + .5f), 0f, 108.dp.toPx().coerceAtMost(each), size.height, 28.dp.toPx(), shape), color, grain)
        },
    ) {
        Page.entries.forEach { PageButton(it, now, 22.dp, Modifier.weight(1f).fillMaxHeight()) }
    }
}

/** One above the other, with the same highlight running between them. */
@Composable
private fun PageButtons(now: Now, glyph: Dp, modifier: Modifier) {
    val taffy = rememberTaffy(now.ui.page.ordinal)
    val shape = remember { Path() }
    val color = now.color
    val grain = LocalGrain.current
    Column(
        modifier.drawBehind {
            val each = size.height / 4
            val wide = minOf(76.dp.toPx(), size.width - 6.dp.toPx())
            val tall = minOf(92.dp.toPx(), each - 3.dp.toPx())
            // Drawn lying down and then stood up.
            rotate(90f, Offset.Zero) {
                print(taffyPath(each * (taffy.lead.value + .5f), each * (taffy.tail.value + .5f), -(size.width + wide) / 2, tall, wide, minOf(34.dp.toPx(), tall * .42f), shape), color, grain)
            }
        },
    ) {
        Page.entries.forEach { PageButton(it, now, glyph, Modifier.weight(1f).fillMaxWidth()) }
    }
}

@Composable
private fun PageButton(page: Page, now: Now, glyph: Dp, modifier: Modifier) {
    val chosen = page == now.ui.page
    val ink = if (chosen) Tomo.Ink else Tomo.QuietText
    Pressable({ now.openPage(page) }, modifier.semantics { selected = chosen }, spoken = page.word) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(glyph / 4)) {
            GlyphIcon(page.glyph, glyph, ink, if (chosen) now.color else Tomo.Night)
            Line(page.word, 14.sp, 700, color = ink)
        }
    }
}

// ---- what he should know

/** At most one line above a page: what is wrong first, then what just happened, then an offer, then a tip. */
@Composable
private fun ColumnScope.Tips(now: Now, modifier: Modifier = Modifier) {
    val ui = now.ui
    val model = now.model
    val spot = modifier.padding(start = 4.dp, end = 4.dp, bottom = 8.dp)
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
private fun Rail(now: Now, modifier: Modifier) = Column(modifier.padding(bottom = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
    Spacer(Modifier.height(116.dp)) // Tomo
    val (name, below) = now.ui.link.inWords(narrow = true)
    Pressable(now.status.onDevice, Modifier.fillMaxWidth().padding(horizontal = 4.dp), spoken = "$name. $below") { Line(name, 15.sp, 700) }
    PageButtons(now, 26.dp, Modifier.fillMaxWidth().weight(1f, fill = false).heightIn(max = 400.dp))
    Spacer(Modifier.weight(.01f))
    Pressable(now.status.onKidLock, Modifier.width(84.dp).height(74.dp), spoken = "Kid Lock") {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            GlyphIcon(Glyph.LOCK, 25.dp, Tomo.QuietText)
            Line("Kid Lock", 14.sp, 700, color = Tomo.QuietText)
        }
    }
}
