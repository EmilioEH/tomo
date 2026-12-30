package com.emilioeh.tomo.groove

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.emilioeh.tomo.Sheet
import com.emilioeh.tomo.audio.groove.PartSound
import com.emilioeh.tomo.audio.tape.LoopState
import com.emilioeh.tomo.contracts.GroovePart
import com.emilioeh.tomo.tape.BarStrip
import com.emilioeh.tomo.tape.LengthRow
import com.emilioeh.tomo.tape.PlayPebble
import com.emilioeh.tomo.tape.SourceRow
import com.emilioeh.tomo.tape.TapePage
import com.emilioeh.tomo.tape.TapeStopButton
import com.emilioeh.tomo.tape.Warmth
import com.emilioeh.tomo.tape.dim
import com.emilioeh.tomo.tape.lengthChoices
import com.emilioeh.tomo.tape.word
import com.emilioeh.tomo.ui.Layout
import com.emilioeh.tomo.ui.Quiet
import com.emilioeh.tomo.ui.SheetFrame
import com.emilioeh.tomo.ui.parts.Choice
import com.emilioeh.tomo.ui.parts.Choices
import com.emilioeh.tomo.ui.parts.HoldButton
import com.emilioeh.tomo.ui.parts.SoftButton
import com.emilioeh.tomo.ui.parts.StringSlider
import com.emilioeh.tomo.ui.theme.Glyph
import com.emilioeh.tomo.ui.theme.Line
import com.emilioeh.tomo.ui.theme.Tomo
import com.emilioeh.tomo.ui.theme.mix

/** All four parts of the jam, or the one that is open. */
@Composable
fun GrooveScreen(page: TapePage, layout: Layout, modifier: Modifier = Modifier) {
    if (page.groove.page != null) return PartScreen(page, layout, modifier)
    when (layout) {
        Layout.UNFOLDED -> Column(modifier.fillMaxSize().padding(horizontal = 8.dp)) {
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(9.dp), Alignment.CenterVertically) {
                KeyButton(page, Modifier.width(124.dp))
                LengthRow(page, Modifier.weight(1f))
                Line("bars", 16.sp, 600, color = Tomo.QuietText)
                SoftButton("Save", { page.model.open(Sheet.JAMS) }, Modifier.width(92.dp).height(48.dp), glyph = Glyph.SAVE, textSize = 15.sp, glyphSize = 17.dp)
                SoftButton("Share", { page.model.open(Sheet.SHARE) }, Modifier.width(96.dp).height(48.dp), glyph = Glyph.SHARE, textSize = 15.sp, glyphSize = 17.dp)
            }
            BarStrip(page.tape.now, page.time, page.hot, Modifier.fillMaxWidth().padding(vertical = 10.dp).height(15.dp))
            Parts(page, Modifier.weight(1f), page.part) { page.loops.choose(it.ordinal) }
            Row(Modifier.fillMaxWidth().padding(top = 6.dp).height(86.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
                PlayPebble(page, Modifier.size(90.dp, 84.dp))
                TapeStopButton(page, Modifier.weight(1.55f).height(76.dp))
                Column(Modifier.weight(1f)) {
                    Line("Warmth", 17.sp, 700)
                    Warmth(page, Modifier.fillMaxWidth())
                }
            }
        }

        Layout.COVER -> Column(modifier.fillMaxSize().padding(horizontal = 8.dp)) {
            TopRow(page)
            BarStrip(page.tape.now, page.time, page.hot, Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 6.dp).height(13.dp))
            Parts(page, Modifier.weight(1f)) { page.parts.open(it, page.openedAs(it)) }
            Row(Modifier.fillMaxWidth().padding(top = 6.dp).height(80.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
                PlayPebble(page, Modifier.size(82.dp, 78.dp))
                TapeStopButton(page, Modifier.weight(1f).height(70.dp))
            }
            WarmthRow(page)
        }

        Layout.COVER_SIDEWAYS -> Row(modifier.fillMaxSize().padding(horizontal = 8.dp), Arrangement.spacedBy(16.dp)) {
            Parts(page, Modifier.weight(1.25f).fillMaxSize()) { page.parts.open(it, page.openedAs(it)) }
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
                Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                    KeyButton(page, Modifier.weight(1f))
                    SaveButton(page)
                }
                Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                    LengthRow(page, Modifier.weight(1f))
                    Line("bars", 15.sp, 600, color = Tomo.QuietText)
                }
                BarStrip(page.tape.now, page.time, page.hot, Modifier.fillMaxWidth().height(13.dp))
                Row(Modifier.fillMaxWidth().height(82.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
                    PlayPebble(page, Modifier.size(82.dp, 80.dp))
                    TapeStopButton(page, Modifier.weight(1f).height(72.dp))
                }
                WarmthRow(page)
            }
        }
    }
}

