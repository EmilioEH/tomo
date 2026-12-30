package com.emilioeh.tomo.groove

import androidx.compose.runtime.State
import com.emilioeh.tomo.play.startIfStill
import com.emilioeh.tomo.ui.Page
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.emilioeh.tomo.Sheet
import com.emilioeh.tomo.audio.groove.PartSound
import com.emilioeh.tomo.audio.tape.LoopState
import com.emilioeh.tomo.contracts.GroovePart
import com.emilioeh.tomo.contracts.PartPlayer
import com.emilioeh.tomo.tape.BarStrip
import com.emilioeh.tomo.tape.SourceRow
import com.emilioeh.tomo.tape.TapePage
import com.emilioeh.tomo.tape.TapeStopButton
import com.emilioeh.tomo.tape.dim
import com.emilioeh.tomo.tape.lengthChoices
import com.emilioeh.tomo.tape.word
import com.emilioeh.tomo.ui.Layout
import com.emilioeh.tomo.ui.Quiet
import com.emilioeh.tomo.ui.SheetFrame
import com.emilioeh.tomo.ui.parts.Choice
import com.emilioeh.tomo.ui.parts.Choices
import com.emilioeh.tomo.ui.parts.HoldButton
import com.emilioeh.tomo.ui.parts.Pressable
import com.emilioeh.tomo.ui.parts.SoftButton
import com.emilioeh.tomo.ui.parts.StringSlider
import com.emilioeh.tomo.ui.theme.Glyph
import com.emilioeh.tomo.ui.theme.Line
import com.emilioeh.tomo.ui.theme.LocalGrain
import com.emilioeh.tomo.ui.theme.Side
import com.emilioeh.tomo.ui.theme.Tomo
import com.emilioeh.tomo.ui.theme.iconOutline
import com.emilioeh.tomo.ui.theme.lozenge
import com.emilioeh.tomo.ui.theme.mix
import com.emilioeh.tomo.ui.theme.pebble
import com.emilioeh.tomo.ui.theme.print
import com.emilioeh.tomo.ui.theme.toPath

private val PATTERN_LETTERS = listOf("A", "B", "C", "D")

/** All four parts of the jam, or the squares of the chosen one. */
@Composable
fun GrooveScreen(page: TapePage, forms: PartForms, frame: State<Long>, layout: Layout, modifier: Modifier = Modifier) {
    if (page.groove.steps) return StepsScreen(page, layout, modifier)
    val folded = layout != Layout.UNFOLDED
    val parts: @Composable (GroovePart, Modifier) -> Unit = { part, m ->
        BigPart(
            part, page, forms, frame,
            // An empty one is there to be played.
            onTap = { if (!page.parts.tapPart(part)) { page.parts.choose(part); page.model.openPage(Page.PLAY) } },
            onName = { if (part != page.part) page.parts.choose(part) else if (folded) page.model.open(Sheet.PART) },
            arrow = folded, modifier = m,
        )
    }
    Column(modifier.fillMaxSize().padding(horizontal = 6.dp)) {
        for (row in GroovePart.entries.chunked(if (layout == Layout.COVER_SIDEWAYS) 4 else 2)) Row(Modifier.weight(1f)) {
            for (part in row) parts(part, Modifier.weight(1f).fillMaxSize().padding(bottom = 5.dp))
        }
    }
}

/** The four versions of the jam, how long it is, and keeping it. */
@Composable
fun GrooveHead(page: TapePage, wide: Boolean, modifier: Modifier = Modifier) {
    if (page.groove.steps) return StepsHead(page, modifier)
    Row(modifier.height(50.dp), Arrangement.spacedBy(if (wide) 10.dp else 6.dp), Alignment.CenterVertically) {
        LettersRow(page, if (wide) Modifier.weight(1.6f) else Modifier.width(194.dp))
        val bars = page.tape.now.loopBars
        SoftButton("$bars bars", { page.loops.setBars(BARS[(BARS.indexOf(bars) + 1) % BARS.size]) }, Modifier.weight(1f).height(48.dp), textSize = 15.sp, spoken = "The jam is $bars bars long. Change")
        SoftButton(if (wide) "Save, share" else "Save", { page.model.open(Sheet.JAMS) }, Modifier.weight(if (wide) 1.1f else .82f).height(48.dp), textSize = 15.sp, spoken = "Save or share")
    }
}

