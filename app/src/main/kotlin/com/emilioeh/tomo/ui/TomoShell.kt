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
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.emilioeh.tomo.Sheet
import com.emilioeh.tomo.TomoModel
import com.emilioeh.tomo.TomoUi
import com.emilioeh.tomo.contracts.DrumVoice
import com.emilioeh.tomo.contracts.ExportedWav
import com.emilioeh.tomo.contracts.GroovePart
import com.emilioeh.tomo.contracts.KeyStyle
import com.emilioeh.tomo.fm1.Fm1Head
import com.emilioeh.tomo.fm1.Fm1Page
import com.emilioeh.tomo.fm1.Fm1Screen
import com.emilioeh.tomo.fxsample.CatchingScreen
import com.emilioeh.tomo.fxsample.SoundActions
import com.emilioeh.tomo.fxsample.SoundFrom
import com.emilioeh.tomo.fxsample.SoundHead
import com.emilioeh.tomo.fxsample.SoundPage
import com.emilioeh.tomo.fxsample.SoundPanel
import com.emilioeh.tomo.fxsample.SoundScreen
import com.emilioeh.tomo.groove.ArrangeBeside
import com.emilioeh.tomo.groove.ArrangeHead
import com.emilioeh.tomo.groove.ArrangeScreen
import com.emilioeh.tomo.groove.GrooveUi
import com.emilioeh.tomo.groove.Moment
import com.emilioeh.tomo.groove.PartForms
import com.emilioeh.tomo.groove.rememberPartFrames
import com.emilioeh.tomo.kidlock.KidLockScreen
import com.emilioeh.tomo.live.LiveModel
import com.emilioeh.tomo.live.LivePlan
import com.emilioeh.tomo.live.LiveRoom
import com.emilioeh.tomo.live.LiveScreen
import com.emilioeh.tomo.play.PadsSwitch
import com.emilioeh.tomo.play.PartPlay
import com.emilioeh.tomo.play.PlayPage
import com.emilioeh.tomo.play.PlayScreen
import com.emilioeh.tomo.play.PlayTools
import com.emilioeh.tomo.play.spoken
import com.emilioeh.tomo.tape.JamsUi
import com.emilioeh.tomo.tape.TapePage
import com.emilioeh.tomo.ui.being.Around
import com.emilioeh.tomo.ui.being.Spot
import com.emilioeh.tomo.ui.being.TomoOnTop
import com.emilioeh.tomo.ui.parts.Pressable
import com.emilioeh.tomo.ui.parts.SoftButton
import com.emilioeh.tomo.ui.parts.SongTime
import com.emilioeh.tomo.ui.parts.rememberSongTime
import com.emilioeh.tomo.ui.theme.Glyph
import com.emilioeh.tomo.ui.theme.GlyphIcon
import com.emilioeh.tomo.ui.theme.Line
import com.emilioeh.tomo.ui.theme.LocalLessMotion
import com.emilioeh.tomo.ui.theme.LocalSizes
import com.emilioeh.tomo.ui.theme.Side
import com.emilioeh.tomo.ui.theme.Sizes
import com.emilioeh.tomo.ui.theme.Tomo
import com.emilioeh.tomo.ui.theme.mix
import com.emilioeh.tomo.ui.theme.pebble
import kotlinx.coroutines.delay

/** The pages, in the order of the tabs, which is the order in which a song is made. */
enum class Page(val word: String, val glyph: Glyph) {
    PLAY("Play", Glyph.PICK),
    ARRANGE("Arrange", Glyph.GROOVE),
    SAMPLE("Sample", Glyph.FX),
    SONGS("Songs", Glyph.SAVE),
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
private class Now(val model: TomoModel, val ui: TomoUi, val time: SongTime, val play: PlayPage, val tape: TapePage, val jams: JamsUi, val sound: SoundPage, val actions: ShellActions, val forms: PartForms, val frame: State<Long>, val own: MutableState<Boolean>, val tab: MutableIntState, val room: TracksRoom, val live: LiveRoom) {
    /** Pages are about the chosen part, so Play carries its color. His sounds and the FM-1 have their own. */
    val color get() = when (ui.page) {
        Page.PLAY, Page.ARRANGE -> tape.color
        Page.SAMPLE -> Tomo.Sounds
        Page.SONGS -> Tomo.Gold
        Page.FM1 -> Tomo.Mint
    }