/** A recording has no steps, so its settings open instead. */
private fun TapePage.openedAs(part: GroovePart) = if (tape.now.loops[part.ordinal].state == LoopState.EMPTY) PartPage.STEPS else PartPage.SOUND

@Composable
private fun WarmthRow(page: TapePage) = Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
    Line("Warmth", 16.sp, 700)
    Warmth(page, Modifier.weight(1f))
}

@Composable
private fun TopRow(page: TapePage) = Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
    KeyButton(page, Modifier.width(108.dp))
    LengthRow(page, Modifier.weight(1f))
    Line("bars", 15.sp, 600, color = Tomo.QuietText)
    SaveButton(page)
}

@Composable
private fun SaveButton(page: TapePage) =
    SoftButton("", { page.model.open(Sheet.JAMS) }, Modifier.width(52.dp).height(48.dp), glyph = Glyph.SAVE, glyphSize = 19.dp, spoken = "Save or share")

@Composable
fun KeyButton(page: TapePage, modifier: Modifier) {
    val key = page.groove.key
    SoftButton(key.name, { page.model.open(Sheet.KEY) }, modifier.height(48.dp), glyph = Glyph.NOTE, textSize = 15.sp, glyphSize = 16.dp, spoken = "Key: ${key.spoken}")
}

@Composable
private fun Parts(page: TapePage, modifier: Modifier, chosen: GroovePart? = null, onOpen: (GroovePart) -> Unit) = Column(modifier) {
    for (row in GroovePart.entries.chunked(2)) Row(Modifier.weight(1f)) {
        for (part in row) PartPad(
            part, page.groove, page.tape, page.ui.fm1Ready, page.time, { page.parts.tapPart(part) }, { onOpen(part) },
            Modifier.weight(1f).fillMaxSize().padding(bottom = 4.dp), chosen = part == chosen,
        )
    }
}

