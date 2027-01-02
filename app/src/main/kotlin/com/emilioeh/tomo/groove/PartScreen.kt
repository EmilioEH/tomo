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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.emilioeh.tomo.audio.tape.LoopState
import com.emilioeh.tomo.contracts.GrooveNote
import com.emilioeh.tomo.contracts.GroovePart
import com.emilioeh.tomo.contracts.QuantizeTo
import com.emilioeh.tomo.play.TimingButton
import com.emilioeh.tomo.play.soundWord
import com.emilioeh.tomo.play.tryIdea
import com.emilioeh.tomo.play.undoes
import com.emilioeh.tomo.play.wasPlayed
import com.emilioeh.tomo.tape.TapePage
import com.emilioeh.tomo.tape.dim
import com.emilioeh.tomo.tape.lengthChoices
import com.emilioeh.tomo.ui.Layout
import com.emilioeh.tomo.ui.parts.Choice
import com.emilioeh.tomo.ui.parts.Choices
import com.emilioeh.tomo.ui.parts.HoldButton
import com.emilioeh.tomo.ui.parts.Pressable
import com.emilioeh.tomo.ui.parts.SoftButton
import com.emilioeh.tomo.ui.parts.WideSlider
import com.emilioeh.tomo.ui.parts.padShape
import com.emilioeh.tomo.ui.theme.Glyph
import com.emilioeh.tomo.ui.theme.Line
import com.emilioeh.tomo.ui.theme.LocalGrain
import com.emilioeh.tomo.ui.theme.LocalSizes
import com.emilioeh.tomo.ui.theme.Tomo
import com.emilioeh.tomo.ui.theme.bar
import com.emilioeh.tomo.ui.theme.drawWord
import com.emilioeh.tomo.ui.theme.fitsHeight
import com.emilioeh.tomo.ui.theme.mix
import com.emilioeh.tomo.ui.theme.oneLine
import com.emilioeh.tomo.ui.theme.pick
import com.emilioeh.tomo.ui.theme.print
import com.emilioeh.tomo.ui.theme.words
import com.emilioeh.tomo.ui.word

/** The squares of the picked track. The row over the timeline picks which one that is. [beside] its pads, which have the way back and the first idea. */
@Composable
fun StepsScreen(page: TapePage, layout: Layout, modifier: Modifier, beside: Boolean = false) = Box(modifier.fillMaxSize().padding(horizontal = 4.dp)) {
    if (page.recorded) RecordingInTheWay(page, Modifier.fillMaxSize()) else Steps(page, layout, Modifier.fillMaxSize(), beside)
}

