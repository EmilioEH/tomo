package com.emilioeh.tomo.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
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
import com.emilioeh.tomo.groove.ArrangeScreen
import com.emilioeh.tomo.groove.LettersRow
import com.emilioeh.tomo.groove.Moment
import com.emilioeh.tomo.groove.PartForms
import com.emilioeh.tomo.groove.StepsHead
import com.emilioeh.tomo.groove.StepsScreen
import com.emilioeh.tomo.groove.rememberPartFrames
import com.emilioeh.tomo.kidlock.KidLockScreen
import com.emilioeh.tomo.play.PadsSwitch
import com.emilioeh.tomo.play.PartPlay
import com.emilioeh.tomo.play.PlayPage
import com.emilioeh.tomo.play.PlayScreen
import com.emilioeh.tomo.play.PlayTools
import com.emilioeh.tomo.play.name
import com.emilioeh.tomo.play.progressionChords
import com.emilioeh.tomo.play.rememberChordNow
import com.emilioeh.tomo.play.spoken
import com.emilioeh.tomo.tape.JamsUi
import com.emilioeh.tomo.tape.TapePage
import com.emilioeh.tomo.tape.beatsIn
import com.emilioeh.tomo.ui.being.Around
import com.emilioeh.tomo.ui.being.Spot
import com.emilioeh.tomo.ui.being.TomoOnTop
import com.emilioeh.tomo.ui.parts.LocalPulse
import com.emilioeh.tomo.ui.parts.Pressable
import com.emilioeh.tomo.ui.parts.PulseLight
import com.emilioeh.tomo.ui.parts.SoftButton
import com.emilioeh.tomo.ui.parts.SongTime
import com.emilioeh.tomo.ui.parts.rememberSongTime
import com.emilioeh.tomo.ui.theme.Glyph
import com.emilioeh.tomo.ui.theme.GlyphIcon
import com.emilioeh.tomo.ui.theme.Side
import com.emilioeh.tomo.ui.theme.pebble
import com.emilioeh.tomo.ui.theme.Line
import com.emilioeh.tomo.ui.theme.LocalLessMotion
import com.emilioeh.tomo.ui.theme.LocalSizes
import com.emilioeh.tomo.ui.theme.Sizes
import com.emilioeh.tomo.ui.theme.Tomo
import com.emilioeh.tomo.ui.theme.mix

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
private class Now(val model: TomoModel, val ui: TomoUi, val time: SongTime, val play: PlayPage, val tape: TapePage, val jams: JamsUi, val sound: SoundPage, val actions: ShellActions, val forms: PartForms, val frame: State<Long>, val own: MutableState<Boolean>, val tab: MutableIntState, val chords: ChordRow?) {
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

    /** There is something to save. */
    val hasAnything get() = tape.hasMusic || sound.ui.sounds.any { it != null }

    /** The mixer or a part's options take the page's place. On the open screen, a part's options lie beside the pads instead. */
    fun coversPage(layout: Layout) = ui.mixer || (ui.track && (layout != Layout.UNFOLDED || ui.page != Page.PLAY))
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
    var open by remember { mutableStateOf(false) }
    val frame = rememberPartFrames(forms, groove, tape, time, less, always = ui.page == Page.ARRANGE || open && ui.page == Page.PLAY && !groove.steps)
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
    val chordNow = rememberChordNow(jam)
    val chords = remember(groove.progression, groove.feeling, groove.key, chordNow) {
        groove.progressionChords.takeIf { it.isNotEmpty() }?.let { four -> ChordRow(four.map { it.name }, chordNow, four.joinToString(" ") { it.spoken }, long = groove.feeling.isNotEmpty()) }
    }
    val now = Now(
        model, ui, time,
        PlayPage(ui, playing, model.play),
        jam,
        jams,
        SoundPage(model.sound, sound, ui.fm1Ready, ui.profile?.keyStyle == KeyStyle.STRUM, ui.keysPlaySounds, soundActions, onXy = { model.open(Sheet.XY) }, onMore = { model.open(Sheet.EFFECTS) }, jam),
        actions, forms, frame, own, tab, chords,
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
        SideEffect { open = layout == Layout.UNFOLDED }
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
            if (layout != Layout.UNFOLDED) PulseLight(time.pulse, now.color)
            CompositionLocalProvider(LocalSizes provides sizes, LocalPulse provides time.pulse) {
                when (layout) {
                    Layout.UNFOLDED -> Unfolded(now, bars)
                    Layout.COVER -> Cover(now, bars)
                    Layout.COVER_SIDEWAYS -> Sideways(now, bars)
                }
            }
        }

