package com.emilioeh.tomo.groove

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.emilioeh.tomo.audio.tape.LoopState
import com.emilioeh.tomo.contracts.Feel
import com.emilioeh.tomo.contracts.GroovePart
import com.emilioeh.tomo.play.soundWord
import com.emilioeh.tomo.play.startIfStill
import com.emilioeh.tomo.tape.TapePage
import com.emilioeh.tomo.tape.beatsIn
import com.emilioeh.tomo.tape.dim
import com.emilioeh.tomo.ui.Layout
import com.emilioeh.tomo.ui.parts.Choice
import com.emilioeh.tomo.ui.parts.Choices
import com.emilioeh.tomo.ui.parts.HoldButton
import com.emilioeh.tomo.ui.parts.PadLook
import com.emilioeh.tomo.ui.parts.PebbleGrid
import com.emilioeh.tomo.ui.parts.Pressable
import com.emilioeh.tomo.ui.parts.SoftButton
import com.emilioeh.tomo.ui.theme.Glyph
import com.emilioeh.tomo.ui.theme.GlyphIcon
import com.emilioeh.tomo.ui.theme.Line
import com.emilioeh.tomo.ui.theme.LocalGrain
import com.emilioeh.tomo.ui.theme.Side
import com.emilioeh.tomo.ui.theme.Tomo
import com.emilioeh.tomo.ui.theme.bar
import com.emilioeh.tomo.ui.theme.drawWord
import com.emilioeh.tomo.ui.theme.lozenge
import com.emilioeh.tomo.ui.theme.mix
import com.emilioeh.tomo.ui.theme.oneLine
import com.emilioeh.tomo.ui.theme.pebble
import com.emilioeh.tomo.ui.theme.pick
import com.emilioeh.tomo.ui.theme.print
import com.emilioeh.tomo.ui.theme.words
import kotlin.math.ceil

/** The squares of the chosen part. The bar below still picks which one that is. */
@Composable
fun StepsScreen(page: TapePage, layout: Layout, modifier: Modifier) = Steps(page, layout, modifier.padding(horizontal = if (layout == Layout.UNFOLDED) 8.dp else 6.dp))

