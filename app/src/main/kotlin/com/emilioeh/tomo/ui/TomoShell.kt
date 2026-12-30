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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.emilioeh.tomo.AppPage
import com.emilioeh.tomo.Sheet
import com.emilioeh.tomo.TomoModel
import com.emilioeh.tomo.TomoUi
import com.emilioeh.tomo.audio.fx.FxKnob
import com.emilioeh.tomo.check.CalibrateSheet
import com.emilioeh.tomo.contracts.PlaySurface
import com.emilioeh.tomo.fxsample.FxSampleScreen
import com.emilioeh.tomo.fxsample.SoundActions
import com.emilioeh.tomo.kidlock.KidLockScreen
import com.emilioeh.tomo.play.DrumsPanel
import com.emilioeh.tomo.play.PlayPage
import com.emilioeh.tomo.play.PlayScreen
import com.emilioeh.tomo.play.QuickSampleStrip
import com.emilioeh.tomo.tape.MiniTapeStrip
import com.emilioeh.tomo.tape.TapeActions
import com.emilioeh.tomo.tape.TapeScreen
import com.emilioeh.tomo.tape.sessions.ExportSheet
import com.emilioeh.tomo.tape.sessions.LastJamBanner
import com.emilioeh.tomo.tape.sessions.SessionSheet
import com.emilioeh.tomo.ui.parts.LinkLight
import com.emilioeh.tomo.ui.parts.Pressable
import com.emilioeh.tomo.ui.parts.rememberBeat
import com.emilioeh.tomo.ui.theme.Glyph
import com.emilioeh.tomo.ui.theme.GlyphIcon
import com.emilioeh.tomo.ui.theme.Line
import com.emilioeh.tomo.ui.theme.LocalGrain
import com.emilioeh.tomo.ui.theme.Side
import com.emilioeh.tomo.ui.theme.Tomo
import com.emilioeh.tomo.ui.theme.lozenge
import com.emilioeh.tomo.ui.theme.pebble
import com.emilioeh.tomo.ui.theme.print

/** The pages that are built. `FM-1` joins in Stage 5; until then it does not show. */
enum class Page(val id: AppPage, val word: String, val glyph: Glyph, val color: Color) {
    PLAY(AppPage.PLAY, "Play", Glyph.PICK, Tomo.Coral),
    TAPE(AppPage.TAPE, "Tape", Glyph.TAPE, Tomo.Gold),
    SOUND(AppPage.SOUND, "Sound", Glyph.MIX, Tomo.Violet),
}

/** What the shell cannot do by itself. */
class ShellActions(
    val onCheckSetup: () -> Unit = {},
    /** Null when Tomo is already pinned to the screen. */
    val onPin: (() -> Unit)? = null,
    val onStartMic: ((Int) -> Unit)? = null,
    val onPickFile: ((Int) -> Unit)? = null,
    val onStartAppCapture: ((Int) -> Unit)? = null,
    val onShareWav: (String) -> Unit = {},
)