/** Whose squares these are, something good to start from, and the way back from a mistake. */
@Composable
private fun StepsHead(page: TapePage, modifier: Modifier) = Row(modifier.height(48.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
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
    val held = groove.picked?.let { at -> bar.now.book.now.takes.getOrNull(at.take)?.notes?.getOrNull(at.index) }
    val touch = StepTouch(
        onSquare = page.parts::tapSquare, onNote = page.parts::remove, onHold = page.parts::pick, onHoldBeat = page.parts::pickBeat,
        onDraw = page.parts::drawNote, onStretch = page.parts::stretch, onMove = page.parts::move,
    )
    val grid: @Composable (Modifier) -> Unit = { m -> StepGrid(bar, lane, groove.picked, page.tape, page.time, Tomo.Gold, touch, m, partColor = page.color) }
    if (layout == Layout.UNFOLDED) {
        Row(modifier, Arrangement.spacedBy(20.dp)) {
            grid(Modifier.weight(1.25f).fillMaxHeight().padding(vertical = 4.dp))
            Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
                StepsHead(page, Modifier.fillMaxWidth())
                HintRow(page, bar, Modifier.fillMaxWidth())
                val columns = if (bar.lanes.size > 8) (bar.lanes.size + 1) / 2 else 4
                Box(Modifier.fillMaxWidth().weight(1f), Alignment.Center) {
                    if (held != null) HeldNote(page, held, Modifier.fillMaxWidth())
                    else LaneRow(page, bar.lanes, lane, columns, Modifier.fillMaxWidth().heightIn(max = if (bar.lanes.size > columns) 200.dp else 100.dp))
                }
                BarsRow(page, Modifier.fillMaxWidth(), high = 48.dp)
            }
        }
        return
    }
    if (layout == Layout.COVER_SIDEWAYS) {
        Row(modifier, Arrangement.spacedBy(12.dp)) {
            grid(Modifier.weight(1.15f).fillMaxHeight())
            // No gaps: two rows of lanes need all the height there is, and have some around each.
            Column(Modifier.weight(1f)) {
                HintRow(page, bar, Modifier.fillMaxWidth(), narrow = true, headed = true)
                if (held != null) HeldNote(page, held, Modifier.fillMaxWidth().weight(1f))
                else {
                    LaneRow(page, bar.lanes, lane, if (bar.lanes.size > 4) (bar.lanes.size + 1) / 2 else 4, Modifier.fillMaxWidth().weight(1f))
                    BarsRow(page, Modifier.fillMaxWidth())
                }
            }
        }
        return
    }
    BoxWithConstraints(modifier) {
        // One row of them leaves more room for the squares. Where a finger would not find them any more, there are two.
        val needs = if (bar.lanes.any { it.label.length > 4 }) 74.dp else 48.dp
        val columns = if (maxWidth / bar.lanes.size >= needs) maxOf(4, bar.lanes.size) else maxOf(4, (bar.lanes.size + 1) / 2)
        Column(Modifier.fillMaxSize()) {
            HintRow(page, bar, Modifier.fillMaxWidth(), headed = true, beside = beside)
            grid(Modifier.fillMaxWidth().weight(1f).padding(vertical = 2.dp))
            // They take turns in the same place, so the squares stay where they are under his finger.
            val lanesHigh = if (bar.lanes.size > columns) 100.dp else 50.dp
            if (held != null) HeldNote(page, held, Modifier.fillMaxWidth().height(lanesHigh + LocalSizes.current.tall(52.dp)))
            else {
                LaneRow(page, bar.lanes, lane, columns, Modifier.fillMaxWidth().height(lanesHigh))
                BarsRow(page, Modifier.fillMaxWidth())
            }
        }
    }
}

/** What there is to one note: how loud it is, and how long. A drum is as long as it is. */
@Composable
private fun HeldNote(page: TapePage, note: GrooveNote, modifier: Modifier) = Column(modifier, Arrangement.spacedBy(4.dp, Alignment.CenterVertically)) {
    val volume = note.velocity / 127f
    WideSlider("Volume", loudness(volume), volume, page.parts::setPickedVolume, "Volume of this note", Modifier.fillMaxWidth().weight(1f, fill = false).height(66.dp), page.color, rest = AS_LOUD, onUp = page.parts::volumeIsSet)
    if (page.kind != GroovePart.DRUMS) Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(6.dp)) {
        SoftButton("Shorter", { page.parts.longer(.5) }, Modifier.weight(1f).height(48.dp), textSize = 15.sp)
        SoftButton("Longer", { page.parts.longer(2.0) }, Modifier.weight(1f).height(48.dp), textSize = 15.sp)
    }
}

/** As loud as what he taps in. */
private const val AS_LOUD = 100 / 127f

private fun loudness(volume: Float) = when {
    volume < .35f -> "very soft"
    volume < .6f -> "soft"
    volume < .74f -> "a bit soft"
    volume < .83f -> "as you tap it in"
    volume < .94f -> "a bit loud"
    else -> "loud"
}