        val way = LocalLayoutDirection.current
        val left = bars.calculateLeftPadding(way).value
        val top = bars.calculateTopPadding().value
        val across = maxWidth.value - left - bars.calculateRightPadding(way).value
        val down = maxHeight.value - top - bars.calculateBottomPadding().value
        // With nothing plugged in, the FM-1's page is all about waiting for it, and there Tomo has the floor.
        val waits = ui.page == Page.FM1 && ui.profile == null && ui.over == null
        val home = when (layout) {
            Layout.UNFOLDED -> if (waits) Spot(across / 2, 112 + (down - 112 - 146) * .33f, minOf(330f, (down - 258) * .62f)) else Spot(74f, 62f, 112f)
            Layout.COVER -> if (waits) Spot(across / 2, 100 + (down - 100 - 116) * .37f, minOf(320f, (down - 216) * .6f)) else Spot(62f, 50f, 92f)
            Layout.COVER_SIDEWAYS -> if (waits) Spot(across * .27f, 52 + (down - 52 - 112) / 2, minOf(210f, down - 172)) else Spot(38f, 29f, 54f)
        }
        val bpm = ui.tempo
        val wide = maxWidth.value
        val tall = maxHeight.value
        TomoOnTop(
            being, model.dance,
            Spot(home.x + left, home.y + top, home.big),
            Spot(maxWidth.value / 2, maxHeight.value / 2, minOf(maxWidth.value, maxHeight.value) * .62f),
            Around(
                together = ui.fm1Ready, recording = jam.recording || moving.recording,
                beat = { model.tape.state.value.now.beatsIn(time.tape.doubleValue) ?: -1.0 },
                swapIn = { model.groove.swapBeat.takeIf { it.isFinite() }?.let { (it - time.beats.doubleValue) * 60 / bpm } },
                listen = { dance ->
                    val phone = model.phone
                    dance.listen(phone.levels, phone.fm1Levels, phone.nanos - model.lateNanos) { track -> GroovePart.entries.getOrNull(track)?.let { model.groove.state.value.kind(it) } }
                },
            ),
            opening, onOpened,
            filling = ui.tomoBig,
            stage = Spot(wide / 2, top + down * .48f, minOf(wide * 1.06f, down * .94f)),
            onTap = { if (!less) being.bounce(.6f); model.showTomo(true) },
            onCovered = { covered = it },
            light = { much -> PulseLight(time.pulse, now.color, much = much) },
        ) { BigTomoControls(jam, beside = wide > tall, Modifier.padding(bars)) }
        CompositionLocalProvider(LocalSizes provides sizes) { Sheets(now, Modifier.padding(bars)) }
    }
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
        Sheet.TEMPO -> TempoSheet(model, ui, now.time.beat, inside)
        Sheet.TIMING -> TimingSheet(now.tape, inside)
        Sheet.DEVICE -> DeviceSheet(ui, { model.open(Sheet.FIRMWARE) }, { model.open(Sheet.OUTPUT) }, { model.closeSheet(); now.actions.onCheckSetup() }, model::closeSheet, inside)
        Sheet.FIRMWARE -> FirmwareSheet(ui.link, model::chooseFirmware, model::closeSheet, inside)
        Sheet.KEY -> KeySheet(now.play.state.key, model.play::setKey, model::closeSheet, inside)
        Sheet.CHORDS -> ChordsSheet(now.tape.groove, model.groove, model::closeSheet, inside)
        Sheet.OUTPUT -> OutputSheet(model, ui, { model.open(Sheet.LINE_UP) }, model::closeSheet, inside)
        Sheet.LINE_UP -> LineUpSheet(model, ui, model::closeSheet, inside)
        Sheet.EFFECTS -> EffectsSheet(model.sound, now.sound.ui, model::closeSheet, inside)
        Sheet.XY -> XySheet(model.sound, now.sound.ui, ui.profile?.displayName, model::closeSheet, inside)
        Sheet.RENAME -> RenameSheet(model.sound, now.sound.ui, model::closeSheet, inside)
        Sheet.RENAME_TRACK -> RenameTrackSheet(now.tape, model::closeSheet, inside)
        Sheet.KEEP_SOUND -> KeepSoundSheet(now.tape, model::closeSheet, inside)
        Sheet.RENAME_KEPT -> RenameKeptSheet(now.tape, model::closeSheet, inside)
        null -> Unit
    }
}

// ---- the page, however it is folded