/** Everything on the screen: the page, the bar above it, and what slides over it. [bars] is what Android keeps for itself. */
@Composable
fun TomoShell(model: TomoModel, actions: ShellActions, modifier: Modifier = Modifier, bars: PaddingValues = PaddingValues(0.dp)) {
    val ui by model.ui.collectAsState()
    val play by model.play.state.collectAsState()
    val beat = rememberBeat(ui.metronome || ui.tape.playing || (play.rhythm && !ui.fm1Ready)) { model.phone.clock }
    val page = PlayPage(ui, play, model.play, onKey = { model.open(Sheet.KEY) }, onSound = { model.open(Sheet.SOUND) })
    val status = StatusActions(model::openDevice, { model.open(Sheet.TEMPO) }, model::lock)
    val tape = TapeActions(
        onTapTrack = model::tapTrack,
        onSelectTrack = model::selectTrack,
        onSetPlaying = model::setTapePlaying,
        onTapeStop = model::setTapeStop,
        onLoopBars = model::setLoopBars,
        onSource = model::setRecordSource,
        onClockMode = model::setClockMode,
        onSyncBarOne = { model.syncBarOne(System.nanoTime()) },
        onTrackVolume = model::setTrackVolume,
        onTrackLength = model::setTrackLength,
        onOverdub = model::setOverdub,
        onUndo = model::undoTrack,
        onClear = model::clearTrack,
        onWarmth = { model.setFx(FxKnob.WARMTH, it) },
        onOpenSessions = { model.open(Sheet.SESSIONS) },
        onConfirmBpm = model::confirmBpmChange,
        onCancelBpm = model::cancelBpmChange,
        onDismissNotice = model::dismissSaveNotice,
    )
    val sound = SoundActions(
        onFx = model::setFx,
        onPreset = model::applyPreset,
        onTab = model::selectSoundTab,
        onSelectSlot = model::selectSampleSlot,
        onStartMic = { slot -> actions.onStartMic?.invoke(slot) ?: model.startMicSampling(slot) },
        onPickFile = { slot -> actions.onPickFile?.invoke(slot) },
        onStartAppCapture = { slot -> actions.onStartAppCapture?.invoke(slot) ?: model.beginAppSampling(slot) },
        onStopCapture = model::stopSampling,
        onTrim = model::trimSample,
        onMode = model::setSampleMode,
        onReverse = model::toggleSampleReverse,
        onNormalize = model::toggleSampleNormalize,
        onClearSlot = model::clearSampleSlot,
        onNoteOn = { slot, note -> model.sampleOn(slot, note) },
        onNoteOff = { slot, note -> model.sampleOff(slot, note) },
        onXyMode = model::setXyModeFm1,
        onXyMove = model::moveXy,
        onSaveXyPreset = model::saveXyPreset,
        onApplyXyPreset = model::applyXyPreset,
        onDismissSampleNotice = model::dismissSampleNotice,
    )

    BoxWithConstraints(modifier.fillMaxSize().background(Tomo.Night)) {
        val layout = layoutFor(maxWidth.value, maxHeight.value)
        if (ui.kidLock) {
            KidLockScreen(model.play, play, beat, pairs = if (layout == Layout.UNFOLDED) 3 else 2, strings = if (layout == Layout.UNFOLDED) 9 else 6, actions.onPin, model::unlock, bars)
            return@BoxWithConstraints
        }
        if (layout == Layout.UNFOLDED) {
            Unfolded(model, ui, beat, page, tape, sound, status, bars)
        } else {
            Cover(model, ui, beat, page, tape, sound, status, layout, bars)
        }

        val inside = Modifier.padding(bars)
        when (ui.sheet) {
            Sheet.TEMPO -> TempoSheet(
                ui, beat, model::requestBpmChange, model::tapTempo, model::setMetronome, model::closeSheet, inside,
                onConfirmBpm = model::confirmBpmChange,
                onCancelBpm = model::cancelBpmChange,
            )
            Sheet.DEVICE -> DeviceSheet(
                ui, { model.open(Sheet.FIRMWARE) }, { model.closeSheet(); actions.onCheckSetup() }, model::closeSheet, inside,
                onCalibrate = { model.open(Sheet.CALIBRATE) },
            )
            Sheet.FIRMWARE -> FirmwareSheet(ui.link, model::chooseFirmware, model::closeSheet, inside)
            Sheet.KEY -> KeySheet(play.key, model.play::setKey, model::closeSheet, inside)
            Sheet.SOUND -> SoundSheet(ui.sound, model::setSound, model::closeSheet, inside)
            Sheet.SESSIONS -> SessionSheet(
                ui, model::saveSession, model::loadSession, model::deleteSession,
                { model.open(Sheet.CALIBRATE) }, model::closeSheet, inside,
                onExport = { model.open(Sheet.EXPORT) },
            )
            Sheet.CALIBRATE -> CalibrateSheet(
                ui, model::recordCalibrationTap, model::saveCalibratedTrim, model::resetCalibratedTrim, model::closeSheet, inside,
            )
            Sheet.EXPORT -> ExportSheet(
                ui, model::setExportRepeats, model::exportWav, model::cancelExport, actions.onShareWav, model::closeSheet, inside,
            )
            null -> Unit
        }
    }
}

