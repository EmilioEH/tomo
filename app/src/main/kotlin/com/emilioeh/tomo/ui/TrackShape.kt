package com.emilioeh.tomo.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.emilioeh.tomo.Sheet
import com.emilioeh.tomo.audio.ShapeKnob
import com.emilioeh.tomo.contracts.DrumVoice
import com.emilioeh.tomo.contracts.GroovePart
import com.emilioeh.tomo.groove.LONGEST_NAME
import com.emilioeh.tomo.groove.OwnUi
import com.emilioeh.tomo.tape.TapePage
import com.emilioeh.tomo.tape.dim
import com.emilioeh.tomo.ui.parts.ButtonRow
import com.emilioeh.tomo.ui.parts.Choice
import com.emilioeh.tomo.ui.parts.Choices
import com.emilioeh.tomo.ui.parts.SoftButton
import com.emilioeh.tomo.ui.parts.TallSlider
import com.emilioeh.tomo.ui.theme.Line
import com.emilioeh.tomo.ui.theme.LocalSizes
import com.emilioeh.tomo.ui.theme.Tomo
import kotlin.math.abs

/** What he hears when he turns it, and never how it is done. */
val ShapeKnob.word: String
    get() = when (this) {
        ShapeKnob.BRIGHT -> "Bright"
        ShapeKnob.START -> "Start"
        ShapeKnob.LENGTH -> "Length"
        ShapeKnob.WOBBLE -> "Wobble"
        ShapeKnob.THICK -> "Thick"
        ShapeKnob.SLIDE -> "Slide"
        ShapeKnob.TONE -> "Tone"
        ShapeKnob.PITCH -> "Pitch"
    }

/** Where it stands now, in a word. */
fun ShapeKnob.says(value: Float): String {
    val (less, more) = when (this) {
        ShapeKnob.BRIGHT -> "darker" to "brighter"
        ShapeKnob.START -> "softer" to "sharper"
        ShapeKnob.LENGTH -> "shorter" to "longer"
        ShapeKnob.TONE -> "darker" to "brighter"
        ShapeKnob.PITCH -> "lower" to "higher"
        ShapeKnob.SLIDE -> return if (value <= AT_START) "none" else if (value < .5f) "quick" else "slow"
        ShapeKnob.WOBBLE, ShapeKnob.THICK -> return if (value <= AT_START) "none" else if (value < .5f) "a little" else "a lot"
    }
    return if (abs(value - start) <= AT_START) "same" else if (value < start) less else more
}

private const val AT_START = .004f

/** So near to where it began, that is what he means. */
private const val CATCHES = .035f