/** The second row, beside Tomo: what is needed for the page he is on. */
@Composable
private fun Tools(now: Now, layout: Layout, modifier: Modifier) {
    val page = now.tape
    val ui = now.ui
    val wide = layout == Layout.UNFOLDED
    when {
        ui.mixer -> MixerHead(page, now.tab.intValue, { now.tab.intValue = it }, wide, modifier)
        ui.track && now.coversPage(layout) -> TrackHead(page, modifier)
        ui.page == Page.PLAY -> Row(modifier, Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
            if (now.hasOwnPads) PadsSwitch(now.ownPads, { now.own.value = it }, Modifier.width(140.dp))
            if (now.ownPads) Line("The FM-1 plays these", 15.sp, 500, Modifier.weight(1f), Tomo.QuietText)
            else PlayTools(page, layout, Modifier.weight(1f), named = wide || !now.hasOwnPads && (layout == Layout.COVER || page.kind == GroovePart.DRUMS))
        }
        ui.page == Page.ARRANGE -> if (page.groove.steps && !wide) StepsHead(page, modifier) else LettersRow(page, modifier)
        ui.page == Page.SAMPLE -> SoundHead(now.sound, modifier, closed = layout == Layout.COVER)
        ui.page == Page.SONGS -> Row(modifier, verticalAlignment = Alignment.CenterVertically) {
            val open = now.jams.open
            Column(Modifier.weight(1f).padding(start = 4.dp)) {
                Line(open?.name ?: "New song", 19.sp, 800, Modifier.semantics { heading() }, Tomo.Gold)
                Line(if (open == null) "Not saved yet" else "Open now", 13.sp, 500, color = Tomo.QuietText)
            }
        }
        else -> Fm1Head(fm1Page(now), modifier)
    }
}

@Composable
private fun Body(now: Now, layout: Layout, modifier: Modifier) = when (now.ui.page) {
    Page.PLAY -> if (now.ownPads) PlayScreen(now.play, layout, modifier) else PartPlay(now.tape, layout, { slot -> now.model.sound.choose(slot); now.sound.actions.onMic() }, modifier)
    Page.ARRANGE -> ArrangeScreen(now.tape, now.forms, now.frame, layout, modifier)
    Page.SAMPLE -> SoundScreen(now.sound, layout, modifier)
    Page.SONGS -> SongsScreen(now.tape, now.jams, now.hasAnything, now.actions.onSend, layout, modifier)
    Page.FM1 -> Fm1Screen(fm1Page(now), layout, modifier)
}

/** The tracks stand beside a page that is about one of them. Arrange has them all in big, and a song is all of them. */
private fun Now.besideTracks(layout: Layout) = when {
    ui.mixer -> false
    ui.track -> true
    else -> when (ui.page) {
        Page.PLAY, Page.SAMPLE -> true
        Page.ARRANGE -> tape.groove.steps && layout != Layout.UNFOLDED
        Page.SONGS -> false
        Page.FM1 -> ui.profile != null
    }
}

/** His tracks, or the slim edge that is left of them. */
@Composable
private fun Tracks(now: Now, layout: Layout) {
    if (!now.besideTracks(layout)) return
    if (now.ui.tracksHidden) TracksEdge(now.tape, { now.model.showTracks(true) }, Modifier.fillMaxHeight())
    else TracksBar(now.tape, now.forms, now.frame, { now.model.showTracks(false) }, Modifier.width(tracksWide(layout)).fillMaxHeight())
}

/** The mixer or a part's options slide in where the page was, never over what stands around it. */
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
        if (now.ui.track) TrackOptions(now.tape, Modifier.widthIn(max = 560.dp).padding(horizontal = 4.dp))
        else Mixer(now.tape, now.sound, layout, now.tab.intValue)
    }
}

/** Tomo has the corner to itself: nothing begins further left than this in the rows beside it. */
private val BESIDE_TOMO = 112.dp
private val BESIDE_TOMO_OPEN = 132.dp
private val BESIDE_TOMO_LOW = 74.dp

/** The foot of every page: the timeline, and right under it what counts for the whole song. */
@Composable
private fun Foot(now: Now, layout: Layout) {
    Timeline(now.tape, layout == Layout.UNFOLDED)
    Spacer(Modifier.height(if (layout == Layout.UNFOLDED) 5.dp else 3.dp))
    JamBar(now.tape, now.chords, layout)
}

