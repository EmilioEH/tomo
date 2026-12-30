package com.emilioeh.tomo.tape

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.emilioeh.tomo.ClockMode
import com.emilioeh.tomo.TomoUi
import com.emilioeh.tomo.audio.fx.FxKnob
import com.emilioeh.tomo.audio.tape.LoopSnapshot
import com.emilioeh.tomo.audio.tape.RecordSource
import com.emilioeh.tomo.ui.Layout
import com.emilioeh.tomo.ui.Notice
import com.emilioeh.tomo.ui.parts.ButtonRow
import com.emilioeh.tomo.ui.parts.ChoiceItem
import com.emilioeh.tomo.ui.parts.SegmentedChoice
import com.emilioeh.tomo.ui.parts.SoftButton
import com.emilioeh.tomo.ui.parts.TaperedSlider
import com.emilioeh.tomo.ui.parts.TwoStepButton
import com.emilioeh.tomo.ui.theme.Glyph
import com.emilioeh.tomo.ui.theme.Line
import com.emilioeh.tomo.ui.theme.Tomo
import com.emilioeh.tomo.ui.theme.lozenge
import com.emilioeh.tomo.ui.theme.print
import androidx.compose.ui.draw.drawWithCache

class TapeActions(
    val onTapTrack: (Int) -> Unit,
    val onSelectTrack: (Int) -> Unit,
    val onSetPlaying: (Boolean) -> Unit,
    val onTapeStop: (Boolean) -> Unit,
    val onLoopBars: (Int) -> Unit,
    val onSource: (RecordSource) -> Unit,
    val onClockMode: (ClockMode) -> Unit,
    val onSyncBarOne: () -> Unit,
    val onTrackVolume: (Int, Float) -> Unit,
    val onTrackLength: (Int, Float) -> Unit,
    val onOverdub: (Int, Boolean) -> Unit,
    val onUndo: (Int) -> Unit,
    val onClear: (Int) -> Unit,
    val onWarmth: (Float) -> Unit,
    val onOpenSessions: () -> Unit,
    val onConfirmBpm: () -> Unit,
    val onCancelBpm: () -> Unit,
    val onDismissNotice: () -> Unit,
)

private val LENGTH_CHOICES = listOf(0.5f to "½x", 1f to "1x", 2f to "2x")

@Composable
fun TapeScreen(
    ui: TomoUi,
    beat: State<Float>,
    layout: Layout,
    actions: TapeActions,
    modifier: Modifier = Modifier,
) {
    val selected = ui.selectedTrack.coerceIn(0, ui.tape.loops.lastIndex)
    val track = ui.tape.loops[selected]
    val warmth = ui.fx[FxKnob.WARMTH] ?: 0f

    if (layout == Layout.UNFOLDED) {
        Row(modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(18.dp)) {
            Column(Modifier.weight(560f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                TapeHeader(ui, compact = false, actions.onLoopBars, actions.onSource, actions.onClockMode, actions.onSyncBarOne, actions.onOpenSessions)
                TapeWarnings(ui, actions)
                LoopGrid(ui, beat, actions, Modifier.weight(1f))
                TransportAndWarmth(ui, warmth, actions)
            }
            TrackPanel(
                index = selected,
                track = track,
                fm1Ready = ui.fm1Ready,
                kidLock = ui.kidLock,
                onSelect = actions.onSelectTrack,
                onVolume = { actions.onTrackVolume(selected, it) },
                onLength = { actions.onTrackLength(selected, it) },
                onOverdub = { actions.onOverdub(selected, !track.overdub) },
                onUndo = { actions.onUndo(selected) },
                onClear = { actions.onClear(selected) },
                modifier = Modifier.weight(290f).fillMaxHeight().padding(start = 18.dp, end = 8.dp, top = 12.dp),
            )
        }
    } else {
        Column(
            modifier.fillMaxSize().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            TapeHeader(ui, compact = true, actions.onLoopBars, actions.onSource, actions.onClockMode, actions.onSyncBarOne, actions.onOpenSessions)
            TapeWarnings(ui, actions)
            LoopGrid(ui, beat, actions, Modifier.fillMaxWidth().height(290.dp))
            TransportAndWarmth(ui, warmth, actions)
            TrackPanel(
                index = selected,
                track = track,
                fm1Ready = ui.fm1Ready,
                kidLock = ui.kidLock,
                onSelect = actions.onSelectTrack,
                onVolume = { actions.onTrackVolume(selected, it) },
                onLength = { actions.onTrackLength(selected, it) },
                onOverdub = { actions.onOverdub(selected, !track.overdub) },
                onUndo = { actions.onUndo(selected) },
                onClear = { actions.onClear(selected) },
                compact = true,
                modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
            )
        }
    }
}

@Composable
private fun TapeWarnings(ui: TomoUi, actions: TapeActions) {
    ui.tempoWarnPendingBpm?.let { nextBpm ->
        Column(
            Modifier
                .fillMaxWidth()
                .background(Tomo.Panel, RoundedCornerShape(24.dp))
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Notice("Changing tempo from ${ui.bpm} to $nextBpm will pitch your loops like tape.")
            ButtonRow(Modifier.fillMaxWidth()) {
                SoftButton("Change tempo", actions.onConfirmBpm, Modifier.weight(1f), fill = Tomo.Gold)
                SoftButton("Keep ${ui.bpm}", actions.onCancelBpm, Modifier.weight(1f))
            }
        }
    }
    ui.saveNotice?.let { msg ->
        Row(
            Modifier
                .fillMaxWidth()
                .background(Tomo.Panel, RoundedCornerShape(20.dp))
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Notice(msg, Modifier.weight(1f))
            SoftButton("OK", actions.onDismissNotice, textSize = 14.sp)
        }
    }
}

@Composable
private fun LoopGrid(ui: TomoUi, beat: State<Float>, actions: TapeActions, modifier: Modifier) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LoopPad(0, ui.tape.loops[0], ui.selectedTrack == 0, ui.fm1Ready, beat, { actions.onTapTrack(0) }, Modifier.weight(1f).fillMaxHeight())
            LoopPad(1, ui.tape.loops[1], ui.selectedTrack == 1, ui.fm1Ready, beat, { actions.onTapTrack(1) }, Modifier.weight(1f).fillMaxHeight())
        }
        Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LoopPad(2, ui.tape.loops[2], ui.selectedTrack == 2, ui.fm1Ready, beat, { actions.onTapTrack(2) }, Modifier.weight(1f).fillMaxHeight())
            LoopPad(3, ui.tape.loops[3], ui.selectedTrack == 3, ui.fm1Ready, beat, { actions.onTapTrack(3) }, Modifier.weight(1f).fillMaxHeight())
        }
    }
}

