package com.emilioeh.tomo.groove

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.emilioeh.tomo.Sheet
import com.emilioeh.tomo.audio.tape.LoopState
import com.emilioeh.tomo.contracts.GroovePart
import com.emilioeh.tomo.play.soundWord
import com.emilioeh.tomo.play.tryIdea
import com.emilioeh.tomo.play.undoes
import com.emilioeh.tomo.tape.TapePage
import com.emilioeh.tomo.tape.dim
import com.emilioeh.tomo.tape.lengthChoices
import com.emilioeh.tomo.ui.Layout
import com.emilioeh.tomo.ui.Page
import com.emilioeh.tomo.ui.parts.Choice
import com.emilioeh.tomo.ui.parts.Choices
import com.emilioeh.tomo.ui.parts.HoldButton
import com.emilioeh.tomo.ui.parts.Pressable
import com.emilioeh.tomo.ui.parts.SoftButton
import com.emilioeh.tomo.ui.theme.Glyph
import com.emilioeh.tomo.ui.theme.GlyphIcon
import com.emilioeh.tomo.ui.theme.Line
import com.emilioeh.tomo.ui.theme.LocalGrain
import com.emilioeh.tomo.ui.theme.LocalSizes
import com.emilioeh.tomo.ui.theme.Side
import com.emilioeh.tomo.ui.theme.Tomo
import com.emilioeh.tomo.ui.theme.bar
import com.emilioeh.tomo.ui.theme.drawWord
import com.emilioeh.tomo.ui.theme.firstThatFits
import com.emilioeh.tomo.ui.theme.fitsHeight
import com.emilioeh.tomo.ui.theme.mix
import com.emilioeh.tomo.ui.theme.oneLine
import com.emilioeh.tomo.ui.theme.pebble
import com.emilioeh.tomo.ui.theme.pick
import com.emilioeh.tomo.ui.theme.print
import com.emilioeh.tomo.ui.theme.words
import com.emilioeh.tomo.ui.words.LocalSay
import com.emilioeh.tomo.ui.words.peeks
import com.emilioeh.tomo.ui.words.rememberPeek
import kotlin.math.roundToInt

/** The squares of the picked track. The row over the timeline picks which one that is. [beside] its pads, which have the way back and the first idea. */
@Composable
fun StepsScreen(page: TapePage, layout: Layout, modifier: Modifier, beside: Boolean = false) = Box(modifier.fillMaxSize().padding(horizontal = 4.dp)) {
    if (page.recorded) RecordingInTheWay(page, Modifier.fillMaxSize()) else Steps(page, layout, Modifier.fillMaxSize(), beside)
}