    /** Only an FM-1 whose parts cannot be told apart keeps pads of its own on Play. */
    val hasOwnPads get() = ui.fm1Ready && tape.groove.fm1Channels.isEmpty()
    val ownPads get() = own.value && hasOwnPads && !tape.recording // a take always needs the tracks' pads

    /** What lies under Live. Once all of that is up, nothing of this is drawn any more, and a screen reader does not find it. */
    val under = Modifier.drawWithContent { if (!live.full) drawContent() }.then(if (ui.live) Modifier.clearAndSetSemantics { } else Modifier)

    /** There is something to save. */
    val hasAnything get() = tape.hasMusic || sound.ui.sounds.any { it != null }

    /** The mixer or what he can add takes the page's place. On the open screen, what he can add lies beside the pads instead. */
    fun coversPage(layout: Layout) = ui.mixes || ui.adds && (layout != Layout.UNFOLDED || ui.page != Page.PLAY)

    /** A track's settings lie next to its pads, which he can still play. Over any other page they just lie. */
    val besidePads get() = ui.track && !ui.mixes && ui.page == Page.PLAY && !ownPads
}

/**
 * Everything on the screen: the page, what stands around every page and never changes, Tomo in its corner, and what slides over all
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
    val moving by model.sound.moves.state.collectAsState()
    val less = LocalLessMotion.current
    val time = rememberSongTime(ui.beatRuns || ui.metronome || (playing.rhythm && !ui.fm1Ready), { model.phone.nanos }, { model.phone.now.tape.beatsBehind }, { model.lateNanos }, { model.phone.now.tape.let { if (it.playing) it.zeroBeat else 0.0 } }) { model.phone.clock }
    val forms = remember { PartForms() }
    // What the FM-1 plays by itself. Where Tomo hears it, that says it already.
    forms.onNote = { part, note -> if (groove.isOnFm1(part) && !model.fm1IsHeard) model.dance.told(groove.kind(part), low = note.drum == DrumVoice.KICK) }
    val frame = rememberPartFrames(forms, groove, tape, time, less, always = ui.live)
    val soundActions = SoundActions(
        onMic = { actions.withMicrophone { model.sound.record(SoundFrom.MIC) } },
        onApp = { actions.withMicrophone(actions.onRecordApp) },
        onFile = actions.onPickFile,
        onKeysPlaySounds = model::letKeysPlaySounds,
        onRename = { model.open(Sheet.RENAME) },
    )
    val jam = TapePage(model, ui, tape, groove, sound, time)
    // Folding changes neither.
    val own = rememberSaveable { mutableStateOf(true) }
    val tab = rememberSaveable { mutableIntStateOf(0) }
    val room = remember { TracksRoom() }
    val live = remember { LiveRoom(ui.live) }
    LaunchedEffect(ui.live, less) { live.settle(ui.live, less) }
    val now = Now(
        model, ui, time,
        PlayPage(ui, playing, model.play),
        jam,
        jams,
        SoundPage(model.sound, sound, ui.fm1Ready, ui.profile?.keyStyle == KeyStyle.STRUM, ui.keysPlaySounds, soundActions, onXy = { model.open(Sheet.XY) }, jam),
        actions, forms, frame, own, tab, room, live,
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
        val sizes = if (layout == Layout.UNFOLDED) Sizes.OPEN else Sizes.CLOSED
        // Under a Tomo that fills the screen nothing of the pages is drawn, and a screen reader does not find them.
        var covered by remember { mutableStateOf(false) }
        Box(Modifier.fillMaxSize().drawWithContent { if (!covered) drawContent() }.then(if (ui.tomoBig) Modifier.clearAndSetSemantics { } else Modifier)) {
            CompositionLocalProvider(LocalSizes provides sizes) {
                when (layout) {
                    Layout.UNFOLDED -> Unfolded(now, bars)
                    Layout.COVER -> Cover(now, bars)
                    Layout.COVER_SIDEWAYS -> Sideways(now, bars)
                }
            }
        }

        // It stays there on the way down, too.
        val plan = livePlan(layout, bars, groove)
        if (live.there || ui.live) CompositionLocalProvider(LocalSizes provides sizes) {
            LiveScreen(jam, live, plan, forms, frame, night, Modifier.padding(bars).then(if (ui.tomoBig) Modifier.clearAndSetSemantics { } else Modifier)) { if (ui.live) Tips(now) }
        }

        val way = LocalLayoutDirection.current
        val left = bars.calculateLeftPadding(way).value
        val top = bars.calculateTopPadding().value
        val across = maxWidth.value - left - bars.calculateRightPadding(way).value
        val down = maxHeight.value - top - bars.calculateBottomPadding().value
        // With nothing plugged in, the FM-1's page is all about waiting for it, and there Tomo has the floor.
        val waits = ui.page == Page.FM1 && ui.profile == null && ui.over == null
        val corner = if (layout == Layout.UNFOLDED) Spot(8 + MARK_OPEN / 2, 28f, MARK_OPEN) else Spot(5 + MARK / 2, 24f, MARK)
        val home = if (!waits) corner else when (layout) {
            Layout.UNFOLDED -> Spot(across / 2, 112 + (down - 112 - 146) * .33f, minOf(330f, (down - 258) * .62f))
            Layout.COVER -> Spot(across / 2, 100 + (down - 100 - 116) * .37f, minOf(320f, (down - 216) * .6f))
            Layout.COVER_SIDEWAYS -> Spot(across * .27f, 52 + (down - 52 - 112) / 2, minOf(210f, down - 172))
        }
        // There is only ever one Tomo. It goes up with the shapes and stands in their middle, and grows with every track that is in.
        val some = groove.tracks.filter(jam::has)
        val among = plan.tomo(if (some.isEmpty()) 0f else some.count { !tape.now.isQuiet(it.ordinal) } / some.size.toFloat())
        val bpm = ui.tempo
        val wide = maxWidth.value
        val tall = maxHeight.value
        // A second tap right after the one that opened or closed Live belongs to that one.
        val was = remember { booleanArrayOf(ui.live) }
        var steady by remember(ui.live) { mutableStateOf(was[0] == ui.live) }
        LaunchedEffect(ui.live) { was[0] = ui.live; delay(DOUBLE_TAP_MS); steady = true }
        if (ui.live) CloseLive({ if (steady) model.closeOver() }, { live.up }, Modifier.padding(bars).offset((corner.x - corner.big / 2).dp, (corner.y - corner.big / 2).dp).size(corner.big.dp))
        TomoOnTop(
            being, model.dance,
            (if (ui.live) among else home).let { Spot(it.x + left, it.y + top, it.big) },
            Spot(maxWidth.value / 2, maxHeight.value / 2, minOf(maxWidth.value, maxHeight.value) * .62f),
            Around(
                together = ui.fm1Ready, recording = jam.recording || moving.recording,
                beat = { time.felt }, bpm = { model.phone.clock.bpm },
                swapIn = { model.groove.swapBeat.takeIf { it.isFinite() }?.let { (it - time.beats.doubleValue) * 60 / bpm } },
                listen = { dance ->
                    val phone = model.phone
                    dance.listen(phone.levels, phone.fm1Levels, phone.nanos - model.lateNanos) { track -> GroovePart.entries.getOrNull(track)?.let { model.groove.state.value.kind(it) } }
                },
            ),
            opening, onOpened,
            filling = ui.tomoBig,
            stage = Spot(wide / 2, top + down * .48f, minOf(wide * 1.06f, down * .94f)),
            onTap = {
                if (!steady) Unit
                else if (!ui.live) { if (!less) being.bounce(.6f); model.showLive() } else {
                    val answer = model.live.giveTurn()
                    if (!less) if (answer == LiveModel.Answer.ALONE) being.spin() else being.bounce(if (answer == LiveModel.Answer.TURN) .5f else 1f)
                }
            },
            tapWord = if (ui.live) "Give Tomo a turn" else "Open Live, your tracks as big pads",
            carried = { live.up.takeIf { it > 0f && it < 1f }?.let { up -> Spot(left + home.x + (among.x - home.x) * up, top + home.y + (among.y - home.y) * up, home.big + (among.big - home.big) * up) } },
            onCovered = { covered = it },
        ) { BigTomoControls(jam, beside = wide > tall, Modifier.padding(bars)) }
        CompositionLocalProvider(LocalSizes provides sizes) { Sheets(now, Modifier.padding(bars)) }
    }
}

/** Tomo is out playing with him. Where he tapped it to open Live, a cross closes Live again, and Tomo comes home. */
@Composable
private fun CloseLive(onBack: () -> Unit, up: () -> Float, modifier: Modifier) =
    Box(modifier.graphicsLayer { alpha = (up() * 2 - 1).coerceIn(0f, 1f) }, Alignment.Center) { CloseButton(onBack, "Close Live") }

/** Nobody means two things with two taps that are closer together than this. */
private const val DOUBLE_TAP_MS = 500L

@Composable
private fun BoxWithConstraintsScope.livePlan(layout: Layout, bars: PaddingValues, groove: GrooveUi): LivePlan {
    val way = LocalLayoutDirection.current
    val across = maxWidth.value - bars.calculateLeftPadding(way).value - bars.calculateRightPadding(way).value
    val down = maxHeight.value - bars.calculateTopPadding().value - bars.calculateBottomPadding().value
    val places = groove.tracks.size + if (groove.canAdd) 1 else 0
    val parts = groove.opened.size > 1
    return remember(layout, across, down, places, parts) { LivePlan(layout, across, down, places, parts) }
}

/** What he needs while Tomo fills the screen: the way back, and play. Small and quiet, and [beside] Tomo where there is room. */
@Composable
private fun BoxScope.BigTomoControls(page: TapePage, beside: Boolean, modifier: Modifier) = Box(modifier.matchParentSize().padding(10.dp)) {
    val ui = page.ui
    val model = page.model
    Pressable({ model.showTomo(false) }, Modifier.align(Alignment.TopEnd).size(56.dp), spoken = "Close") {
        Spacer(Modifier.size(44.dp).drawBehind { drawCircle(Tomo.Control, alpha = .8f) })
        GlyphIcon(Glyph.CLOSE, 17.dp, Tomo.QuietText, Tomo.Control)
    }
    Column(Modifier.align(if (beside) Alignment.BottomEnd else Alignment.BottomCenter).widthIn(max = 520.dp), horizontalAlignment = if (beside) Alignment.End else Alignment.CenterHorizontally) {
        val problem = ui.soundProblem
        if (problem != null) {
            if (ui.soundNeedsATap) Tip(problem, Modifier.padding(bottom = 8.dp), "Sound on", model::startSoundAgain) else Tip(problem, Modifier.padding(bottom = 8.dp))
        } else if (ui.message != null) {
            Tip(ui.message, Modifier.padding(bottom = 8.dp), onClose = { model.tell(null) })
        }
        val playing = page.tape.now.playing
        if (playing || page.canPlay) Pressable(page.parts::playOrPause, Modifier.size(64.dp), spoken = if (playing) "Pause the song" else "Play the song") {
            Spacer(Modifier.size(56.dp).drawWithCache {
                val shape = pebble(Side.LEFT, 3f, size.width / 2, size.height / 2, size.width, size.height)
                onDrawBehind { drawPath(shape, Tomo.Control, alpha = .8f) }
            })
            GlyphIcon(if (playing) Glyph.PAUSE else Glyph.PLAY, 21.dp, Tomo.QuietText, Tomo.Control)
        }
    }
}

@Composable
private fun Sheets(now: Now, inside: Modifier) {
    val model = now.model
    val ui = now.ui
    when (ui.sheet) {
        Sheet.SETUP -> SetupSheet(now.tape, inside)
        Sheet.DEVICE -> DeviceSheet(ui, { model.open(Sheet.FIRMWARE) }, { model.open(Sheet.OUTPUT) }, { model.closeSheet(); now.actions.onCheckSetup() }, model::closeSheet, inside)
        Sheet.FIRMWARE -> FirmwareSheet(ui.link, model::chooseFirmware, model::closeSheet, inside)
        Sheet.OUTPUT -> OutputSheet(model, ui, { model.open(Sheet.LINE_UP) }, model::closeSheet, inside)
        Sheet.LINE_UP -> LineUpSheet(model, ui, model::closeSheet, inside)
        Sheet.XY -> XySheet(model.sound, now.sound.ui, ui.profile?.displayName, model::closeSheet, inside)
        Sheet.RENAME -> RenameSheet(model.sound, now.sound.ui, model::closeSheet, inside)
        Sheet.RENAME_TRACK -> RenameTrackSheet(now.tape, model::closeSheet, inside)
        Sheet.KEEP_SOUND -> KeepSoundSheet(now.tape, model::closeSheet, inside)
        Sheet.RENAME_KEPT -> RenameKeptSheet(now.tape, model::closeSheet, inside)
        null -> Unit
    }
}

// ---- the page, however it is folded

/** The second row: what is needed for the page he is on. */
@Composable
private fun Tools(now: Now, layout: Layout, modifier: Modifier) {
    val page = now.tape
    val ui = now.ui
    val wide = layout == Layout.UNFOLDED
    when {
        ui.mixes -> MixerHead(page, now.tab.intValue, { now.tab.intValue = it }, wide, modifier)
        ui.adds && now.coversPage(layout) -> AddHead(page, modifier)
        ui.page == Page.PLAY -> Row(modifier, Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
            if (now.hasOwnPads) PadsSwitch(now.ownPads, { now.own.value = it }, Modifier.width(140.dp))
            if (now.ownPads) Line("The FM-1 plays these", 15.sp, 500, Modifier.weight(1f), Tomo.QuietText)
            else PlayTools(page, layout, Modifier.weight(1f), named = wide || !now.hasOwnPads && (layout == Layout.COVER || page.kind == GroovePart.DRUMS))
        }
        ui.page == Page.ARRANGE -> ArrangeHead(page, layout, modifier)
        ui.page == Page.SAMPLE -> SoundHead(now.sound, modifier, closed = layout == Layout.COVER)
        ui.page == Page.SONGS -> SongsHead(page, now.jams, layout != Layout.COVER, modifier)
        else -> Fm1Head(fm1Page(now), modifier)
    }
}

@Composable
private fun Body(now: Now, layout: Layout, modifier: Modifier) = when (now.ui.page) {
    Page.PLAY -> if (now.ownPads) PlayScreen(now.play, layout, modifier) { now.room.spare } else PartPlay(now.tape, layout, { slot -> now.model.sound.choose(slot); now.sound.actions.onMic() }, modifier, tight = now.besidePads && layout != Layout.UNFOLDED) { now.room.spare }
    Page.ARRANGE -> ArrangeScreen(now.tape, layout, modifier)
    Page.SAMPLE -> SoundScreen(now.sound, layout, modifier)
    Page.SONGS -> SongsScreen(now.tape, now.jams, now.hasAnything, now.actions.onSend, layout, modifier)
    Page.FM1 -> Fm1Screen(fm1Page(now), layout, modifier)
}

/** The tracks have their row on every page that is about one of them. A saved song is all of them. */
private val Now.hasTracks get() = ui.over != null || when (ui.page) {
    Page.PLAY, Page.ARRANGE, Page.SAMPLE -> true
    Page.SONGS -> false
    Page.FM1 -> ui.profile != null
}

/** The mixer, or what he can add, slides in where the page was, never over what stands around it. */
@Composable
private fun PageOrOver(now: Now, layout: Layout, modifier: Modifier, content: @Composable () -> Unit) = Box(modifier) {
    val covered = now.coversPage(layout)
    if (!covered) content()
    val less = LocalLessMotion.current
    AnimatedVisibility(
        covered, Modifier.matchParentSize(),
        enter = if (less) EnterTransition.None else slideInVertically(spring(dampingRatio = .7f, stiffness = 420f)) { it / 5 } + fadeIn(tween(120)),
        exit = ExitTransition.None,
    ) {
        if (now.ui.adds) AddTrack(now.tape, Modifier.widthIn(max = 560.dp).padding(horizontal = 4.dp))
        else Mixer(now.tape, now.sound, layout, now.tab.intValue)
    }
}

/** Tomo is one small mark in line with the tabs. This is how big, and where the tabs begin beside it. */
private const val MARK = 50f
private const val MARK_OPEN = 56f
private val BESIDE_TOMO = 58.dp
private val BESIDE_TOMO_OPEN = 70.dp

/** The foot of every page: his tracks and the timeline. What counts for the whole song stands right under it. */
@Composable
private fun Foot(now: Now, layout: Layout) = Column {
    val gap = if (layout == Layout.UNFOLDED) 5.dp else 3.dp
    if (now.hasTracks) {
        val beside = now.ui.mixes && layout == Layout.UNFOLDED
        // The shapes of Live fly out of the row.
        Box(Modifier.onGloballyPositioned { now.live.row = it.boundsInRoot() }) {
            TracksRow(now.tape, now.forms, now.frame, layout, now.room, if (beside) now.tape.slidersShare else 1f, if (beside) MIXER_GAP else 0.dp)
        }
        Spacer(Modifier.height(gap))
    } else SideEffect { now.room.counts = false }
    Timeline(now.tape, layout == Layout.UNFOLDED)
    Spacer(Modifier.height(gap))
}

/** The page over its foot. A sheet between both takes [above] from the page. */
@Composable
private fun PageAndFoot(above: Dp, modifier: Modifier, page: @Composable () -> Unit, foot: @Composable () -> Unit) = androidx.compose.ui.layout.Layout(listOf(page, foot), modifier) { (up, down), room ->
    val low = down.single().measure(room.copy(minHeight = 0))
    val high = up.single().measure(Constraints.fixed(room.maxWidth, (room.maxHeight - low.height - above.roundToPx()).coerceAtLeast(0)))
    layout(room.maxWidth, room.maxHeight) {
        high.place(0, 0)
        low.place(0, room.maxHeight - low.height)
    }
}

/** What the song is takes the place of the page and of its foot. */
@Composable
private fun ColumnScope.WholeSong(now: Now, layout: Layout) {
    SideEffect { now.room.counts = false }
    SongPage(now.tape, layout, Modifier.fillMaxWidth().weight(1f).padding(top = 2.dp, bottom = 6.dp))
}

/** A track's settings come from where they stay. */
@Composable
private fun BoxScope.Settings(now: Now, below: Boolean, modifier: Modifier, content: @Composable () -> Unit) {
    val less = LocalLessMotion.current
    AnimatedVisibility(
        now.ui.track, modifier,
        enter = if (less) EnterTransition.None else if (below) slideInVertically(spring(dampingRatio = .86f, stiffness = 560f)) { it } else slideInHorizontally(spring(dampingRatio = .86f, stiffness = 560f)) { it / 3 } + fadeIn(tween(120)),
        exit = if (less) ExitTransition.None else if (below) slideOutVertically(tween(140)) { it } else fadeOut(tween(100)),
    ) { content() }
}

@Composable
private fun Unfolded(now: Now, bars: PaddingValues) {
    val covered = now.coversPage(Layout.UNFOLDED)
    val ui = now.ui
    // How the room is shared between the page and what lies beside it.
    val (left, right) = when {
        covered || ui.page != Page.PLAY && ui.page != Page.SAMPLE -> 1f to 0f
        ui.page == Page.SAMPLE -> 460f to 396f
        // Eight notes fit beside each other there, and the squares over them stay high enough.
        else -> 456f to 400f
    }
    Column(Modifier.fillMaxSize().padding(bars).padding(start = 8.dp, end = 10.dp, bottom = 6.dp)) {
        Row(Modifier.fillMaxWidth().padding(start = BESIDE_TOMO_OPEN - 8.dp, top = 4.dp).then(now.under), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            Tabs(now.tape, now.color, wide = true, Modifier.weight(1f).widthIn(max = 640.dp))
            if (ui.keysPlaySounds) KeysBadge { now.model.letKeysPlaySounds(false) }
            SoftButton("Kid Lock", now.model::lock, Modifier.width(118.dp).height(48.dp), glyph = Glyph.LOCK, glyphSize = 16.dp, textSize = 14.sp, spoken = "Kid Lock")
        }
        if (ui.setsSong) { Spacer(Modifier.height(6.dp)); Tips(now); WholeSong(now, Layout.UNFOLDED) } else {
            Box(Modifier.fillMaxWidth().weight(1f).padding(top = 6.dp, bottom = 6.dp).then(now.under)) {
                Row(Modifier.fillMaxSize()) {
                    Column(Modifier.weight(left).fillMaxHeight()) {
                        Tools(now, Layout.UNFOLDED, Modifier.fillMaxWidth().height(50.dp).padding(horizontal = 4.dp))
                        Spacer(Modifier.height(6.dp))
                        Tips(now)
                        PageOrOver(now, Layout.UNFOLDED, Modifier.fillMaxWidth().weight(1f)) { Body(now, Layout.UNFOLDED, Modifier.fillMaxSize()) }
                    }
                    if (right > 0) Box(Modifier.weight(right).fillMaxHeight().padding(start = 14.dp)) {
                        SidePanel(Modifier.matchParentSize())
                        if (!now.besidePads) Box(Modifier.fillMaxSize().padding(horizontal = 8.dp, vertical = 3.dp)) {
                            when {
                                ui.page == Page.SAMPLE -> SoundPanel(now.sound)
                                ui.adds -> Column {
                                    AddHead(now.tape, Modifier.fillMaxWidth())
                                    AddTrack(now.tape, Modifier.weight(1f).padding(top = 6.dp))
                                }
                                else -> ArrangeBeside(now.tape)
                            }
                        }
                    }
                }
                Settings(now, below = false, Modifier.align(Alignment.CenterEnd).fillMaxHeight().fillMaxWidth(.462f)) { TrackSheetBeside(now.tape) }
            }
            Box(now.under) { Foot(now, Layout.UNFOLDED) }
        }
        Box(now.under) { JamBar(now.tape, Layout.UNFOLDED) }
    }
}

@Composable
private fun fm1Page(now: Now): Fm1Page {
    val readout by now.model.readout.collectAsState()
    val knobs = now.sound.ui.fm1Knobs.mapKeys { it.key.removePrefix("fm1:") }
    return Fm1Page(now.ui, readout, now.model.play, now.play.state, knobs, now.model.sound::turn, now.time, { now.model.openPage(Page.PLAY) }, now.model::openDevice, now.tape)
}

@Composable
private fun Cover(now: Now, bars: PaddingValues) = Column(Modifier.fillMaxSize().padding(bars).padding(horizontal = 6.dp)) {
    Tabs(now.tape, now.color, wide = false, Modifier.fillMaxWidth().padding(start = BESIDE_TOMO - 6.dp).then(now.under))
    if (now.ui.setsSong) { Tips(now); WholeSong(now, Layout.COVER) } else BoxWithConstraints(Modifier.fillMaxWidth().weight(1f).then(now.under)) {
        // Picking the drums of a kit needs all the room there is.
        val kit by now.model.kit.state.collectAsState()
        val whole = kit.part != null
        // The sheet stands on the row with the track that he tapped, and nothing under it moves.
        var foot by remember { mutableIntStateOf(0) }
        val under = if (whole) 0.dp else with(LocalDensity.current) { foot.toDp() }
        val high = if (whole) maxHeight - 48.dp else sheetHigh(maxHeight - under - 56.dp)
        val places = now.tape.groove.run { tracks.size + if (canAdd || now.ui.mixes) 1 else 0 }
        val from = if (whole || !now.hasTracks || now.ui.tracksHidden && !now.ui.mixes) null else (now.tape.groove.tracks.indexOf(now.tape.part) + .5f) / places
        PageAndFoot(if (now.besidePads && !whole) high + 4.dp else 0.dp, Modifier.fillMaxSize(), page = {
            Column {
                Tools(now, Layout.COVER, Modifier.fillMaxWidth().padding(horizontal = 4.dp).height(48.dp))
                Spacer(Modifier.height(4.dp))
                if (!now.besidePads) Tips(now)
                PageOrOver(now, Layout.COVER, Modifier.fillMaxWidth().weight(1f).padding(bottom = 4.dp)) { Body(now, Layout.COVER, Modifier.fillMaxSize()) }
            }
        }) { Box(Modifier.onSizeChanged { foot = it.height }) { Foot(now, Layout.COVER) } }
        // The pads have little room now, so what he should know lies over them for a moment and doesn't make them any lower.
        if (now.besidePads) Column(Modifier.padding(top = 52.dp)) { Tips(now) }
        Box(Modifier.matchParentSize().padding(bottom = (under - if (from == null) 0.dp else SHEET_NECK).coerceAtLeast(0.dp)).clipToBounds()) {
            Settings(now, below = true, Modifier.align(Alignment.BottomCenter)) { TrackSheetBelow(now.tape, high, from) }
        }
    }
    Box(now.under) { JamBar(now.tape, Layout.COVER) }
    Spacer(Modifier.height(2.dp))
}

/** On its side the screen is low, so the tabs and the page's own things share one row, and a track's settings stand beside its pads. */
@Composable
private fun Sideways(now: Now, bars: PaddingValues) = Column(Modifier.fillMaxSize().padding(bars).padding(horizontal = 6.dp)) {
    Row(Modifier.fillMaxWidth().padding(start = BESIDE_TOMO - 6.dp).then(now.under), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
        Tabs(now.tape, now.color, wide = false, Modifier.weight(1f))
        if (!now.ui.setsSong) Tools(now, Layout.COVER_SIDEWAYS, Modifier.weight(1.05f).height(48.dp))
    }
    Spacer(Modifier.height(4.dp))
    if (now.ui.setsSong) { Tips(now); WholeSong(now, Layout.COVER_SIDEWAYS) } else Box(Modifier.fillMaxWidth().weight(1f).then(now.under)) {
        Column {
            Tips(now)
            PageOrOver(now, Layout.COVER_SIDEWAYS, Modifier.fillMaxWidth(if (now.besidePads) .48f else 1f).weight(1f).padding(bottom = 2.dp)) { Body(now, Layout.COVER_SIDEWAYS, Modifier.fillMaxSize()) }
            Foot(now, Layout.COVER_SIDEWAYS)
        }
        Settings(now, below = false, Modifier.align(Alignment.CenterEnd).fillMaxHeight().fillMaxWidth(.51f).padding(bottom = 3.dp)) { TrackSheetBeside(now.tape) }
    }
    Box(now.under) { JamBar(now.tape, Layout.COVER_SIDEWAYS) }
    Spacer(Modifier.height(3.dp))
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
        now.jams.message != null && ui.sheet == null && ui.page != Page.SONGS -> Tip(now.jams.message, spot, onClose = model.jams::quietMessage)
        now.jams.lastJam != null && ui.page == Page.PLAY -> Tip("Tomo kept what you played last.", spot, "Open it", model.jams::takeLastJam, model.jams::dropLastJam)
        ui.page == Page.PLAY && ui.deafTo != null -> Tip(ui.deafTo.orEmpty(), spot, "Let Tomo listen", { now.actions.withMicrophone {} })
        ui.page == Page.PLAY && ui.clockTip != null -> Tip(ui.clockTip.orEmpty(), spot, onClose = model::hideClockTip)
        ui.page == Page.PLAY && ui.over == null && ui.liveTip -> Tip("Tap Tomo to play live.", spot, onClose = model::hideLiveTip)
    }
}

// ---- the frame

/** What lies beside the page. */
@Composable
private fun SidePanel(modifier: Modifier) = Spacer(modifier.drawBehind { drawRoundRect(Tomo.Panel, cornerRadius = CornerRadius(28.dp.toPx())) })