@Composable
private fun TransportAndWarmth(ui: TomoUi, warmth: Float, actions: TapeActions) {
    val accent = Tomo.hot(ui.fm1Ready)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ButtonRow(Modifier.fillMaxWidth()) {
            SoftButton(
                label = if (ui.tape.playing) "Pause" else "Play",
                onClick = { actions.onSetPlaying(!ui.tape.playing) },
                modifier = Modifier.weight(1f).height(58.dp),
                fill = if (ui.tape.playing) accent else Tomo.Control,
                glyph = if (ui.tape.playing) Glyph.PAUSE else Glyph.PLAY,
                textSize = 18.sp,
                spoken = if (ui.tape.playing) "Pause loops" else "Play loops",
            )
            // Hold-to-brake Tape Stop
            Box(
                Modifier
                    .weight(1f)
                    .heightIn(min = 58.dp)
                    .semantics(mergeDescendants = true) {
                        contentDescription = if (ui.tape.braking) "Tape Stop braking" else "Hold for Tape Stop"
                    }
                    .pointerInput(Unit) {
                        detectTapGestures(
                            onPress = {
                                actions.onTapeStop(true)
                                tryAwaitRelease()
                                actions.onTapeStop(false)
                            },
                        )
                    }
                    .drawWithCache {
                        val shape = lozenge(0f, 0f, size.width, size.height)
                        onDrawBehind { print(shape, if (ui.tape.braking) Tomo.Coral else Tomo.Control) }
                    },
                contentAlignment = Alignment.Center,
            ) {
                Line(
                    if (ui.tape.braking) "Braking..." else "Tape Stop",
                    17.sp,
                    700,
                    color = if (ui.tape.braking) Tomo.Ink else Tomo.Text,
                )
            }
        }
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Line("Warmth", 15.sp, 700, color = Tomo.QuietText)
            TaperedSlider(
                value = warmth,
                onValueChange = actions.onWarmth,
                label = "Warmth",
                color = Tomo.Violet,
                modifier = Modifier.weight(1f).height(48.dp),
                spoken = "Tape warmth",
            )
        }
    }
}

@Composable
private fun TrackPanel(
    index: Int,
    track: LoopSnapshot,
    fm1Ready: Boolean,
    kidLock: Boolean,
    onSelect: (Int) -> Unit,
    onVolume: (Float) -> Unit,
    onLength: (Float) -> Unit,
    onOverdub: () -> Unit,
    onUndo: () -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    val accent = Tomo.hot(fm1Ready)
    Column(modifier, verticalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 12.dp)) {
        Line("Track ${index + 1}", if (compact) 18.sp else 23.sp, 800, Modifier.semantics { heading() })
        SegmentedChoice(
            items = (0..3).map { ChoiceItem("${it + 1}", spoken = "Select track ${it + 1}") },
            selectedIndex = index,
            onSelect = onSelect,
            color = accent,
            modifier = Modifier.fillMaxWidth(),
            textSize = 14.sp,
        )
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Line("Volume", 14.sp, 500, color = Tomo.QuietText)
            TaperedSlider(
                value = track.volume,
                onValueChange = onVolume,
                label = "Track ${index + 1} volume",
                color = if (track.hasFm1 && !track.hasPhone) Tomo.Mint else Tomo.Coral,
                modifier = Modifier.weight(1f).height(48.dp),
            )
        }
        SegmentedChoice(
            items = LENGTH_CHOICES.map { (_, l) -> ChoiceItem(l, spoken = "Loop length $l") },
            selectedIndex = LENGTH_CHOICES.indexOfFirst { it.first == track.times }.coerceAtLeast(1),
            onSelect = { onLength(LENGTH_CHOICES[it].first) },
            color = Tomo.Violet,
            modifier = Modifier.fillMaxWidth(),
            textSize = 14.sp,
        )
        ButtonRow(Modifier.fillMaxWidth()) {
            SoftButton(
                label = "Add a layer",
                onClick = onOverdub,
                modifier = Modifier.weight(1f),
                on = track.overdub,
                fill = if (track.overdub) Tomo.Coral else Tomo.Control,
                glyph = Glyph.LAYER,
                textSize = 15.sp,
            )
            SoftButton(
                label = "Undo",
                onClick = onUndo,
                glyph = Glyph.UNDO,
                textSize = 15.sp,
                spoken = "Undo track ${index + 1}",
            )
        }
        if (!kidLock) {
            TwoStepButton(
                label = "Hold to erase",
                confirmLabel = "Tap again to erase",
                onConfirm = onClear,
                modifier = Modifier.fillMaxWidth(),
                glyph = Glyph.CLOSE,
            )
        }
        if (!compact) Spacer(Modifier.weight(1f))
    }
}