/** Whose squares these are, something good to start from, and the way back from a mistake. */
@Composable
private fun StepsHead(page: TapePage, modifier: Modifier) = Row(modifier.height(50.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
    Column(Modifier.weight(1f).fitsHeight(start = true)) {
        Line("${page.name} steps", 19.sp, 800, Modifier.semantics { heading() }, page.color)
        Line(page.soundWord(), 14.sp, 500, color = Tomo.QuietText)
    }
    if (page.parts.hasIdeas) SoftButton(if (page.triesBeats) "Try a beat" else "Try an idea", page::tryIdea, Modifier.height(48.dp), textSize = 15.sp)
    SoftButton("", page::undo, Modifier.width(54.dp).height(48.dp).dim(!page.canUndo && !page.groove.recording), glyph = Glyph.UNDO, glyphSize = 18.dp, spoken = page.undoes)
}

private val TapePage.triesBeats get() = kind == GroovePart.DRUMS || kind == GroovePart.SAMPLES

/** A part is one or the other. What was recorded has no notes to change, but it has a length. */
@Composable
private fun RecordingInTheWay(page: TapePage, modifier: Modifier) = Column(modifier.fillMaxWidth().padding(horizontal = 14.dp), Arrangement.spacedBy(12.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
    val loop = page.tape.loop
    Line("${page.name} is a recording", 21.sp, 800)
    Line(if (page.groove.of(page.part).hasNotes) "Your notes wait under it. Undo or erase it to hear them." else "Erase it to put notes here instead.", 15.sp, 500, color = Tomo.QuietText)
    val lengths = lengthChoices(page.tape.now.loopBars)
    if (loop.bars > 0) Row(Modifier.fillMaxWidth().widthIn(max = 420.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Line("Bars", 15.sp, 700, color = Tomo.QuietText)
        Choices(lengths.map { (_, bars) -> Choice("$bars", spoken = "$bars bars") }, lengths.indexOfFirst { it.first == loop.times }, { page.loops.setLength(lengths[it].first) }, Modifier.weight(1f))
    }
    HoldButton("Hold to erase it", page.loops::erase, Modifier.width(260.dp), line = mix(Tomo.QuietText, Tomo.Night, .35f))
    if (page.canUndo) SoftButton("Undo", page::undo, Modifier.width(260.dp).height(48.dp), glyph = Glyph.UNDO, glyphSize = 18.dp, textSize = 15.sp)
}

private val TapePage.recorded get() = tape.loop.state != LoopState.EMPTY && tape.loop.state != LoopState.NO_ROOM

// ---- tapping steps

@Composable
private fun Steps(page: TapePage, layout: Layout, modifier: Modifier, beside: Boolean) {
    val groove = page.groove
    val part = page.part
    val bar = remember(groove.parts, groove.live, groove.key, groove.bar, part) { StepBar.of(part, groove) }
    val lane = groove.lanes[part.ordinal].coerceIn(bar.lanes.indices)
    val touch = StepTouch(
        onSquare = page.parts::tapSquare, onNote = page.parts::remove, onHold = page.parts::pick, onHoldBeat = page.parts::pickBeat,
        onDraw = page.parts::drawNote, onStretch = page.parts::stretch, onMove = page.parts::move,
    )
    val grid: @Composable (Modifier) -> Unit = { m -> StepGrid(bar, lane, groove.picked, page.tape, page.time, Tomo.Gold, touch, m, partColor = page.color) }
    if (layout == Layout.UNFOLDED) {
        Row(modifier, Arrangement.spacedBy(20.dp)) {
            grid(Modifier.weight(1.25f).fillMaxHeight().padding(vertical = 4.dp))
            Column(Modifier.weight(1f), Arrangement.spacedBy(6.dp)) {
                StepsHead(page, Modifier.fillMaxWidth())
                HintRow(page, bar, Modifier.fillMaxWidth(), lengthBelow = true)
                if (groove.picked != null && page.kind != GroovePart.DRUMS) LengthRow(page, Modifier.fillMaxWidth())
                val columns = if (bar.lanes.size > 8) (bar.lanes.size + 1) / 2 else 4
                Box(Modifier.fillMaxWidth().weight(1f), Alignment.Center) { LaneRow(page, bar.lanes, lane, columns, Modifier.fillMaxWidth().heightIn(max = if (bar.lanes.size > columns) 200.dp else 100.dp)) }
                BarsRow(page, Modifier.fillMaxWidth())
            }
        }
        return
    }
    if (layout == Layout.COVER_SIDEWAYS) {
        Row(modifier, Arrangement.spacedBy(12.dp)) {
            grid(Modifier.weight(1.15f).fillMaxHeight())
            Column(Modifier.weight(1f), Arrangement.spacedBy(4.dp)) {
                HintRow(page, bar, Modifier.fillMaxWidth(), narrow = true, headed = true)
                LaneRow(page, bar.lanes, lane, if (bar.lanes.size > 4) (bar.lanes.size + 1) / 2 else 4, Modifier.fillMaxWidth().weight(1f))
                if (groove.picked != null && page.kind != GroovePart.DRUMS) LengthRow(page, Modifier.fillMaxWidth()) else BarsRow(page, Modifier.fillMaxWidth())
            }
        }
        return
    }
    BoxWithConstraints(modifier) {
        // One row of them leaves more room for the squares. Where a finger would not find them any more, there are two.
        val say = LocalSay.current
        val needs = if (bar.lanes.any { say.row(it).length > 4 }) 74.dp else 48.dp
        val columns = if (maxWidth / bar.lanes.size >= needs) maxOf(4, bar.lanes.size) else maxOf(4, (bar.lanes.size + 1) / 2)
        Column(Modifier.fillMaxSize()) {
            HintRow(page, bar, Modifier.fillMaxWidth(), headed = true, beside = beside)
            grid(Modifier.fillMaxWidth().weight(1f).padding(vertical = 2.dp))
            LaneRow(page, bar.lanes, lane, columns, Modifier.fillMaxWidth().height(if (bar.lanes.size > columns) 100.dp else 50.dp))
            BarsRow(page, Modifier.fillMaxWidth())
        }
    }
}

/** How long the picked note is, where the row of the picked note has no room for it. */
@Composable
private fun LengthRow(page: TapePage, modifier: Modifier) = Row(modifier, Arrangement.spacedBy(6.dp)) {
    SoftButton("Shorter", { page.parts.longer(.5) }, Modifier.weight(1f).height(48.dp), textSize = 14.sp)
    SoftButton("Longer", { page.parts.longer(2.0) }, Modifier.weight(1f).height(48.dp), textSize = 14.sp)
}

/** One line of help. While he holds on to a note, what can be done with it. */
@Composable
private fun HintRow(page: TapePage, bar: StepBar, modifier: Modifier, narrow: Boolean = false, /** It says whose squares these are, too, and has what [StepsHead] has where there is room for both. */ headed: Boolean = false, beside: Boolean = false, lengthBelow: Boolean = false) = Row(modifier.height(48.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
    val groove = page.groove
    val beat = groove.pickedBeat
    val steps = bar.now.steps
    if (beat != null) {
        val three = bar.now.timing.squares.getOrNull(beat) == 3
        Line("Beat ${beat % 4 + 1}", 16.sp, 700, Modifier.padding(horizontal = 6.dp))
        if (steps == StepSize.TRIPLETS) Line("All beats have three here", 15.sp, 500, Modifier.weight(1f), Tomo.QuietText)
        else if (three && beat !in bar.now.book.now.beatsInThrees) Line("You played this one in threes", 15.sp, 500, Modifier.weight(1f), Tomo.QuietText)
        else Choices(listOf(Choice(if (steps.squares == 1) "1 square" else "${steps.squares} squares"), Choice("3 squares")), if (three) 1 else 0, { page.parts.setThrees(beat, it == 1) }, Modifier.weight(1f), textSize = 15.sp)
        SoftButton("", { page.parts.pickBeat(null) }, Modifier.width(48.dp).height(48.dp), glyph = Glyph.CHECK, glyphSize = 16.dp, spoken = "Done with this beat")
        return@Row
    }
    if (groove.picked != null) {
        val each = Modifier.weight(1f).height(48.dp)
        SoftButton("Softer", { page.parts.louder(-20) }, each, textSize = 14.sp)
        SoftButton("Louder", { page.parts.louder(20) }, each, textSize = 14.sp)
        if (page.kind != GroovePart.DRUMS && !narrow && !lengthBelow) {
            SoftButton("Shorter", { page.parts.longer(.5) }, each, textSize = 14.sp)
            SoftButton("Longer", { page.parts.longer(2.0) }, each, textSize = 14.sp)
        }
        if (!narrow) SoftButton("Take out", page.parts::removePicked, each, textSize = 14.sp) // a tap on the note does the same
        SoftButton("", { page.parts.pick(null) }, Modifier.width(48.dp).height(48.dp), glyph = Glyph.CHECK, glyphSize = 16.dp, spoken = "Done with this note")
        return@Row
    }
    val say = LocalSay.current
    // Opened from the button at the end of this row, and closed by his pick, a note or another track.
    var choosing by remember(page.part, groove.picked, groove.pickedBeat) { mutableStateOf(false) }
    if (choosing) {
        Choices(
            StepSize.entries.map { Choice(say.steps(it), spoken = "${it.title}, ${it.count}", under = it.count) }, steps.ordinal,
            { page.parts.setSteps(StepSize.entries[it]); choosing = false }, Modifier.weight(1f), textSize = 14.sp, tall = 48.dp,
        )
        return@Row
    }
    val own = bar.now.book.now.takes.any { !it.tapped }
    val lit = page.kind in listOf(GroovePart.BASS, GroovePart.LEAD) && groove.of(GroovePart.RHYTHM).hasNotes
    val (first, second) = when {
        // Only the most important half has room there.
        headed -> "${page.name} steps" to if (own) "As you played it" else if (bar.notes.isEmpty()) "Tap where it goes" else "Hold to change it"
        own -> "Notes sit where you played them" to "Nothing moves unless you move it"
        page.kind == GroovePart.DRUMS -> "Pick a drum, tap where it goes" to "Hold one to change it"
        else -> "Pick a ${if (page.kind == GroovePart.RHYTHM) "chord" else if (page.kind == GroovePart.SAMPLES) "sound" else "note"}, tap where it goes" to if (lit) "Lighter squares fit the chord" else "Hold one to change it"
    }
    Column(Modifier.weight(1f).padding(start = 4.dp).fitsHeight(start = true)) {
        if (headed) Line(first, 19.sp, 800, Modifier.semantics { heading() }, page.color) else Line(first, 15.sp, 700)
        if (!narrow) Line(second, 14.sp, 500, color = Tomo.QuietText)
    }
    if (headed) {
        val empty = !page.has(page.part)
        if (page.parts.hasIdeas && if (narrow) empty else !(beside && empty)) SoftButton("", page::tryIdea, Modifier.width(50.dp).height(48.dp), fill = if (empty) page.color else Tomo.Control, glyph = Glyph.IDEA, glyphSize = 20.dp, spoken = if (page.triesBeats) "Try a beat" else "Try an idea")
        if (page.canUndo && !page.recording && !beside) SoftButton("", page::undo, Modifier.width(50.dp).height(48.dp), glyph = Glyph.UNDO, glyphSize = 18.dp, spoken = page.undoes)
    }
    val swings = page.part in groove.swinging
    val onSwing = rememberPeek()
    val much = "${(groove.swing * 100).roundToInt()}%"
    // A friendly word alone would not say what it changes, so what it means right now stands under it.
    val feels = say.friendly && !onSwing.open
    SoftButton(if (feels) "Bounce" else if (swings) "Swing $much" else "Swing", { page.model.open(Sheet.TIMING) }, Modifier.width(if (swings) 102.dp else 70.dp).peeks(onSwing).height(48.dp), on = swings, fill = if (swings) page.color else Tomo.Control, textSize = 15.sp, spoken = "Swing and timing of ${page.name}", under = if (!feels) null else if (swings) much else "off")
    val onSteps = rememberPeek()
    SoftButton(onSteps.say(say.steps(steps), steps.title), { choosing = true }, Modifier.width(78.dp).peeks(onSteps).height(48.dp), textSize = 15.sp, spoken = "Step size: ${steps.title}, ${steps.count}. Change", under = steps.count.takeIf { say.friendly })
}

private val StepSize.count get() = "$squares a beat"

/** What the next tap puts in. */
@Composable
private fun LaneRow(page: TapePage, lanes: List<Lane>, chosen: Int, columns: Int, modifier: Modifier) = Column(modifier, Arrangement.spacedBy(4.dp)) {
    val grain = LocalGrain.current
    val measurer = rememberTextMeasurer()
    val say = LocalSay.current
    val partColor = page.color
    lanes.chunked(columns).forEachIndexed { row, some ->
        Row(Modifier.weight(1f)) {
            some.forEachIndexed { column, lane ->
                val i = row * columns + column
                val on = i == chosen
                val peek = rememberPeek()
                val word = say.row(lane)
                Pressable({ page.parts.pickLane(i) }, Modifier.weight(1f).fillMaxHeight().semantics { selected = on }.peeks(peek), spoken = "Put in ${say.aloud(word, lane.label, lane.spoken)}") {
                    Spacer(Modifier.matchParentSize().drawWithCache {
                        val gap = (if (some.size > 4) 5 else 10).dp.toPx()
                        val shape = pebble(if (i % 2 == 0) Side.LEFT else Side.RIGHT, i * 2.3f + 1, size.width / 2, size.height / 2, size.width - gap, size.height - 5.dp.toPx())
                        val ring = Stroke(3.dp.toPx())
                        val name = measurer.firstThatFits(listOf(peek.say(word, lane.label), lane.label), words((if (some.size > 4) 17 else 18).sp, 800, if (on) Tomo.Ink else Tomo.Text), (size.width - gap) * .8f)
                        onDrawBehind {
                            print(shape, if (on) partColor else Tomo.Control, grain.takeIf { on })
                            if (on) drawPath(shape, Tomo.Text, style = ring)
                            drawWord(name, size.width / 2, size.height / 2)
                            if (i > 0 && lane.label == lanes[0].label) drawCircle(if (on) Tomo.Ink else Tomo.Text, 2.4.dp.toPx(), Offset(size.width / 2, size.height / 2 - name.size.height * .55f))
                        }
                    })
                }
            }
            repeat(columns - some.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}

/** Which bar the squares are of, more or fewer of them, and starting over. */
@Composable
private fun BarsRow(page: TapePage, modifier: Modifier) = Row(modifier.height(LocalSizes.current.tall(52.dp)), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
    val groove = page.groove
    val bars = groove.of(page.part).bars
    val names = (1..bars).map { Choice(if (bars > 1) "$it" else "Bar 1", spoken = "Bar $it") }
    val fewer = if (bars > 1) listOf(Choice("", Glyph.MINUS, "Only ${if (bars == 2) "1 bar" else "2 bars"}")) else emptyList()
    val more = if (bars < 4) listOf(Choice("", Glyph.PLUS, "Add ${if (bars == 1) "a bar" else "2 bars"}")) else emptyList()
    val all = names + fewer + more
    Choices(all, groove.bar, { i -> if (i < bars) page.parts.showBar(i) else if (all[i].glyph == Glyph.PLUS) page.parts.addBars() else page.parts.setBars(bars / 2) }, Modifier.weight(1.5f), textSize = 15.sp)
    HoldButton("Hold to erase", page::erase, Modifier.weight(1f).height(48.dp).dim(!page.has(page.part)), textSize = 14.sp)
}