/** Back to all four, whose squares these are, and the way back from a mistake. */
@Composable
fun StepsHead(page: TapePage, modifier: Modifier = Modifier) = Row(modifier.height(50.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
    Pressable(page.parts::close, Modifier.size(48.dp), spoken = "All four parts") { GlyphIcon(Glyph.BACK, 20.dp, Tomo.QuietText) }
    Column(Modifier.weight(1f)) {
        Line("${page.part.word} steps", 21.sp, 800, Modifier.semantics { heading() })
        Line(page.soundWord(), 14.sp, 500, color = Tomo.QuietText)
    }
    UndoButton(page, "Undo", Modifier.width(98.dp))
}

@Composable
private fun UndoButton(page: TapePage, word: String, modifier: Modifier) =
    SoftButton(word, page.parts::undo, modifier.height(48.dp).dim(!page.groove.of(page.part).book.canUndo && !page.groove.recording), glyph = Glyph.UNDO, textSize = 15.sp, glyphSize = 17.dp)

/** A part is one or the other. What was recorded has no notes to change. */
@Composable
private fun RecordingInTheWay(page: TapePage, modifier: Modifier) = Column(modifier.fillMaxWidth().padding(24.dp), Arrangement.spacedBy(14.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
    Line("${page.part.word} is a recording", 21.sp, 800)
    Line("Erase it to put notes here instead.", 16.sp, 500, color = Tomo.QuietText)
    HoldButton("Hold to erase it", page.loops::erase, Modifier.width(260.dp), line = mix(Tomo.QuietText, Tomo.Night, .35f))
}

private val TapePage.recorded get() = tape.loop.state != LoopState.EMPTY && tape.loop.state != LoopState.NO_ROOM

// ---- tapping steps

@Composable
private fun Steps(page: TapePage, layout: Layout, modifier: Modifier) {
    if (page.recorded) return RecordingInTheWay(page, modifier)
    val groove = page.groove
    val part = page.part
    val folded = layout != Layout.UNFOLDED
    val partColor = page.part.color
    val bar = remember(groove.parts, groove.live, groove.key, groove.bar, part) { StepBar.of(part, groove) }
    val lane = groove.lanes[part.ordinal].coerceIn(bar.lanes.indices)
    val touch = StepTouch(
        onSquare = page.parts::tapSquare, onNote = page.parts::remove, onHold = page.parts::pick, onHoldBeat = page.parts::pickBeat,
        onDraw = page.parts::drawNote, onStretch = page.parts::stretch, onMove = page.parts::move,
    )
    val grid: @Composable (Modifier) -> Unit = { m -> StepGrid(bar, lane, folded, groove.picked, page.tape, page.time, Tomo.Gold, touch, m, partColor = partColor) }
    if (layout == Layout.COVER_SIDEWAYS) {
        Row(modifier.padding(top = 6.dp), Arrangement.spacedBy(12.dp)) {
            grid(Modifier.weight(1.25f).fillMaxHeight())
            Column(Modifier.weight(1f), Arrangement.spacedBy(6.dp)) {
                HintRow(page, bar, folded = true, Modifier.fillMaxWidth(), narrow = true)
                if (groove.picked != null && part != GroovePart.DRUMS) Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(6.dp)) {
                    SoftButton("Shorter", { page.parts.longer(.5) }, Modifier.weight(1f).height(48.dp), textSize = 14.sp)
                    SoftButton("Longer", { page.parts.longer(2.0) }, Modifier.weight(1f).height(48.dp), textSize = 14.sp)
                }
                LaneRow(page, bar.lanes, lane, 4, Modifier.fillMaxWidth().weight(1f))
                BarsRow(page, Modifier.fillMaxWidth(), withIdea = false)
            }
        }
        return
    }
    Column(modifier) {
        if (!folded && part != GroovePart.DRUMS && part != GroovePart.RHYTHM) ChordStrip(bar, Modifier.fillMaxWidth().padding(top = 8.dp).height(32.dp))
        grid(Modifier.fillMaxWidth().weight(1f).padding(top = 6.dp))
        HintRow(page, bar, folded = folded, Modifier.fillMaxWidth().padding(vertical = 4.dp))
        if (folded) LaneRow(page, bar.lanes, lane, bar.lanes.size, Modifier.fillMaxWidth().height(62.dp).padding(bottom = 4.dp))
        BarsRow(page, Modifier.fillMaxWidth(), withIdea = true)
    }
}

/** One line of help. While he holds on to a note, what can be done with it. */
@Composable
private fun HintRow(page: TapePage, bar: StepBar, folded: Boolean, modifier: Modifier, narrow: Boolean = false) = Row(modifier.height(48.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
    val groove = page.groove
    val beat = groove.pickedBeat
    if (beat != null) {
        val three = bar.now.timing.squares.getOrNull(beat) == 3
        Line("Beat ${beat % 4 + 1}", 16.sp, 700, Modifier.padding(horizontal = 6.dp))
        if (three && beat !in bar.now.book.now.beatsInThrees) Line("You played this one in threes", 15.sp, 500, Modifier.weight(1f), Tomo.QuietText)
        else Choices(listOf(Choice("4 squares"), Choice("3 squares")), if (three) 1 else 0, { page.parts.setThrees(beat, it == 1) }, Modifier.weight(1f), textSize = 15.sp)
        SoftButton("", { page.parts.pickBeat(null) }, Modifier.width(48.dp).height(48.dp), glyph = Glyph.CHECK, glyphSize = 16.dp, spoken = "Done with this beat")
        return@Row
    }
    if (groove.picked != null) {
        val each = Modifier.weight(1f).height(48.dp)
        SoftButton("Softer", { page.parts.louder(-20) }, each, textSize = 14.sp)
        SoftButton("Louder", { page.parts.louder(20) }, each, textSize = 14.sp)
        if (page.part != GroovePart.DRUMS && !narrow) {
            SoftButton("Shorter", { page.parts.longer(.5) }, each, textSize = 14.sp)
            SoftButton("Longer", { page.parts.longer(2.0) }, each, textSize = 14.sp)
        }
        if (!narrow) SoftButton("Take out", page.parts::removePicked, each, textSize = 14.sp) // a tap on the note does the same
        SoftButton("", { page.parts.pick(null) }, Modifier.width(48.dp).height(48.dp), glyph = Glyph.CHECK, glyphSize = 16.dp, spoken = "Done with this note")
        return@Row
    }
    val own = bar.now.book.now.takes.any { !it.tapped }
    val lit = page.part in listOf(GroovePart.BASS, GroovePart.LEAD) && groove.of(GroovePart.RHYTHM).hasNotes
    val (first, second) = when {
        own -> "Notes sit where you played them" to "Nothing moves unless you move it"
        folded && page.part == GroovePart.DRUMS -> "Pick a drum, tap where it goes" to "Hold one to change it"
        folded -> "Pick a ${if (page.part == GroovePart.RHYTHM) "chord" else "note"}, tap where it goes" to if (lit) "Lighter squares fit the chord" else "Hold one to change it"
        lit -> "Lighter squares always fit the chord. The others can work too." to ""
        else -> "Tap a square. Pull to the right for a long one, hold one to change it." to ""
    }
    Column(Modifier.weight(1f).padding(start = 4.dp)) {
        Line(first, if (second.isEmpty()) 15.sp else 16.sp, if (second.isEmpty()) 500 else 700, color = if (second.isEmpty()) Tomo.QuietText else Tomo.Text)
        if (second.isNotEmpty()) Line(second, 14.sp, 500, color = Tomo.QuietText)
    }
    if (narrow) SoftButton("", { page.parts.tryIdea(); page.startIfStill() }, Modifier.width(48.dp).height(48.dp), glyph = Glyph.IDEA, glyphSize = 19.dp, spoken = "Try an idea")
}

/** Folded: what the next tap puts in. */
@Composable
private fun LaneRow(page: TapePage, lanes: List<Lane>, chosen: Int, columns: Int, modifier: Modifier) = Column(modifier, Arrangement.spacedBy(4.dp)) {
    val grain = LocalGrain.current
    val measurer = rememberTextMeasurer()
    val partColor = page.part.color
    lanes.chunked(columns).forEachIndexed { row, some ->
        Row(Modifier.weight(1f)) {
            some.forEachIndexed { column, lane ->
                val i = row * columns + column
                val on = i == chosen
                Pressable({ page.parts.pickLane(i) }, Modifier.weight(1f).fillMaxHeight().semantics { selected = on }, spoken = lane.spoken) {
                    Spacer(Modifier.matchParentSize().drawWithCache {
                        val gap = (if (some.size > 4) 5 else 10).dp.toPx()
                        val shape = pebble(if (i % 2 == 0) Side.LEFT else Side.RIGHT, i * 2.3f + 1, size.width / 2, size.height / 2, size.width - gap, size.height - 5.dp.toPx())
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

@Composable
private fun ChordStrip(bar: StepBar, modifier: Modifier) {
    val measurer = rememberTextMeasurer()
    val chords = bar.chordsHere
    val spoken = if (chords.isEmpty()) "No chords in your Rhythm part yet" else "Chords from your Rhythm part: " + chords.joinToString { it.name }
    Spacer(modifier.semantics { contentDescription = spoken }.drawWithCache {
        val label = 44.dp.toPx()
        val gap = 8.dp.toPx()
        val beatWide = (size.width - label - gap * 3) / 4
        fun x(beat: Double) = label + beat.toFloat() * beatWide + beat.toInt().coerceAtMost(3) * gap
        val fill = mix(Tomo.Rhythm, Tomo.Night, .72f)
        val names = chords.map { chord ->
            val wide = x(chord.until) - x(chord.from) - 5.dp.toPx()
            Triple(x(chord.from) + 2.5.dp.toPx(), wide, measurer.oneLine(chord.name, words(16.sp, 800), wide * .8f))
        }
        val none = measurer.oneLine(spoken, words(14.sp, 500, Tomo.QuietText), size.width - label)
        onDrawBehind {
            for ((left, wide, name) in names) {
                bar(fill, left, 0f, wide, size.height, 11.dp.toPx())
                drawWord(name, left + minOf(wide / 2, 12.dp.toPx() + name.size.width / 2f), size.height / 2)
            }
            if (names.isEmpty()) drawWord(none, label + none.size.width / 2f, size.height / 2)
        }
    })
}

/** Which bar the squares are of, and something good to start from. */
@Composable
private fun BarsRow(page: TapePage, modifier: Modifier, withIdea: Boolean) = Row(modifier.height(54.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
    val groove = page.groove
    val bars = groove.of(page.part).bars
    val names = (1..bars).map { Choice(if (bars > 2) "$it" else "Bar $it", spoken = "Bar $it") } + if (bars < 4) listOf(Choice("Add", Glyph.PLUS, "Add ${if (bars == 1) "a bar" else "2 bars"}")) else emptyList()
    Choices(names, groove.bar, { if (it == bars) page.parts.addBars() else page.parts.showBar(it) }, Modifier.weight(1.6f), textSize = 15.sp)
    if (withIdea) SoftButton(if (page.part == GroovePart.DRUMS) "Try a beat" else "Try an idea", { page.parts.tryIdea(); page.startIfStill() }, Modifier.weight(1f).height(52.dp), glyph = Glyph.IDEA, textSize = 15.sp, glyphSize = 18.dp)
}
