package com.emilioeh.tomo.fxsample

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.emilioeh.tomo.audio.sampler.HOME_NOTE
import com.emilioeh.tomo.audio.sampler.SampleEdits
import com.emilioeh.tomo.ui.parts.Pressable
import com.emilioeh.tomo.ui.parts.fingers
import com.emilioeh.tomo.ui.theme.Line
import com.emilioeh.tomo.ui.theme.LocalGrain
import com.emilioeh.tomo.ui.theme.Tomo
import com.emilioeh.tomo.ui.theme.lozenge
import com.emilioeh.tomo.ui.theme.print

data class SampleSlotState(
    val slot: Int,
    val name: String = "Sound ${slot + 1}",
    val edits: SampleEdits? = null,
) {
    val hasSound: Boolean get() = edits != null
}

/** Row of 8 sample slots (`S1`–`S8`). Loaded slots show a colored dot; active ones light up. */
@Composable
fun SampleSlotStrip(
    slots: List<SampleSlotState>,
    selectedSlot: Int,
    soundsPlaying: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val grain = LocalGrain.current
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        slots.chunked(4).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                row.forEach { slot ->
                    val chosen = slot.slot == selectedSlot
                    val playing = (soundsPlaying and (1 shl slot.slot)) != 0
                    val fill = when {
                        playing -> Tomo.Gold
                        chosen -> Tomo.Coral
                        slot.hasSound -> Tomo.Panel
                        else -> Tomo.Control
                    }
                    val ink = if (chosen || playing) Tomo.Ink else Tomo.Text
                    Pressable(
                        onClick = { onSelect(slot.slot) },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .semantics { selected = chosen },
                        spoken = "Slot ${slot.slot + 1}" + if (slot.hasSound) ", loaded" else ", empty",
                    ) {
                        Box(
                            Modifier
                                .matchParentSize()
                                .drawWithCache {
                                    val shape = lozenge(0f, 0f, size.width, size.height)
                                    onDrawBehind { print(shape, fill, grain.takeIf { chosen || playing }) }
                                },
                        )
                        Line(
                            if (slot.hasSound) "S${slot.slot + 1} •" else "S${slot.slot + 1}",
                            14.sp,
                            700,
                            color = ink,
                        )
                    }
                }
            }
        }
    }
}

private val WHITE_NOTES = listOf(60 to "C", 62 to "D", 64 to "E", 65 to "F", 67 to "G", 69 to "A", 71 to "B", 72 to "C5")
private val SHARP_NOTES = listOf(61 to "C#", 63 to "D#", 66 to "F#", 68 to "G#", 70 to "A#")

/** Compact chromatic touch keys from C4 (60) to C5 (72). */
@Composable
fun SampleKeys(
    onNoteOn: (Int) -> Unit,
    onNoteOff: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            SHARP_NOTES.forEach { (note, label) ->
                KeyPad(note, label, dark = true, onNoteOn, onNoteOff, Modifier.weight(1f))
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            WHITE_NOTES.forEach { (note, label) ->
                KeyPad(note, label, dark = false, onNoteOn, onNoteOff, Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun KeyPad(
    note: Int,
    label: String,
    dark: Boolean,
    onNoteOn: (Int) -> Unit,
    onNoteOff: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val fill = when {
        note == HOME_NOTE -> Tomo.Coral
        dark -> Tomo.DimViolet
        else -> Tomo.Panel
    }
    val ink = if (note == HOME_NOTE) Tomo.Ink else Tomo.Text
    Box(
        modifier
            .sizeIn(minWidth = 48.dp, minHeight = 52.dp)
            .semantics { contentDescription = "Key $label" }
            .fingers(
                onTouch = { _, _, _ -> onNoteOn(note) },
                onUp = { onNoteOff(note) },
            )
            .drawWithCache {
                val shape = lozenge(0f, 0f, size.width, size.height)
                onDrawBehind { print(shape, fill) }
            }
            .padding(horizontal = 2.dp),
        contentAlignment = Alignment.Center,
    ) {
        Line(label, 14.sp, 700, color = ink)
    }
}