@Composable
private fun Unfolded(
    model: TomoModel,
    ui: TomoUi,
    beat: State<Float>,
    page: PlayPage,
    tape: TapeActions,
    sound: SoundActions,
    status: StatusActions,
    bars: PaddingValues,
) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val drums = ui.surface == PlaySurface.CHORDS_AND_RIBBON && !ui.fm1Ready
    val showPlaySide = ui.page == AppPage.PLAY && maxWidth > maxHeight
    val showSidePanel = showPlaySide || ui.page == AppPage.TAPE
    var samplesExpanded by remember { mutableStateOf(false) }
    if (showSidePanel) SidePanel(Modifier.align(Alignment.CenterEnd).fillMaxHeight().width(maxWidth * .31f))
    Row(Modifier.fillMaxSize().padding(bars)) {
        Rail(ui, beat, status, model::selectPage, Modifier.width(88.dp).fillMaxHeight())
        when (ui.page) {
            AppPage.TAPE -> Column(Modifier.weight(1f).fillMaxHeight().padding(start = 6.dp, end = 6.dp, bottom = 14.dp)) {
                WideStatusBar(ui, beat, status, Modifier.padding(horizontal = 4.dp))
                Problem(model, ui)
                if (ui.lastJamAvailable) LastJam(model)
                TapeScreen(ui, beat, Layout.UNFOLDED, tape, Modifier.weight(1f))
            }
            AppPage.SOUND -> Column(Modifier.weight(1f).fillMaxHeight().padding(start = 6.dp, end = 12.dp, bottom = 14.dp)) {
                WideStatusBar(ui, beat, status, Modifier.padding(horizontal = 4.dp))
                Problem(model, ui)
                if (ui.lastJamAvailable) LastJam(model)
                FxSampleScreen(ui, Layout.UNFOLDED, sound, Modifier.weight(1f))
            }
            else -> {
                Column(Modifier.weight(if (showPlaySide) 560f else 1f).fillMaxHeight().padding(start = 6.dp, end = 6.dp, bottom = 14.dp)) {
                    WideStatusBar(ui, beat, status, Modifier.padding(horizontal = 4.dp))
                    Problem(model, ui)
                    if (ui.lastJamAvailable) LastJam(model)
                    PlayScreen(page, Layout.UNFOLDED, Modifier.weight(1f))
                    if (drums && !showPlaySide) DrumsPanel(page, 4, Modifier.height(210.dp).padding(top = 14.dp))
                }
                if (showPlaySide) {
                    val loadedMask = ui.sampleSlots.fold(0) { acc, s -> if (s.hasSound) acc or (1 shl s.slot) else acc }
                    Column(
                        Modifier.weight(290f).fillMaxHeight().padding(start = 24.dp, end = 12.dp, top = 12.dp, bottom = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        MiniTapeStrip(ui, beat, model::tapTrack, { model.selectPage(AppPage.TAPE) })
                        QuickSampleStrip(
                            loadedMask = loadedMask,
                            playingMask = ui.soundsPlaying,
                            expanded = samplesExpanded,
                            onToggleExpand = { samplesExpanded = !samplesExpanded },
                            onTrigger = { slot -> model.sampleOn(slot) },
                            onOpenSound = { model.selectPage(AppPage.SOUND) },
                        )
                        if (drums) DrumsPanel(page, 2, Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun Cover(
    model: TomoModel,
    ui: TomoUi,
    beat: State<Float>,
    page: PlayPage,
    tape: TapeActions,
    sound: SoundActions,
    status: StatusActions,
    layout: Layout,
    bars: PaddingValues,
) = Column(Modifier.fillMaxSize().padding(bars).padding(horizontal = 8.dp)) {
    NarrowStatusBar(ui, beat, status)
    Problem(model, ui)
    if (ui.lastJamAvailable) LastJam(model)
    Box(Modifier.weight(1f).padding(top = 4.dp, bottom = 6.dp)) {
        when (ui.page) {
            AppPage.TAPE -> TapeScreen(ui, beat, layout, tape)
            AppPage.SOUND -> FxSampleScreen(ui, layout, sound)
            else -> PlayScreen(page, layout)
        }
    }
    if (Page.entries.size > 1) {
        CoverNavBar(ui.page, model::selectPage, Modifier.padding(bottom = 4.dp))
    }
}

@Composable
private fun LastJam(model: TomoModel) = LastJamBanner(
    onOpen = model::restoreLastJam,
    onDismiss = model::dismissLastJam,
    modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
)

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
private fun Rail(ui: TomoUi, beat: State<Float>, status: StatusActions, onPage: (AppPage) -> Unit, modifier: Modifier) =
    Column(modifier.padding(vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Pressable(status.onDevice, spoken = "FM-1 details") { LinkLight(ui.link.closeness(), beat, Modifier.size(84.dp, 76.dp)) }
        Spacer(Modifier.height(16.dp))
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Page.entries.forEach { RailItem(it, chosen = it.id == ui.page, onClick = { onPage(it.id) }) }
        }
        Spacer(Modifier.weight(1f))
        Pressable(status.onKidLock, Modifier.width(80.dp).height(76.dp), spoken = "Kid Lock") {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(9.dp)) {
                GlyphIcon(Glyph.LOCK, 26.dp, Tomo.QuietText)
                Line("Kid Lock", 14.sp, 700, color = Tomo.QuietText)
            }
        }
    }

@Composable
private fun RailItem(page: Page, chosen: Boolean, onClick: () -> Unit) {
    val grain = LocalGrain.current
    val ink = if (chosen) Tomo.Ink else Tomo.QuietText
    val side = if (page.ordinal % 2 == 0) Side.LEFT else Side.RIGHT
    Pressable(onClick, Modifier.size(78.dp, 88.dp).semantics { selected = chosen }, spoken = page.word) {
        Spacer(
            Modifier.matchParentSize().drawWithCache {
                val shape = pebble(side, page.ordinal * 3f + 2, size.width / 2, size.height / 2, 71.dp.toPx(), 84.dp.toPx())
                onDrawBehind { if (chosen) print(shape, page.color, grain) }
            },
        )
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            GlyphIcon(page.glyph, 26.dp, ink, if (chosen) page.color else Tomo.Night)
            Line(page.word, 14.sp, 700, color = ink)
        }
    }
}

@Composable
private fun CoverNavBar(active: AppPage, onPage: (AppPage) -> Unit, modifier: Modifier = Modifier) {
    val grain = LocalGrain.current
    Row(
        modifier.fillMaxWidth().heightIn(min = 56.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Page.entries.forEach { page ->
            val chosen = page.id == active
            val ink = if (chosen) Tomo.Ink else Tomo.QuietText
            Pressable(
                onClick = { onPage(page.id) },
                modifier = Modifier.weight(1f).heightIn(min = 52.dp).semantics { selected = chosen },
                spoken = page.word,
            ) {
                Spacer(
                    Modifier.matchParentSize().drawWithCache {
                        val pill = lozenge(0f, 0f, size.width, size.height)
                        onDrawBehind { if (chosen) print(pill, page.color, grain) else print(pill, Tomo.Panel) }
                    },
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    GlyphIcon(page.glyph, 20.dp, ink, if (chosen) page.color else Tomo.Panel)
                    Line(page.word, 14.sp, 700, color = ink)
                }
            }
        }
    }
}
