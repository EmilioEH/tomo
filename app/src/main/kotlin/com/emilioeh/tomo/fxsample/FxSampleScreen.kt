package com.emilioeh.tomo.fxsample

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.emilioeh.tomo.TomoUi
import com.emilioeh.tomo.audio.fx.EchoTime
import com.emilioeh.tomo.audio.fx.FxKnob
import com.emilioeh.tomo.audio.fx.FxPreset
import com.emilioeh.tomo.audio.sampler.HOME_NOTE
import com.emilioeh.tomo.contracts.LinkState
import com.emilioeh.tomo.contracts.SampleMode
import com.emilioeh.tomo.contracts.XyPreset
import com.emilioeh.tomo.ui.Layout
import com.emilioeh.tomo.ui.Notice
import com.emilioeh.tomo.ui.parts.ButtonRow
import com.emilioeh.tomo.ui.parts.ChoiceItem
import com.emilioeh.tomo.ui.parts.SegmentedChoice
import com.emilioeh.tomo.ui.parts.SoftButton
import com.emilioeh.tomo.ui.parts.TaperedSlider
import com.emilioeh.tomo.ui.theme.Glyph
import com.emilioeh.tomo.ui.theme.Line
import com.emilioeh.tomo.ui.theme.Tomo
import java.util.Locale

class SoundActions(
    val onFx: (FxKnob, Float) -> Unit,
    val onPreset: (FxPreset) -> Unit,
    val onTab: (Int) -> Unit,
    val onSelectSlot: (Int) -> Unit,
    val onStartMic: (Int) -> Unit,
    val onPickFile: (Int) -> Unit,
    val onStartAppCapture: (Int) -> Unit,
    val onStopCapture: (keep: Boolean) -> Unit,
    val onTrim: (Int, Float, Float) -> Unit,
    val onMode: (Int, SampleMode) -> Unit,
    val onReverse: (Int) -> Unit,
    val onNormalize: (Int) -> Unit,
    val onClearSlot: (Int) -> Unit,
    val onNoteOn: (Int, Int) -> Unit,
    val onNoteOff: (Int, Int) -> Unit,
    val onXyMode: (Boolean) -> Unit,
    val onXyMove: (Float, Float) -> Unit,
    val onSaveXyPreset: () -> Unit,
    val onApplyXyPreset: (XyPreset) -> Unit,
    val onDismissSampleNotice: () -> Unit,
)

/** Plain-English names only. Never use technical synth words on the Sound page. */
fun fxWord(knob: FxKnob): String = when (knob) {
    FxKnob.FILTER -> "Bright"
    FxKnob.RESONANCE -> "Sharp"
    FxKnob.WARMTH -> "Warmth"
    FxKnob.PUNCH -> "Punch"
    FxKnob.ECHO -> "Echo"
    FxKnob.ECHO_TIME -> "Echo time"
    FxKnob.SPACE -> "Space"
}

private fun presetWord(preset: FxPreset): String = when (preset) {
    FxPreset.CLEAN -> "Clean"
    FxPreset.WARM_CASSETTE -> "Warm tape"
    FxPreset.DREAMY_HARP -> "Dreamy harp"
    FxPreset.DUB_ECHO -> "Big echo"
    FxPreset.LO_FI_TOY -> "Toy radio"
}

private val ECHO_LABELS = mapOf(
    EchoTime.EIGHTH to "1/8",
    EchoTime.DOTTED_EIGHTH to "1/8D",
    EchoTime.QUARTER to "1/4",
    EchoTime.DOTTED_QUARTER to "1/4D",
    EchoTime.HALF to "1/2",
)

private val SAMPLE_MODES = listOf(
    SampleMode.ONE_SHOT to "Play once",
    SampleMode.LOOP to "Repeat",
    SampleMode.GATE to "While held",
)