/** One line of help. While he holds on to a note, what can be done with it. */
@Composable
private fun HintRow(page: TapePage, bar: StepBar, modifier: Modifier, narrow: Boolean = false, /** It says whose squares these are, too, and has what [StepsHead] has where there is room for both. */ headed: Boolean = false, beside: Boolean = false) = Row(modifier.height(48.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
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
        val note = bar.notes.firstOrNull { it.at == groove.picked }
        Column(Modifier.weight(1f).padding(start = 4.dp).fitsHeight(start = true)) {
            Line(note?.let { bar.lanes[it.lane].let { lane -> if (bar.kind == GroovePart.DRUMS) lane.label else it.name } } ?: page.name, 19.sp, 800, Modifier.semantics { heading() }, page.color)
            Line("this ${if (bar.kind == GroovePart.DRUMS) "hit" else "note"}" + note?.let { ", on beat ${bar.whole(it.beat) + 1}" }.orEmpty(), 14.sp, 500, color = Tomo.QuietText)
        }
        SoftButton("Take out", page.parts::removePicked, Modifier.width(96.dp).height(48.dp), textSize = 15.sp) // a tap on the note does the same
        SoftButton("", { page.parts.pick(null) }, Modifier.width(48.dp).height(48.dp), glyph = Glyph.CHECK, glyphSize = 16.dp, spoken = "Done with this note")
        return@Row
    }
    // Opened from the button at the end of this row, and closed by his pick, a note or another track.
    var choosing by remember(page.part, groove.picked, groove.pickedBeat) { mutableStateOf(false) }
    if (choosing) {
        Choices(
            StepSize.entries.map { Choice(it.title, spoken = "${it.title}, ${it.count}", under = it.count) }, steps.ordinal,
            { page.parts.setSteps(StepSize.entries[it]); choosing = false }, Modifier.weight(1f), textSize = 14.sp, tall = 48.dp,
        )
        return@Row
    }
    val own = bar.now.book.now.takes.any { !it.tapped }
    val lit = page.kind in listOf(GroovePart.BASS, GroovePart.LEAD) && groove.of(GroovePart.RHYTHM).hasNotes
    val quantize = bar.now.quantize
    // What he taps in goes there too, which may be another square than the one he tapped.
    val onto = if (quantize == null || quantize.strength == 0 || quantize.to in listOf(QuantizeTo.OFF, QuantizeTo.AUTO)) null else "Quantize moves notes to ${quantize.to.word}${if (quantize.triplets) " triplets" else ""}"
    val (first, second) = when {
        onto != null -> (if (headed) "${page.name} steps" else "Tap where it goes") to onto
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
    // Beside the pads it may be up there already.
    if (!(beside && page.wasPlayed)) TimingButton(page, Modifier.width(78.dp).height(48.dp))
    SoftButton(steps.title, { choosing = true }, Modifier.width(78.dp).height(48.dp), textSize = 15.sp, spoken = "Step size: ${steps.title}, ${steps.count}. Change", under = steps.count)
}

/** In words, for under its name. */
val StepSize.count get() = "$squares a beat"

/** What the next tap puts in. */
@Composable
private fun LaneRow(page: TapePage, lanes: List<Lane>, chosen: Int, columns: Int, modifier: Modifier) = Column(modifier) {
    val grain = LocalGrain.current
    val measurer = rememberTextMeasurer()
    val partColor = page.color
    lanes.chunked(columns).forEachIndexed { row, some ->
        Row(Modifier.weight(1f)) {
            some.forEachIndexed { column, lane ->
                val i = row * columns + column
                val on = i == chosen
                Pressable({ page.parts.pickLane(i) }, Modifier.weight(1f).fillMaxHeight().semantics { selected = on }, spoken = "Put in ${lane.spoken}") {
                    Spacer(Modifier.matchParentSize().drawWithCache {
                        val gap = 6.dp.toPx()
                        val shape = padShape(gap / 2, gap / 2, size.width - gap, size.height - gap)
                        val ring = Stroke(3.dp.toPx())
                        val name = measurer.oneLine(lane.label, words((if (some.size > 4) 17 else 18).sp, 800, if (on) Tomo.Ink else Tomo.Text), (size.width - gap) * .8f)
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
private fun BarsRow(page: TapePage, modifier: Modifier, high: Dp = LocalSizes.current.tall(52.dp)) = Row(modifier.height(high), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
    val groove = page.groove
    val bars = groove.of(page.part).bars
    Choices((1..bars).map { Choice(if (bars > 1) "$it" else "Bar 1", spoken = "Bar $it") }, groove.bar, page.parts::showBar, Modifier.weight(1.2f), textSize = 15.sp)
    val button = Modifier.width(48.dp).height(48.dp)
    if (bars > 1) SoftButton("", { page.parts.setBars(bars / 2) }, button, glyph = Glyph.MINUS, glyphSize = 14.dp, spoken = "Only ${if (bars == 2) "1 bar" else "2 bars"}")
    if (bars < 4) SoftButton("", page.parts::addBars, button, glyph = Glyph.PLUS, glyphSize = 14.dp, spoken = "Add ${if (bars == 1) "a bar" else "2 bars"}")
    HoldButton("Hold to erase", page::erase, Modifier.weight(1f).height(48.dp).dim(!page.has(page.part)), textSize = 14.sp)
}
