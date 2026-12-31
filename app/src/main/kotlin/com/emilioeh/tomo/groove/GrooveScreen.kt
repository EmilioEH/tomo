package com.emilioeh.tomo.groove

import androidx.compose.ui.unit.TextUnit
import com.emilioeh.tomo.ui.theme.LocalSizes
import androidx.compose.runtime.key
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.emilioeh.tomo.Sheet
import com.emilioeh.tomo.contracts.GroovePart
import com.emilioeh.tomo.tape.SourceRow
import com.emilioeh.tomo.tape.TapePage
import com.emilioeh.tomo.ui.Layout
import com.emilioeh.tomo.ui.parts.Pressable
import com.emilioeh.tomo.ui.parts.SoftButton
import com.emilioeh.tomo.ui.theme.Line
import com.emilioeh.tomo.ui.theme.LocalGrain
import com.emilioeh.tomo.ui.theme.Tomo
import com.emilioeh.tomo.ui.theme.lozenge
import com.emilioeh.tomo.ui.theme.mix
import com.emilioeh.tomo.ui.theme.print

private val PATTERN_LETTERS = listOf("A", "B", "C", "D")

/** All tracks of the jam, or the squares of the chosen one. On the open screen this lies beside the pads. */
@Composable
fun ArrangeScreen(page: TapePage, forms: PartForms, frame: State<Long>, layout: Layout, modifier: Modifier = Modifier) {
    if (page.groove.steps) return StepsScreen(page, layout, modifier)
    val beside = layout == Layout.UNFOLDED
    Column(modifier.fillMaxSize().padding(horizontal = 4.dp)) {
        // Folded, this stands beside Tomo.
        if (layout != Layout.COVER) Row(Modifier.fillMaxWidth().padding(start = if (layout == Layout.COVER_SIDEWAYS) 16.dp else 0.dp, top = 4.dp, bottom = 4.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            if (beside) Line("Arrange", 21.sp, 800, Modifier.semantics { heading() })
            LettersRow(page, Modifier.weight(1.5f))
            if (!beside) KeepsButton(page.groove, page.parts, Modifier.weight(1f).height(48.dp))
        }
        if (beside) Row(Modifier.fillMaxWidth().padding(bottom = 4.dp), Arrangement.spacedBy(6.dp)) {
            BarsButton(page, Modifier.weight(.8f))
            SaveButton(page, Modifier.weight(.8f))
            KeepsButton(page.groove, page.parts, Modifier.weight(1.3f).height(48.dp))
        }
        // Only the sound itself can come from two places.
        if (page.ui.fm1Ready && page.groove.keepsSound) {
            if (page.ui.keysPlaySounds) Line("Keeps your sounds, while the FM-1's keys play them", 14.sp, 500, Modifier.padding(6.dp), Tomo.QuietText)
            else Row(Modifier.fillMaxWidth().padding(bottom = 4.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
                Line("Sound from", 15.sp, 700, Modifier.padding(start = 6.dp), Tomo.QuietText)
                SourceRow(page.tape.now.source, page.loops::recordFrom)
            }
        }
        val tracks: List<GroovePart?> = page.groove.tracks + if (page.groove.canAdd) listOf(null) else emptyList()
        val one: @Composable (GroovePart?, Modifier) -> Unit = { part, m ->
            if (part == null) AddPart(page.model::openAdd, m) else BigPart(
                part, page, forms, frame,
                // An empty one is there to be played.
                onTap = { if (!page.parts.tapPart(part)) { page.parts.choose(part); page.model.showArrange(false) } },
                onName = { page.model.tapPart(part) },
                onOptions = { page.model.openTrack(part) },
                onSteps = { page.model.openSteps(part) },
                modifier = m, small = true,
            )
        }
        if (layout == Layout.COVER_SIDEWAYS) return@Column Row(Modifier.fillMaxWidth().weight(1f).horizontalScroll(rememberScrollState())) {
            for (part in tracks) key(part) { one(part, Modifier.width(140.dp).fillMaxHeight()) }
        }
        val rows = tracks.chunked(3)
        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f)) {
            // Two rows fill the screen. With a third one that would get too small, all of them slide.
            val tall = maxOf(maxHeight / rows.size, 138.dp)
            Column(Modifier.fillMaxSize().then(if (tall * rows.size > maxHeight + 1.dp) Modifier.verticalScroll(rememberScrollState()) else Modifier)) {
                for (row in rows) Row(Modifier.fillMaxWidth().height(tall)) {
                    for (part in row) key(part) { one(part, Modifier.weight(1f).fillMaxHeight().padding(bottom = 5.dp)) }
                    repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

/** Folded: the letters and what is the whole jam's. What the record button keeps is in the setup sheet there. */
@Composable
fun ArrangeHead(page: TapePage, modifier: Modifier) = Row(modifier, Arrangement.spacedBy(4.dp), Alignment.CenterVertically) {
    LettersRow(page, Modifier.weight(2.7f))
    BarsButton(page, Modifier.weight(1f))
    SaveButton(page, Modifier.weight(.9f))
}

/** How long the jam is. */
@Composable
fun BarsButton(page: TapePage, modifier: Modifier = Modifier) {
    val bars = page.tape.now.loopBars
    SoftButton("$bars bars", { page.loops.setBars(BARS[(BARS.indexOf(bars) + 1) % BARS.size]) }, modifier.height(48.dp), textSize = 14.sp, spoken = "The jam is $bars bars long. Change")
}

@Composable
fun SaveButton(page: TapePage, modifier: Modifier = Modifier) = SoftButton("Save", { page.model.open(Sheet.JAMS) }, modifier.height(48.dp), textSize = 14.sp, spoken = "Save or share")

/** What the record button keeps. */
@Composable
fun KeepsButton(groove: GrooveUi, parts: GrooveModel, modifier: Modifier, textSize: TextUnit = 14.sp) {
    val sound = groove.keepsSound
    SoftButton(if (sound) "Keeps sound" else "Keeps notes", { parts.setKeepsSound(!sound) }, modifier, on = sound, textSize = textSize, spoken = if (sound) "Record keeps the sound itself. Change to notes" else "Record keeps notes. Change to the sound itself")
}

/** A, B, C, D pattern selector. Swapping while playing happens at the next Bar 1. */
@Composable
fun LettersRow(page: TapePage, modifier: Modifier = Modifier) {
    val active = page.groove.letter
    val queued = page.groove.queuedLetter
    val grain = LocalGrain.current
    val air = LocalSizes.current.air
    Row(
        modifier
            .height(48.dp)
            .drawWithCache {
                val shape = lozenge(0f, air.toPx(), size.width, size.height - 2 * air.toPx())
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
                        val top = inset + air.toPx()
                        val shape = lozenge(inset, top, size.width - 2 * inset, size.height - 2 * top)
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

private val BARS = listOf(2, 4, 8, 16)