/** Beside the four parts on the open screen, and folded under Sound: everything about one part but its notes. */
@Composable
fun PartPanel(page: TapePage, modifier: Modifier = Modifier, behind: Color = Tomo.Panel, ways: Boolean = true) = Column(modifier.verticalScroll(rememberScrollState()), Arrangement.spacedBy(11.dp)) {
    val part = page.part
    val loop = page.tape.loop
    val now = page.groove.of(part)
    val recorded = loop.state != LoopState.EMPTY && loop.state != LoopState.NO_ROOM
    if (ways) Column {
        Line(part.word, 23.sp, 800, Modifier.semantics { heading() })
        Line(
            when {
                loop.state != LoopState.EMPTY -> loop.word()
                now.hasNotes -> if (now.count == 1) "1 note" else "${now.count} notes"
                else -> "Empty"
            }, 16.sp, 600, color = Tomo.QuietText,
        )
    }
    if (recorded) {
        val there = loop.bars > 0
        if (loop.state == LoopState.WAITING || (loop.state == LoopState.RECORDING && !loop.overdub)) {
            SoftButton("Stop", { page.loops.tap(part.ordinal) }, Modifier.fillMaxWidth(), fill = Tomo.Coral, glyph = Glyph.STOP)
        } else {
            SoftButton(
                if (loop.overdub) "Stop adding" else "Add a layer", { page.loops.setLayer(!loop.overdub) },
                Modifier.fillMaxWidth().dim(!there), on = loop.overdub, fill = if (loop.overdub) Tomo.Coral else Tomo.Control, glyph = Glyph.LAYER,
            )
        }
        if (page.ui.fm1Ready) Source(page, behind)
        Loudness(page)
        val lengths = lengthChoices(page.tape.now.loopBars)
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Label("Length")
            Choices(lengths.map { (_, bars) -> Choice(if (bars == 1) "1 bar" else "$bars bars") }, lengths.indexOfFirst { it.first == loop.times }, { page.loops.setLength(lengths[it].first) }, Modifier.fillMaxWidth())
        }
        SoftButton("Undo", page.loops::undo, Modifier.fillMaxWidth().dim(!loop.canUndo), glyph = Glyph.UNDO, spoken = "Undo the last recording")
        if (now.hasNotes) Quiet("Your notes wait under this recording. Undo or erase it to hear them again.")
        HoldButton("Hold to erase", page.loops::erase, Modifier.fillMaxWidth().dim(!there && loop.state != LoopState.RECORDING), line = mix(Tomo.Coral, behind, .35f))
        return@Column
    }
    if (ways) {
        SoftButton("Tap steps", { page.parts.open(part, PartPage.STEPS) }, Modifier.fillMaxWidth().height(58.dp), fill = Tomo.Violet, glyph = Glyph.GROOVE, textSize = 18.sp, glyphSize = 22.dp)
        SoftButton("Play it live", { page.parts.open(part, PartPage.LIVE) }, Modifier.fillMaxWidth().height(58.dp), fill = Tomo.Violet, glyph = Glyph.KEYS, textSize = 18.sp)
    }
    if (part != GroovePart.DRUMS) SoundButton(page)
    Loudness(page)
    SoftButton("Record a sound", { page.loops.tap(part.ordinal) }, Modifier.fillMaxWidth(), glyph = Glyph.MIC)
    if (loop.state == LoopState.NO_ROOM) Quiet("There is no room for another recording. Erase one first.")
    if (page.ui.fm1Ready) Source(page, behind)
    SoftButton("Undo", page.parts::undo, Modifier.fillMaxWidth().dim(!now.book.canUndo), glyph = Glyph.UNDO)
    HoldButton("Hold to erase", page.parts::erase, Modifier.fillMaxWidth().dim(!now.hasNotes), line = mix(Tomo.Coral, behind, .35f))
}

@Composable
private fun Source(page: TapePage, behind: Color) = Column {
    Label("Record from")
    if (page.ui.keysPlaySounds) Line("Your sounds, while the FM-1's keys play them", 14.sp, 500, color = Tomo.QuietText)
    else SourceRow(page.tape.now.source, page.loops::recordFrom, behind)
}

@Composable
fun Label(text: String) = Line(text, 16.sp, 700, color = Tomo.QuietText)

@Composable
fun SoundButton(page: TapePage, modifier: Modifier = Modifier.fillMaxWidth()) {
    val sound = page.groove.of(page.part).sound
    SoftButton(sound.title, { page.model.open(Sheet.PART) }, modifier, glyph = Glyph.NOTE, spoken = "Sound: ${sound.title}")
}

@Composable
fun Loudness(page: TapePage) = Column {
    val loop = page.tape.loop
    Label("Loudness")
    var moving by remember(page.tape.chosen) { mutableStateOf<Float?>(null) }
    // The engine answers a moment later, so the slider shows the finger until then.
    if (moving != null && kotlin.math.abs(moving!! - loop.volume) < .004f) moving = null
    StringSlider(moving ?: loop.volume, { moving = it; page.loops.setVolume(it) }, "Loudness of ${page.part.word}", Modifier.fillMaxWidth())
}

/** The sounds a part can have, and how long it is. */
@Composable
fun PartSheet(page: TapePage, onClose: () -> Unit, modifier: Modifier = Modifier) = SheetFrame(page.part.word, onClose, modifier) {
    val now = page.groove.of(page.part)
    val sounds = PartSound.of(page.part)
    if (sounds.size > 1) {
        sounds.forEach { one ->
            SoftButton(one.title, { page.parts.setSound(one) }, Modifier.fillMaxWidth().height(60.dp), on = one == now.sound, textSize = 19.sp)
        }
        Quiet("Tap one to hear it. Your notes stay, only the sound changes.")
    }
    Loudness(page)
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Label("Length of this part")
        Choices(LENGTHS.map { Choice(if (it == 1) "1 bar" else "$it bars") }, LENGTHS.indexOf(now.bars), { page.parts.setBars(LENGTHS[it]) }, Modifier.fillMaxWidth())
    }
}

private val LENGTHS = listOf(1, 2, 4)
