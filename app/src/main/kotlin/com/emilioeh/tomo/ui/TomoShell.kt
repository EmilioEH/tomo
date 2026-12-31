package com.emilioeh.tomo.ui

import com.emilioeh.tomo.fxsample.PadsOrKeys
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
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.emilioeh.tomo.Over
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
import com.emilioeh.tomo.groove.rememberPartFrames
import com.emilioeh.tomo.kidlock.KidLockScreen
import com.emilioeh.tomo.play.NotesButton
import com.emilioeh.tomo.play.NotesSwitch
import com.emilioeh.tomo.play.PartPlay
import com.emilioeh.tomo.play.PlayPage
import com.emilioeh.tomo.play.PlayScreen
import com.emilioeh.tomo.play.PlayView
import com.emilioeh.tomo.play.Strip
import com.emilioeh.tomo.play.ViewSwitch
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
import com.emilioeh.tomo.ui.parts.rememberTaffy
import com.emilioeh.tomo.ui.parts.taffyPath
import com.emilioeh.tomo.ui.theme.Glyph
import com.emilioeh.tomo.ui.theme.GlyphIcon
import com.emilioeh.tomo.ui.theme.Line
import com.emilioeh.tomo.ui.theme.LocalGrain
import com.emilioeh.tomo.ui.theme.LocalLessMotion
import com.emilioeh.tomo.ui.theme.LocalSizes
import com.emilioeh.tomo.ui.theme.Side
import com.emilioeh.tomo.ui.theme.Sizes
import com.emilioeh.tomo.ui.theme.Tomo
import com.emilioeh.tomo.ui.theme.mix
import com.emilioeh.tomo.ui.theme.pebble
import com.emilioeh.tomo.ui.theme.print

/** The three pages, in the order of the rail. */
enum class Page(val word: String, val glyph: Glyph) {
    PLAY("Play", Glyph.PICK),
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
private class Now(val model: TomoModel, val ui: TomoUi, val time: SongTime, val play: PlayPage, val tape: TapePage, val jams: JamsUi, val sound: SoundPage, val status: StatusActions, val actions: ShellActions, val forms: PartForms, val frame: State<Long>, val own: MutableState<Boolean>, val tab: MutableIntState, val chords: ChordRow?) {
    /** Pages are about the chosen part, so Play carries its color. His sounds and the FM-1 have their own. */
    val color get() = when (ui.page) {
        Page.PLAY -> tape.color
        Page.SOUND -> Tomo.Sounds
        Page.FM1 -> Tomo.Mint
    }

    /** Only an FM-1 whose parts cannot be told apart keeps pads of its own on Play. */
    val hasOwnPads get() = ui.fm1Ready && tape.groove.fm1Channels.isEmpty()
    fun openPage(page: Page) = model.openPage(page)

    /** There is something to save. */
    val hasAnything get() = tape.hasMusic || sound.ui.sounds.any { it != null }