/** How a track's own sound is, on a few sliders. The music plays on, so every change is heard at once. */
@Composable
fun ColumnScope.ShapeSound(page: TapePage, own: OwnUi, low: Boolean) {
    val part = page.part
    val now = page.groove.of(part)
    val drums = page.kind == GroovePart.DRUMS
    val stopped = page.holdsSound || page.groove.isOnFm1(part)
    Line(
        when {
            page.holdsSound -> "A recording keeps the sound it was recorded with."
            stopped -> "The FM-1 makes this sound, so Tomo can't shape it."
            now.own == null -> "${now.soundName}, as it was made."
            now.isHisKit && now.own.shape.isEmpty() -> "${now.soundName}, not shaped yet."
            else -> "${now.soundName}, shaped by you."
        },
        15.sp, 500, Modifier.padding(horizontal = 4.dp, vertical = 8.dp), if (stopped) Tomo.Mint.takeIf { !page.holdsSound } ?: Tomo.QuietText else Tomo.QuietText,
    )
    // In his own kit another drum may lie there.
    val names = if (drums) DrumVoice.entries.map { voice -> page.groove.of(part).drumName(voice) } else emptyList()
    var drum by remember(part) { mutableIntStateOf(0) } // 0 is all of them
    if (drums) Choices(
        (listOf("All") + names).mapIndexed { i, name -> Choice(name, spoken = if (i == 0) "Shape all drums" else "Shape only $name") }, drum, { drum = it },
        Modifier.fillMaxWidth().padding(bottom = 6.dp).dim(stopped), color = page.color, tall = 48.dp, textSize = 14.sp,
    )
    Row(Modifier.fillMaxWidth().padding(top = 6.dp).then(if (low) Modifier.height(220.dp) else Modifier.weight(1f)), if (drums) Arrangement.Center else Arrangement.Start) {
        for (knob in ShapeKnob.of(page.kind)) {
            val name = if (drum == 0 || !drums) knob.id else knob.of(DrumVoice.entries[drum - 1])
            val value = now.own?.shape?.get(name) ?: knob.start
            val spoken = "${knob.word} of ${if (drum == 0 || !drums) page.name else names[drum - 1]}, ${knob.says(value)}"
            Column((if (drums) Modifier.widthIn(max = 104.dp) else Modifier).weight(1f).fillMaxHeight().dim(stopped), horizontalAlignment = Alignment.CenterHorizontally) {
                TallSlider(value, { if (!stopped) page.parts.shape(part, name, if (abs(it - knob.start) < CATCHES) knob.start else it) }, spoken, Modifier.fillMaxWidth().widthIn(max = 80.dp).weight(1f), page.color)
                Line(knob.word, 15.sp, 700, Modifier.padding(top = 4.dp))
                Line(knob.says(value), 13.sp, 600, color = Tomo.QuietText)
            }
        }
    }
    val kept = page.model.own.keptOne(now.own)
    val back = if (kept != null && page.model.own.changed(part)) "Back to ${kept.name}" else "As it was made"
    val worth = page.model.own.worthKeeping(part)
    val nothing = now.own == null || kept == null && now.isHisKit && now.own.shape.isEmpty()
    ButtonRow(Modifier.fillMaxWidth().padding(top = 10.dp)) {
        SoftButton(back, { page.model.resetSound(part) }, Modifier.weight(1f).height(LocalSizes.current.tall(52.dp)).dim(nothing || stopped), textSize = 15.sp, spoken = back)
        SoftButton(if (worth || kept == null) "Keep my sound" else "Kept", { if (worth) page.model.open(Sheet.KEEP_SOUND) }, Modifier.weight(1f).height(LocalSizes.current.tall(52.dp)).dim(!worth || stopped), fill = if (worth) Tomo.Gold else Tomo.Control, textSize = 15.sp, spoken = "Keep this sound, for any song")
    }
    if (own.kept.isEmpty() && worth) Line("Kept, it's there for any song.", 14.sp, 500, Modifier.padding(start = 4.dp, top = 6.dp), Tomo.QuietText)
}

/** Under which name he keeps it. One that he changed can take the place of the old one, and that is said plainly. */
@Composable
fun KeepSoundSheet(page: TapePage, onClose: () -> Unit, modifier: Modifier = Modifier) {
    val own = page.model.own
    val old = remember { own.keptOne(page.groove.of(page.part).own) }
    val kit = remember { page.groove.of(page.part).isHisKit }
    SheetFrame(if (old != null) "Keep your changes" else if (kit) "Keep this kit" else "Keep this sound", onClose, modifier) {
        if (old != null) {
            Quiet("Change ${old.name} for every new song, or keep this as another one? Songs that use ${old.name} already stay as they are.")
            SoftButton("Change ${old.name}", { own.keep(page.part, old.name, over = true); onClose() }, Modifier.fillMaxWidth(), fill = Tomo.Gold)
        }
        var name by remember { mutableStateOf(own.usualName(page.part)) }
        val done = { own.keep(page.part, name); onClose() }
        RenameField(name, { name = it }, if (kit) "Name of the kit" else "Name of the sound", done, focused = old == null)
        if (name.trim().length > LONGEST_NAME) Quiet("Tomo keeps the first $LONGEST_NAME letters.")
        SoftButton(if (old == null) "Keep it" else "Keep a new one", done, Modifier.fillMaxWidth(), fill = if (old == null) Tomo.Gold else Tomo.Control)
        Quiet(if (kit) "How you shaped it and its distortion are kept too." else "Its distortion is kept too.")
    }
}

/** Another name for one that he keeps. */
@Composable
fun RenameKeptSheet(page: TapePage, onClose: () -> Unit, modifier: Modifier = Modifier) = SheetFrame("Name this sound", onClose, modifier) {
    val kept = remember { page.model.own.keptOne(page.groove.of(page.part).own) }
    var name by remember { mutableStateOf(kept?.name.orEmpty()) }
    val done = { kept?.let { page.model.own.rename(it.id, name) }; onClose() }
    RenameField(name, { name = it }, "Name of the sound", done)
    if (name.trim().length > LONGEST_NAME) Quiet("Tomo keeps the first $LONGEST_NAME letters.")
    SoftButton("Save", done, Modifier.fillMaxWidth(), fill = Tomo.Gold)
}