@Composable
fun FxSampleScreen(
    ui: TomoUi,
    layout: Layout,
    actions: SoundActions,
    modifier: Modifier = Modifier,
) {
    if (ui.sampling.active) {
        RecordingView(ui, actions, modifier)
        return
    }

    if (layout == Layout.UNFOLDED) {
        Row(modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(18.dp)) {
            EffectsColumn(ui, actions, Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()))
            SoundsColumn(ui, actions, Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()))
        }
    } else {
        Column(modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SegmentedChoice(
                items = listOf(
                    ChoiceItem("Effects", spoken = "Effects tab"),
                    ChoiceItem("Sounds", spoken = "Sounds tab"),
                ),
                selectedIndex = ui.soundTab.coerceIn(0, 1),
                onSelect = actions.onTab,
                color = Tomo.Violet,
                modifier = Modifier.fillMaxWidth(),
            )
            Box(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                if (ui.soundTab == 0) EffectsColumn(ui, actions, Modifier.fillMaxWidth())
                else SoundsColumn(ui, actions, Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun RecordingView(ui: TomoUi, actions: SoundActions, modifier: Modifier) {
    Column(
        modifier
            .fillMaxSize()
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            Modifier
                .size(164.dp)
                .background(Tomo.Coral, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Line(String.format(Locale.US, "%.1fs", ui.sampling.seconds), 32.sp, 900, color = Tomo.Ink)
        }
        Spacer(Modifier.height(18.dp))
        Line("Recording to S${ui.sampling.slot + 1}", 22.sp, 800)
        ui.sampling.notice?.let {
            Spacer(Modifier.height(8.dp))
            Notice(it)
        }
        Spacer(Modifier.height(22.dp))
        ButtonRow(Modifier.fillMaxWidth()) {
            SoftButton("Keep it", { actions.onStopCapture(true) }, Modifier.weight(1f).height(64.dp), fill = Tomo.Mint, textSize = 18.sp)
            SoftButton("Throw away", { actions.onStopCapture(false) }, Modifier.weight(1f).height(64.dp), textSize = 18.sp)
        }
    }
}

@Composable
private fun EffectsColumn(ui: TomoUi, actions: SoundActions, modifier: Modifier) {
    val liveKnobs = (ui.link as? LinkState.Ready)?.profile?.knobs?.filter { it.live }.orEmpty()
    val fm1Available = liveKnobs.isNotEmpty()
    val fm1Mode = fm1Available && ui.xyModeFm1
    val xyX = if (fm1Mode) liveKnobs.first().label else fxWord(FxKnob.FILTER)
    val xyY = if (fm1Mode) liveKnobs.getOrElse(1) { liveKnobs.first() }.label else fxWord(FxKnob.SPACE)
    val fwKey = (ui.link as? LinkState.Ready)?.profile?.id?.name ?: "PHONE"

    Column(modifier.padding(bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Line("Effects", 22.sp, 800, Modifier.semantics { heading() })
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            FxPreset.entries.chunked(3).forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    row.forEach { preset ->
                        SoftButton(
                            label = presetWord(preset),
                            onClick = { actions.onPreset(preset) },
                            modifier = Modifier.weight(1f),
                            on = ui.activePreset == preset,
                            fill = if (ui.activePreset == preset) Tomo.Violet else Tomo.Control,
                            textSize = 14.sp,
                        )
                    }
                    repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }

        listOf(FxKnob.FILTER, FxKnob.RESONANCE, FxKnob.WARMTH, FxKnob.PUNCH, FxKnob.ECHO, FxKnob.SPACE).forEach { knob ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Line(fxWord(knob), 15.sp, 700, Modifier.padding(end = 4.dp), Tomo.QuietText)
                TaperedSlider(
                    value = ui.fx[knob] ?: knob.start,
                    onValueChange = { actions.onFx(knob, it) },
                    label = fxWord(knob),
                    color = if (knob == FxKnob.WARMTH) Tomo.Coral else Tomo.Violet,
                    modifier = Modifier.weight(1f).height(48.dp),
                )
            }
            if (knob == FxKnob.ECHO) {
                val echoTime = EchoTime.of(ui.fx[FxKnob.ECHO_TIME] ?: EchoTime.DOTTED_EIGHTH.knob)
                SegmentedChoice(
                    items = EchoTime.entries.map { ChoiceItem(ECHO_LABELS.getValue(it), spoken = "Echo time ${ECHO_LABELS.getValue(it)}") },
                    selectedIndex = echoTime.ordinal,
                    onSelect = { actions.onFx(FxKnob.ECHO_TIME, EchoTime.entries[it].knob) },
                    color = Tomo.Violet,
                    modifier = Modifier.fillMaxWidth(),
                    textSize = 13.sp,
                )
            }
        }

        XyPad(
            x = ui.xyX,
            y = ui.xyY,
            xLabel = xyX,
            yLabel = xyY,
            fm1Mode = fm1Mode,
            fm1Available = fm1Available,
            presets = ui.xyPresets[fwKey].orEmpty(),
            onModeChange = actions.onXyMode,
            onMove = actions.onXyMove,
            onSavePreset = actions.onSaveXyPreset,
            onApplyPreset = actions.onApplyXyPreset,
        )
    }
}

@Composable
private fun SoundsColumn(ui: TomoUi, actions: SoundActions, modifier: Modifier) {
    val slotIndex = ui.selectedSampleSlot.coerceIn(0, ui.sampleSlots.lastIndex)
    val slot = ui.sampleSlots[slotIndex]
    val edits = slot.edits

    Column(modifier.padding(bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Line("Your sounds", 22.sp, 800, Modifier.semantics { heading() })
        ui.sampleNotice?.let { note ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Notice(note, Modifier.weight(1f))
                SoftButton("OK", actions.onDismissSampleNotice, textSize = 14.sp)
            }
        }
        SampleSlotStrip(ui.sampleSlots, slotIndex, ui.soundsPlaying, actions.onSelectSlot)

        ButtonRow(Modifier.fillMaxWidth()) {
            SoftButton("Mic", { actions.onStartMic(slotIndex) }, Modifier.weight(1f), fill = Tomo.Coral, glyph = Glyph.MIC, textSize = 15.sp, spoken = "Record from mic")
            SoftButton("File", { actions.onPickFile(slotIndex) }, Modifier.weight(1f), glyph = Glyph.FILE, textSize = 15.sp, spoken = "Pick audio file")
            SoftButton("Another app", { actions.onStartAppCapture(slotIndex) }, Modifier.weight(1.2f), glyph = Glyph.PHONE, textSize = 14.sp, spoken = "Record from another app")
        }

        if (edits == null) {
            Line("Tap Mic, File, or Another app to add a sound to S${slotIndex + 1}.", 15.sp, 500, color = Tomo.QuietText)
        } else {
            Waveform(edits, onTrim = { from, to -> actions.onTrim(slotIndex, from, to) })
            SegmentedChoice(
                items = SAMPLE_MODES.map { (_, word) -> ChoiceItem(word, spoken = word) },
                selectedIndex = SAMPLE_MODES.indexOfFirst { it.first == edits.mode }.coerceAtLeast(0),
                onSelect = { actions.onMode(slotIndex, SAMPLE_MODES[it].first) },
                color = Tomo.Coral,
                modifier = Modifier.fillMaxWidth(),
                textSize = 14.sp,
            )
            ButtonRow(Modifier.fillMaxWidth()) {
                SoftButton("Backwards", { actions.onReverse(slotIndex) }, Modifier.weight(1f), on = edits.reversed, textSize = 15.sp)
                SoftButton("Louder", { actions.onNormalize(slotIndex) }, Modifier.weight(1f), on = edits.normalized, textSize = 15.sp)
                SoftButton("Clear", { actions.onClearSlot(slotIndex) }, Modifier.weight(0.8f), textSize = 15.sp, spoken = "Clear slot ${slotIndex + 1}")
            }
            SoftButton(
                label = "Play sound",
                onClick = { actions.onNoteOn(slotIndex, HOME_NOTE) },
                modifier = Modifier.fillMaxWidth().height(56.dp),
                fill = Tomo.hot(ui.fm1Ready),
                glyph = Glyph.PLAY,
                textSize = 17.sp,
                spoken = "Play S${slotIndex + 1}",
            )
            SampleKeys(
                onNoteOn = { note -> actions.onNoteOn(slotIndex, note) },
                onNoteOff = { note -> actions.onNoteOff(slotIndex, note) },
            )
        }
    }
}