    /** The mixer or a part's options take the page's place. On the open screen, a part's options lie beside the pads instead. */
    fun coversPage(layout: Layout) = ui.mixer || (ui.track && (layout != Layout.UNFOLDED || ui.page != Page.PLAY))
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
    val moving by model.sound.moves.state.collectAsState()
    val less = LocalLessMotion.current
    val time = rememberSongTime(ui.beatRuns || ui.metronome || (playing.rhythm && !ui.fm1Ready), { model.phone.nanos }, { model.phone.now.tape.beatsBehind }, { model.lateNanos }, { model.phone.now.tape.let { if (it.playing) it.zeroBeat else 0.0 } }) { model.phone.clock }
    val forms = remember { PartForms() }
    // What the FM-1 plays by itself. Where Tomo hears it, that says it already.
    forms.onNote = { part, note -> if (groove.isOnFm1(part) && !model.fm1IsHeard) model.dance.told(groove.kind(part), low = note.drum == DrumVoice.KICK) }
    var open by remember { mutableStateOf(false) }
    val frame = rememberPartFrames(forms, groove, tape, time, less, always = ui.page == Page.PLAY && (open || ui.arrange) && !groove.steps)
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
        StatusActions(model::openDevice, { model.open(Sheet.TEMPO) }, { model.open(Sheet.KEY) }, { model.open(Sheet.CHORDS) }, model::lock, { model.letKeysPlaySounds(false) }, { model.open(Sheet.SETUP) }, { model.openPage(Page.FM1) }, { model.openPage(Page.PLAY) }),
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
            Layout.UNFOLDED -> if (waits) Spot(RAIL + (across - RAIL) / 2, down * .32f, 400f) else Spot(74f, 68f, 114f)
            Layout.COVER -> if (waits) Spot(across / 2, 100 + (down - 100 - 110) * .37f, minOf(330f, (down - 210) * .62f)) else Spot(62f, 50f, 92f)
            Layout.COVER_SIDEWAYS -> if (waits) Spot(LOW_RAIL + (across - LOW_RAIL) * .27f, (down - 84) / 2, minOf(230f, down - 100)) else Spot(LOW_RAIL / 2 - 1, 33f, 56f)
        }
        val bpm = ui.tempo
        val wide = maxWidth.value
        val tall = maxHeight.value
        TomoOnTop(
            being, model.dance,
            Spot(home.x + left, home.y + top, home.big),
            Spot(maxWidth.value / 2, maxHeight.value / 2, minOf(maxWidth.value, maxHeight.value) * .62f),
            Around(
                together = ui.fm1Ready, recording = jam.recording || moving.recording, braking = tape.now.braking,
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
        if (playing || page.canPlay) Pressable(page.parts::playOrPause, Modifier.size(64.dp), spoken = if (playing) "Pause the jam" else "Play the jam") {
            Spacer(Modifier.size(56.dp).drawWithCache {
                val shape = pebble(Side.LEFT, 3f, size.width / 2, size.height / 2, size.width, size.height)
                onDrawBehind { drawPath(shape, Tomo.Control, alpha = .8f) }
            })
            GlyphIcon(if (playing) Glyph.PAUSE else Glyph.PLAY, 21.dp, Tomo.QuietText, Tomo.Control)
        }
    }
}

private const val RAIL = 98f
private const val LOW_RAIL = 82f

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
        Sheet.JAMS -> JamsSheet(model.jams, now.jams, now.hasAnything, model::closeSheet, inside)
        Sheet.SHARE -> ShareSheet(model.jams, now.jams, model.performances, model::perform, now.tape.hasMusic, now.hasAnything, now.tape.groove.song.size, now.actions.onSend, model::closeSheet, inside)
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

/** Where he is inside the pages, as long as that is nobody else's business. */
private class Places(val view: PlayView, val onView: (PlayView) -> Unit, val tab: Int, val onTab: (Int) -> Unit)

/** An FM-1 without parts has pads of its own, and with it they come first. A take always needs the jam's. */
private fun Now.places(layout: Layout) = Places(
    when {
        ui.arrange && layout != Layout.UNFOLDED -> PlayView.ARRANGE
        own.value && hasOwnPads && !tape.recording -> PlayView.FM1
        else -> PlayView.FREE
    },
    { if (it != PlayView.ARRANGE) own.value = it == PlayView.FM1; model.showArrange(it == PlayView.ARRANGE) },
    tab.intValue, { tab.intValue = it },
)

/** What stands beside Tomo at the top of every page: what this page is about. */
@Composable
private fun Head(now: Now, wide: Boolean, places: Places, modifier: Modifier) = when {
    now.ui.mixer -> MixerHead(now.tape, places.tab, places.onTab, wide, modifier)
    now.ui.track && !(wide && now.ui.page == Page.PLAY) -> TrackHead(now.tape, modifier)
    now.ui.page == Page.PLAY -> PlayHead(now, wide, places, modifier)
    now.ui.page == Page.SOUND -> SoundHead(now.sound, modifier)
    else -> Fm1Head(fm1Page(now), modifier)
}

@Composable
private fun PlayHead(now: Now, wide: Boolean, places: Places, modifier: Modifier) = Row(modifier.height(50.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
    if (wide && !now.hasOwnPads) Line("Free", 25.sp, 800, Modifier.weight(1f).semantics { heading() })
    else ViewSwitch(now.tape, places.view, now.hasOwnPads, wide, places.onView, Modifier.weight(1f))
    // The first step of a jam. Folded, it stands in the top row.
    if (wide) SoftButton("Set up", { now.model.open(Sheet.SETUP) }, Modifier.width(82.dp).height(48.dp), textSize = 15.sp, spoken = "Set up the jam")
    if (places.view == PlayView.FREE && now.tape.kind != GroovePart.DRUMS && !(wide && now.tape.kind == GroovePart.SAMPLES)) NotesSwitch(now.tape, Modifier.weight(1.2f).widthIn(max = 190.dp))
}

@Composable
private fun Body(now: Now, layout: Layout, places: Places, modifier: Modifier) = when (now.ui.page) {
    Page.PLAY -> when (places.view) {
        PlayView.FM1 -> PlayScreen(now.play, layout, modifier)
        PlayView.FREE -> PartPlay(now.tape, layout, { slot -> now.model.sound.choose(slot); now.sound.actions.onMic() }, modifier)
        PlayView.ARRANGE -> ArrangeScreen(now.tape, now.forms, now.frame, layout, modifier)
    }
    Page.SOUND -> SoundScreen(now.sound, layout, modifier)
    Page.FM1 -> Fm1Screen(fm1Page(now), layout, modifier)
}

/** The mixer or a part's options slide in where the page was, never over the bar. */
@Composable
private fun PageOrOver(now: Now, layout: Layout, places: Places, modifier: Modifier, content: @Composable () -> Unit) = Box(modifier) {
    val covered = now.coversPage(layout)
    if (!covered) content()
    val less = LocalLessMotion.current
    AnimatedVisibility(
        covered, Modifier.matchParentSize(),
        enter = if (less) EnterTransition.None else slideInVertically(spring(dampingRatio = .7f, stiffness = 420f)) { it / 5 } + fadeIn(tween(120)),
        exit = ExitTransition.None,
    ) {
        if (now.ui.track) Column {
            if (layout == Layout.UNFOLDED) {
                TrackHead(now.tape, Modifier.fillMaxWidth().padding(start = 62.dp))
                Tips(now, Modifier.padding(start = 62.dp))
            }
            TrackOptions(now.tape, Modifier.weight(1f).widthIn(max = 560.dp).padding(horizontal = 4.dp))
        } else {
            Mixer(now.tape, now.sound, layout, places.tab)
        }
    }
}

@Composable
private fun Unfolded(now: Now, bars: PaddingValues) {
    val places = now.places(Layout.UNFOLDED)
    // How the room is shared between the page and what lies beside it.
    val (left, right) = when (now.ui.page) {
        Page.PLAY -> 456f to 380f
        Page.SOUND -> 430f to 406f
        Page.FM1 -> 1f to 0f
    }
    val covered = now.coversPage(Layout.UNFOLDED)
    BoxWithConstraints(Modifier.fillMaxSize()) {
        if (right > 0 && !covered) SidePanel(Modifier.align(Alignment.CenterEnd).fillMaxHeight().width((maxWidth - RAIL.dp) * (right / (left + right)) + 14.dp))
        PulseLight(now.time.pulse, now.color) // over the panel and under everything on it
        Row(Modifier.fillMaxSize().padding(bars)) {
            Rail(now, Modifier.width(RAIL.dp).fillMaxHeight())
            Column(Modifier.weight(1f).fillMaxHeight().padding(end = 10.dp, bottom = 10.dp)) {
                PageOrOver(now, Layout.UNFOLDED, places, Modifier.fillMaxWidth().weight(1f).padding(top = 14.dp, bottom = 10.dp)) {
                    Row(Modifier.fillMaxSize()) {
                        Column(Modifier.weight(left).fillMaxHeight()) {
                            // Tomo reaches a little into the page here.
                            Head(now, wide = true, places, Modifier.fillMaxWidth().padding(start = 62.dp, end = 4.dp))
                            Tips(now, Modifier.padding(start = 62.dp))
                            Body(now, Layout.UNFOLDED, places, Modifier.weight(1f))
                        }
                        if (right > 0) Box(Modifier.weight(right).fillMaxHeight().padding(start = 26.dp, end = 4.dp)) {
                            when {
                                now.ui.page == Page.SOUND -> SoundPanel(now.sound)
                                now.ui.track -> Column {
                                    TrackHead(now.tape, Modifier.fillMaxWidth())
                                    TrackOptions(now.tape, Modifier.weight(1f).padding(top = 6.dp))
                                }
                                else -> ArrangeScreen(now.tape, now.forms, now.frame, Layout.UNFOLDED)
                            }
                        }
                    }
                }
                JamBar(now.tape, now.forms, now.frame, Layout.UNFOLDED, { now.model.showMixer(!now.ui.mixer) })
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

/** Tomo has the corner to itself: nothing of a page begins further left than this. */
private const val BESIDE_TOMO = 112

@Composable
private fun Cover(now: Now, bars: PaddingValues) = Column(Modifier.fillMaxSize().padding(bars).padding(horizontal = 8.dp)) {
    val places = now.places(Layout.COVER)
    // Two rows share their height with Tomo, so its size costs the pages nothing.
    val beside = Modifier.fillMaxWidth().padding(start = BESIDE_TOMO.dp)
    TopRow(now.ui, now.tape.groove.key, now.chords, now.time.beat, now.status, beside.padding(top = 2.dp)) { CoverChoices(now, places) }
    CoverHead(now, places, beside.height(48.dp))
    Spacer(Modifier.height(4.dp))
    Tips(now)
    PageOrOver(now, Layout.COVER, places, Modifier.fillMaxWidth().weight(1f).padding(bottom = 4.dp)) { Body(now, Layout.COVER, places, Modifier.fillMaxSize()) }
    JamBar(now.tape, now.forms, now.frame, Layout.COVER, { now.model.showMixer(!now.ui.mixer) }, Modifier.padding(bottom = 2.dp))
}

/** At the end of the first row: which half of the page he sees, or the way out of what lies over it. */
@Composable
private fun CoverChoices(now: Now, places: Places) {
    val page = now.tape
    when {
        now.ui.mixer -> SoftButton("Done", { now.model.showMixer(false) }, Modifier.width(72.dp).height(48.dp), textSize = 16.sp)
        now.ui.track -> SoftButton(if (now.ui.over == Over.ADD) "Not now" else "Done", now.model::closeOver, Modifier.width(72.dp).height(48.dp), textSize = 16.sp)
        now.ui.page == Page.SOUND -> if (now.sound.ui.split == null) PadsOrKeys(now.sound, all = false, Modifier.width(158.dp))
        now.ui.page != Page.PLAY -> Unit
        else -> {
            ViewSwitch(page, places.view, now.hasOwnPads, wide = false, places.onView, Modifier.width(if (now.hasOwnPads) 158.dp else 130.dp))
            if (places.view == PlayView.FREE && page.kind != GroovePart.DRUMS) NotesButton(page, Modifier.width(62.dp).height(48.dp))
        }
    }
}

/** The second row: what the page is about, or what is in the loop. */
@Composable
private fun CoverHead(now: Now, places: Places, modifier: Modifier) {
    val page = now.tape
    when {
        now.ui.mixer -> Row(modifier, Arrangement.spacedBy(4.dp), Alignment.CenterVertically) {
            MixerTabs(places.tab, places.onTab, Modifier.weight(1.25f))
            MixerMoves(page, places.tab, Modifier.weight(1f))
        }
        now.ui.track -> TrackHead(page, modifier, done = false)
        now.ui.page == Page.SOUND -> SoundHead(now.sound, modifier)
        now.ui.page == Page.FM1 -> Fm1Head(fm1Page(now), modifier)
        places.view == PlayView.FREE -> Strip(page, modifier, tall = 48.dp)
        places.view == PlayView.ARRANGE -> if (page.groove.steps) StepsHead(page, modifier) else LettersRow(page, modifier)
        else -> Row(modifier.padding(start = 6.dp), verticalAlignment = Alignment.CenterVertically) { Line("The FM-1 plays these pads", 15.sp, 500, color = Tomo.QuietText) }
    }
}

/** On its side the screen is low, so the page buttons go beside the page. */
@Composable
private fun Sideways(now: Now, bars: PaddingValues) = Row(Modifier.fillMaxSize().padding(bars)) {
    val places = now.places(Layout.COVER_SIDEWAYS)
    Column(Modifier.width(LOW_RAIL.dp).fillMaxHeight().padding(top = 62.dp, bottom = 5.dp)) {
        val (name, below) = now.ui.link.inWords(narrow = true)
        Pressable(now.status.onDevice, Modifier.fillMaxWidth().padding(horizontal = 3.dp), spoken = "$name. $below") { Line(name, 14.sp, 700) }
        PageButtons(now, 21.dp, Modifier.fillMaxSize())
    }
    Column(Modifier.weight(1f).fillMaxHeight().padding(end = 8.dp, bottom = 5.dp)) {
        Row(Modifier.fillMaxWidth().padding(top = 3.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Head(now, wide = false, places, Modifier.weight(1f).padding(start = 18.dp))
            TopRow(now.ui, now.tape.groove.key, now.chords, now.time.beat, now.status, named = false)
        }
        Tips(now)
        PageOrOver(now, Layout.COVER_SIDEWAYS, places, Modifier.fillMaxWidth().weight(1f).padding(vertical = 5.dp)) { Body(now, Layout.COVER_SIDEWAYS, places, Modifier.fillMaxSize()) }
        JamBar(now.tape, now.forms, now.frame, Layout.COVER_SIDEWAYS, { now.model.showMixer(!now.ui.mixer) })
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
            val each = size.height / Page.entries.size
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
        now.jams.lastJam != null && ui.page == Page.PLAY -> Tip("Tomo kept your last jam.", spot, "Open it", model.jams::takeLastJam, model.jams::dropLastJam)
        ui.page == Page.PLAY && ui.deafTo != null -> Tip(ui.deafTo.orEmpty(), spot, "Let Tomo listen", { now.actions.withMicrophone {} })
        ui.page == Page.PLAY && ui.clockTip != null -> Tip(ui.clockTip.orEmpty(), spot, onClose = model::hideClockTip)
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
    PageButtons(now, 26.dp, Modifier.fillMaxWidth().weight(1f, fill = false).heightIn(max = 280.dp))
    Spacer(Modifier.weight(.01f))
    RailStatus(now.ui, now.tape.groove.key, now.chords, now.time.beat, now.status)
    Pressable(now.status.onKidLock, Modifier.width(84.dp).height(74.dp), spoken = "Kid Lock") {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            GlyphIcon(Glyph.LOCK, 25.dp, Tomo.QuietText)
            Line("Kid Lock", 14.sp, 700, color = Tomo.QuietText)
        }
    }
}