/** A, B, C, D pattern selector. Swapping while playing happens at the next Bar 1. */
@Composable
fun LettersRow(page: TapePage, modifier: Modifier = Modifier) {
    val active = page.groove.letter
    val queued = page.groove.queuedLetter
    val grain = LocalGrain.current
    Row(
        modifier
            .height(48.dp)
            .drawWithCache {
                val shape = lozenge(0f, 0f, size.width, size.height)
                onDrawBehind { drawPath(shape, Tomo.Control) }
            },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PATTERN_LETTERS.forEachIndexed { index, letter ->
            val on = index == active
            val waiting = index == queued
            Pressable(
                onClick = { page.parts.chooseLetter(index) },
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .semantics {
                        selected = on
                        if (waiting) stateDescription = "Next at Bar 1"
                    },
                spoken = "Pattern $letter",
            ) {
                Spacer(
                    Modifier.matchParentSize().drawWithCache {
                        val inset = 3.dp.toPx()
                        val shape = lozenge(inset, inset, size.width - 2 * inset, size.height - 2 * inset)
                        val ring = Stroke(2.dp.toPx())
                        onDrawBehind {
                            when {
                                on -> print(shape, Tomo.Gold, grain)
                                waiting -> {
                                    drawPath(shape, mix(Tomo.Gold, Tomo.Control, .55f))
                                    drawPath(shape, Tomo.Gold, style = ring)
                                }
                            }
                        }
                    },
                )
                Line(letter, 17.sp, 800, color = if (on) Tomo.Ink else Tomo.Text)
            }
        }
    }
}

/** Everything about the chosen part but its notes. It lies beside the four on the open screen, and in a sheet when folded. */
@Composable
fun PartPanel(page: TapePage, modifier: Modifier = Modifier, heading: Boolean = true, onLeave: () -> Unit = {}) = Column(modifier, Arrangement.spacedBy(10.dp)) {
    val part = page.part
    val loop = page.tape.loop
    val now = page.groove.of(part)
    if (heading) Line(part.word, 25.sp, 800, Modifier.semantics { heading() }, part.color)
    Line(
        when {
            loop.bars > 0 -> "A recording, ${loop.bars} ${if (loop.bars == 1) "bar" else "bars"} long"
            now.hasNotes -> "${now.count} ${if (now.count == 1) "note" else "notes"}, ${now.bars} ${if (now.bars == 1) "bar" else "bars"} long"
            else -> "Empty"
        },
        15.sp, 500, color = Tomo.QuietText,
    )
    SoftButton("Play it", { onLeave(); page.model.openPage(Page.PLAY) }, Modifier.fillMaxWidth().height(64.dp), fill = part.color, glyph = Glyph.PICK, textSize = 20.sp, glyphSize = 23.dp)
    if (page.holdsSound) {
        if (now.hasNotes) Quiet("Your notes wait under this recording. Undo or erase it to hear them again.")
        val lengths = lengthChoices(page.tape.now.loopBars)
        Labeled("Length") { Choices(lengths.map { (_, bars) -> Choice("$bars", spoken = "$bars bars") }, lengths.indexOfFirst { it.first == loop.times }, { page.loops.setLength(lengths[it].first) }, Modifier.fillMaxWidth()) }
    } else {
        SoftButton("Tap steps", { onLeave(); page.parts.openSteps(part) }, Modifier.fillMaxWidth(), glyph = Glyph.GROOVE)
        SoftButton(if (part == GroovePart.DRUMS) "Try a beat" else "Try an idea", { page.parts.tryIdea(); page.startIfStill() }, Modifier.fillMaxWidth(), glyph = Glyph.IDEA)
    }
    SoftButton("Undo", page::undo, Modifier.fillMaxWidth().dim(!page.canUndo), glyph = Glyph.UNDO)
    HoldButton("Hold to erase", page::erase, Modifier.fillMaxWidth().dim(!page.has(part)))
    if (!page.holdsSound) {
        Labeled("Bars in this part") { Choices(LENGTHS.map { Choice("$it", spoken = if (it == 1) "1 bar" else "$it bars") }, LENGTHS.indexOf(now.bars), { page.parts.setBars(LENGTHS[it]) }, Modifier.fillMaxWidth()) }
        Labeled("Record keeps") { Choices(listOf(Choice("Notes", spoken = "Keep notes"), Choice("Sound", spoken = "Keep the sound itself")), if (page.groove.keepsSound) 1 else 0, { page.parts.setKeepsSound(it == 1) }, Modifier.fillMaxWidth()) }
    }
    if (page.ui.fm1Ready && (page.groove.keepsSound || page.holdsSound)) Labeled("Sound from") {
        if (page.ui.keysPlaySounds) Line("Your sounds, while the FM-1's keys play them", 14.sp, 500, color = Tomo.QuietText)
        else SourceRow(page.tape.now.source, page.loops::recordFrom)
    }
    if (loop.state == LoopState.NO_ROOM) Quiet("There is no room for another recording. Erase one first.")
}

@Composable
private fun Labeled(text: String, content: @Composable () -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
    Line(text, 15.sp, 700, color = Tomo.QuietText)
    content()
}

/** Folded: the same panel, over the page. */
@Composable
fun PartSheet(page: TapePage, onClose: () -> Unit, modifier: Modifier = Modifier) = SheetFrame(page.part.word, onClose, modifier) { PartPanel(page, heading = false, onLeave = onClose) }

private val BARS = listOf(2, 4, 8, 16)
private val LENGTHS = listOf(1, 2, 4)