@Composable
private fun Unfolded(now: Now, bars: PaddingValues) {
    val covered = now.coversPage(Layout.UNFOLDED)
    val ui = now.ui
    // How the room is shared between the page and what lies beside it.
    val (left, right) = when {
        covered || ui.page == Page.SONGS || ui.page == Page.FM1 -> 1f to 0f
        ui.page == Page.ARRANGE -> 456f to 400f
        ui.page == Page.SAMPLE -> 460f to 396f
        else -> 480f to 376f
    }
    PulseLight(now.time.pulse, now.color) // under everything
    Column(Modifier.fillMaxSize().padding(bars).padding(start = 8.dp, end = 10.dp, bottom = 6.dp)) {
        Row(Modifier.fillMaxWidth().padding(start = BESIDE_TOMO_OPEN - 8.dp, top = 4.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            Tabs(now.tape, now.color, wide = true, Modifier.weight(1f).widthIn(max = 640.dp))
            if (ui.keysPlaySounds) KeysBadge { now.model.letKeysPlaySounds(false) }
            SoftButton("Kid Lock", now.model::lock, Modifier.width(118.dp).height(48.dp), glyph = Glyph.LOCK, glyphSize = 16.dp, textSize = 14.sp, spoken = "Kid Lock")
        }
        Row(Modifier.fillMaxWidth().weight(1f).padding(top = 6.dp, bottom = 6.dp)) {
            Column(Modifier.weight(left).fillMaxHeight()) {
                Tools(now, Layout.UNFOLDED, Modifier.fillMaxWidth().height(50.dp).padding(start = BESIDE_TOMO_OPEN - 8.dp))
                Spacer(Modifier.height(10.dp))
                Tips(now)
                Row(Modifier.fillMaxWidth().weight(1f), Arrangement.spacedBy(10.dp)) {
                    Tracks(now, Layout.UNFOLDED)
                    PageOrOver(now, Layout.UNFOLDED, Modifier.weight(1f).fillMaxHeight()) { Body(now, Layout.UNFOLDED, Modifier.fillMaxSize()) }
                }
            }
            if (right > 0) Box(Modifier.weight(right).fillMaxHeight().padding(start = 14.dp)) {
                SidePanel(Modifier.matchParentSize())
                Box(Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 3.dp)) {
                    when {
                        ui.page == Page.SAMPLE -> SoundPanel(now.sound)
                        ui.page == Page.ARRANGE -> StepsScreen(now.tape, Layout.UNFOLDED, Modifier)
                        ui.track -> Column {
                            TrackHead(now.tape, Modifier.fillMaxWidth())
                            TrackOptions(now.tape, Modifier.weight(1f).padding(top = 6.dp))
                        }
                        else -> ArrangeScreen(now.tape, now.forms, now.frame, Layout.UNFOLDED)
                    }
                }
            }
        }
        Foot(now, Layout.UNFOLDED)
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
    // Two rows share their height with Tomo, so its size costs the pages nothing.
    val beside = Modifier.fillMaxWidth().padding(start = BESIDE_TOMO - 6.dp)
    Tabs(now.tape, now.color, wide = false, beside)
    Tools(now, Layout.COVER, beside.height(48.dp))
    Spacer(Modifier.height(4.dp))
    Tips(now)
    Row(Modifier.fillMaxWidth().weight(1f).padding(bottom = 4.dp), Arrangement.spacedBy(4.dp)) {
        Tracks(now, Layout.COVER)
        PageOrOver(now, Layout.COVER, Modifier.weight(1f).fillMaxHeight()) { Body(now, Layout.COVER, Modifier.fillMaxSize()) }
    }
    Foot(now, Layout.COVER)
    Spacer(Modifier.height(2.dp))
}

/** On its side the screen is low, so the tabs and the page's own things share one row. */
@Composable
private fun Sideways(now: Now, bars: PaddingValues) = Column(Modifier.fillMaxSize().padding(bars).padding(horizontal = 6.dp)) {
    Row(Modifier.fillMaxWidth().padding(start = BESIDE_TOMO_LOW - 6.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
        Tabs(now.tape, now.color, wide = false, Modifier.weight(1f))
        Tools(now, Layout.COVER_SIDEWAYS, Modifier.weight(1.05f).height(48.dp))
    }
    Spacer(Modifier.height(4.dp))
    Tips(now)
    Row(Modifier.fillMaxWidth().weight(1f).padding(bottom = 4.dp), Arrangement.spacedBy(4.dp)) {
        Tracks(now, Layout.COVER_SIDEWAYS)
        PageOrOver(now, Layout.COVER_SIDEWAYS, Modifier.weight(1f).fillMaxHeight()) { Body(now, Layout.COVER_SIDEWAYS, Modifier.fillMaxSize()) }
    }
    Foot(now, Layout.COVER_SIDEWAYS)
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
    }
}

// ---- the frame

/** What lies beside the page. */
@Composable
private fun SidePanel(modifier: Modifier) = Spacer(modifier.drawBehind { drawRoundRect(Tomo.Panel, cornerRadius = CornerRadius(28.dp.toPx())) })
