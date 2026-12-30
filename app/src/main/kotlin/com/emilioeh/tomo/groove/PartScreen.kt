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
import com.emilioeh.tomo.tape.PlayPebble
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

/** One part: tap its steps, play it live, or change its sound. */
@Composable
fun PartScreen(page: TapePage, layout: Layout, modifier: Modifier) {
    val steps = page.groove.page == PartPage.STEPS
    when (layout) {
        Layout.UNFOLDED -> Column(modifier.fillMaxSize().padding(horizontal = 8.dp)) {
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
                PartTabs(page, Modifier.weight(1f))
                if (steps) {
                    WaysRow(page, Modifier.width(204.dp))
                    KeyButton(page, Modifier.width(112.dp))
                    UndoButton(page, "Undo", Modifier.width(94.dp))
                }
            }
            if (steps) Steps(page, layout, Modifier.weight(1f)) else Live(page, layout, Modifier.weight(1f))
        }

        Layout.COVER -> Column(modifier.fillMaxSize().padding(horizontal = 6.dp)) {
            PartTabs(page, Modifier.fillMaxWidth())
            WaysRow(page, Modifier.fillMaxWidth().padding(top = 6.dp), withSound = true)
            when (page.groove.page) {
                PartPage.STEPS -> Steps(page, layout, Modifier.weight(1f))
                PartPage.LIVE -> Live(page, layout, Modifier.weight(1f))
                else -> PartPanel(page, Modifier.weight(1f).padding(horizontal = 10.dp, vertical = 14.dp), Tomo.Night, ways = false)
            }
        }

        Layout.COVER_SIDEWAYS -> Column(modifier.fillMaxSize().padding(horizontal = 6.dp)) {
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
                PartTabs(page, Modifier.weight(1.25f))
                WaysRow(page, Modifier.weight(1f), withSound = true)
            }
            when (page.groove.page) {
                PartPage.STEPS -> Steps(page, layout, Modifier.weight(1f))
                PartPage.LIVE -> Live(page, layout, Modifier.weight(1f))
                else -> PartPanel(page, Modifier.weight(1f).padding(horizontal = 40.dp, vertical = 10.dp), Tomo.Night, ways = false)
            }
        }
    }
}

/** Back to all four, and the four by name. A full shape has something in it. */
@Composable
private fun PartTabs(page: TapePage, modifier: Modifier) = Row(modifier, Arrangement.spacedBy(4.dp), Alignment.CenterVertically) {
    Pressable(page.parts::close, Modifier.size(48.dp), spoken = "All four parts") { GlyphIcon(Glyph.BACK, 20.dp, Tomo.QuietText) }
    val grain = LocalGrain.current
    val chosen = page.tape.chosen
    Row(
        Modifier.weight(1f).height(50.dp).drawWithCache {
            val each = size.width / 4
            val edge = 3.dp.toPx()
            val back = lozenge(0f, 0f, size.width, size.height)
            val on = lozenge(chosen * each + edge, edge, each - 2 * edge, size.height - 2 * edge)
            onDrawBehind {
                drawPath(back, Tomo.Panel)
                print(on, Tomo.Violet, grain)
            }
        },
    ) {
        for (part in GroovePart.entries) {
            val on = part == page.part
            val full = page.groove.shown(part).hasNotes || page.tape.now.loops[part.ordinal].bars > 0
            Pressable({ if (!on) page.parts.open(part, page.groove.page ?: PartPage.STEPS) }, Modifier.weight(1f).fillMaxHeight().semantics { selected = on }, spoken = part.word, state = if (full) null else "Empty") {
                Row(Modifier.padding(horizontal = 4.dp), Arrangement.spacedBy(5.dp), Alignment.CenterVertically) {
                    Spacer(Modifier.size(13.dp, 18.dp).drawWithCache {
                        val shape = pebble(if (part.ordinal % 2 == 0) Side.LEFT else Side.RIGHT, part.ordinal * 3f + 1, size.width / 2, size.height / 2, size.width, size.height)
                        val dots = Stroke(1.6.dp.toPx(), cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(.6.dp.toPx(), 3.2.dp.toPx())))
                        val dotColor = if (page.groove.isOnFm1(part)) Tomo.Mint else Tomo.Coral
                        onDrawBehind { if (full) print(shape, if (on) Tomo.Ink else dotColor, grain.takeIf { !on }) else drawPath(shape, if (on) Tomo.Ink else Tomo.QuietText, style = dots) }
                    })
                    Line(part.word, 15.sp, 700, Modifier.weight(1f, fill = false), if (on) Tomo.Ink else Tomo.QuietText)
                }
            }
        }
    }
}

@Composable
fun WaysRow(page: TapePage, modifier: Modifier, withSound: Boolean = false) {
    val ways = if (withSound) PartPage.entries else listOf(PartPage.STEPS, PartPage.LIVE)
    Choices(ways.map { Choice(it.word) }, ways.indexOf(page.groove.page), { page.parts.turnTo(ways[it]) }, modifier, textSize = 15.sp)
}

@Composable
private fun UndoButton(page: TapePage, word: String, modifier: Modifier) =
    SoftButton(word, page.parts::undo, modifier.height(48.dp).dim(!page.groove.of(page.part).book.canUndo && !page.groove.recording), glyph = Glyph.UNDO, textSize = 15.sp, glyphSize = 17.dp)

/** A part is one or the other. What was recorded has no notes to change. */
@Composable
private fun RecordingInTheWay(page: TapePage, modifier: Modifier) = Column(modifier.fillMaxWidth().padding(24.dp), Arrangement.spacedBy(14.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
    Line("${page.part.word} is a recording", 21.sp, 800)
    Line("Erase it to put notes here instead.", 16.sp, 500, color = Tomo.QuietText)
    HoldButton("Hold to erase it", page.loops::erase, Modifier.width(260.dp), line = mix(Tomo.Coral, Tomo.Night, .35f))
}

private val TapePage.recorded get() = tape.loop.state != LoopState.EMPTY && tape.loop.state != LoopState.NO_ROOM

private fun TapePage.partColor(): androidx.compose.ui.graphics.Color = if (groove.isOnFm1(part)) Tomo.Mint else Tomo.Coral

// ---- tapping steps

@Composable
private fun Steps(page: TapePage, layout: Layout, modifier: Modifier) {
    if (page.recorded) return RecordingInTheWay(page, modifier)
    val groove = page.groove
    val part = page.part
    val folded = layout != Layout.UNFOLDED
    val partColor = page.partColor()
    val bar = remember(groove.parts, groove.live, groove.key, groove.bar, part) { StepBar.of(part, groove) }
    val lane = groove.lanes[part.ordinal].coerceIn(bar.lanes.indices)
    val touch = StepTouch(
        onSquare = page.parts::tapSquare, onNote = page.parts::remove, onHold = page.parts::pick, onHoldBeat = page.parts::pickBeat,
        onDraw = page.parts::drawNote, onStretch = page.parts::stretch, onMove = page.parts::move,
    )
    val grid: @Composable (Modifier) -> Unit = { m -> StepGrid(bar, lane, folded, groove.picked, page.tape, page.time, page.hot, touch, m, partColor = partColor) }
    if (layout == Layout.COVER_SIDEWAYS) {
        Row(modifier.padding(top = 6.dp), Arrangement.spacedBy(12.dp)) {
            grid(Modifier.weight(1.25f).fillMaxHeight())
            Column(Modifier.weight(1f), Arrangement.spacedBy(6.dp)) {
                HintRow(page, bar, withUndo = true, Modifier.fillMaxWidth(), narrow = true)
                if (groove.picked != null && part != GroovePart.DRUMS) Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(6.dp)) {
                    SoftButton("Shorter", { page.parts.longer(.5) }, Modifier.weight(1f).height(48.dp), textSize = 14.sp)
                    SoftButton("Longer", { page.parts.longer(2.0) }, Modifier.weight(1f).height(48.dp), textSize = 14.sp)
                }
                LaneRow(page, bar.lanes, lane, 4, Modifier.fillMaxWidth().weight(1f))
                TransportRow(page, 58.dp, Modifier.fillMaxWidth(), withSound = false, withIdea = false)
            }
        }
        return
    }
    Column(modifier) {
        if (!folded && part != GroovePart.DRUMS && part != GroovePart.RHYTHM) ChordStrip(bar, Modifier.fillMaxWidth().padding(top = 8.dp).height(32.dp))
        grid(Modifier.fillMaxWidth().weight(1f).padding(top = 6.dp))
        HintRow(page, bar, withUndo = folded, Modifier.fillMaxWidth().padding(vertical = 4.dp))
        if (folded) LaneRow(page, bar.lanes, lane, bar.lanes.size, Modifier.fillMaxWidth().height(62.dp).padding(bottom = 4.dp))
        TransportRow(page, if (folded) 60.dp else 74.dp, Modifier.fillMaxWidth(), withSound = !folded, withIdea = true)
    }
}

/** One line of help. While he holds on to a note, what can be done with it. */
@Composable
private fun HintRow(page: TapePage, bar: StepBar, withUndo: Boolean, modifier: Modifier, narrow: Boolean = false) = Row(modifier.height(48.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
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
        withUndo && page.part == GroovePart.DRUMS -> "Pick a drum, tap where it goes" to "Hold one to change it"
        withUndo -> "Pick a ${if (page.part == GroovePart.RHYTHM) "chord" else "note"}, tap where it goes" to if (lit) "Lighter squares fit the chord" else "Hold one to change it"
        lit -> "Lighter squares always fit the chord. The others can work too." to ""
        else -> "Tap a square. Pull to the right for a long one, hold one to change it." to ""
    }
    Column(Modifier.weight(1f).padding(start = 4.dp)) {
        Line(first, if (second.isEmpty()) 15.sp else 16.sp, if (second.isEmpty()) 500 else 700, color = if (second.isEmpty()) Tomo.QuietText else Tomo.Text)
        if (second.isNotEmpty()) Line(second, 14.sp, 500, color = Tomo.QuietText)
    }
    if (withUndo && narrow) {
        // No room for words, and the notes below need the height.
        SoftButton("", page.parts::tryIdea, Modifier.width(48.dp).height(48.dp), glyph = Glyph.IDEA, glyphSize = 19.dp, spoken = "Try an idea")
        SoftButton("", page.parts::undo, Modifier.width(48.dp).height(48.dp).dim(!groove.of(page.part).book.canUndo && !groove.recording), glyph = Glyph.UNDO, glyphSize = 18.dp, spoken = "Undo")
    } else if (withUndo) {
        UndoButton(page, "Undo", Modifier.width(98.dp))
    }
}

/** Folded: what the next tap puts in. */
@Composable
private fun LaneRow(page: TapePage, lanes: List<Lane>, chosen: Int, columns: Int, modifier: Modifier) = Column(modifier, Arrangement.spacedBy(4.dp)) {
    val grain = LocalGrain.current
    val measurer = rememberTextMeasurer()
    val partColor = page.partColor()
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
        val fill = mix(Tomo.Coral, Tomo.Night, .72f)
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

@Composable
private fun TransportRow(page: TapePage, tall: Dp, modifier: Modifier, withSound: Boolean = true, withIdea: Boolean = true) =
    Row(modifier.height(tall), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        val groove = page.groove
        val bars = groove.of(page.part).bars
        PlayPebble(page, Modifier.size(tall * 1.08f, tall))
        val more = bars < 4
        val names = (1..bars).map { Choice(if (bars > 2) "$it" else "Bar $it", spoken = "Bar $it") } + if (more) listOf(Choice("Add", Glyph.PLUS, "Add ${if (bars == 1) "a bar" else "2 bars"}")) else emptyList()
        Choices(names, groove.bar, { if (it == bars) page.parts.addBars() else page.parts.showBar(it) }, Modifier.weight(1.45f), color = page.hot, textSize = 15.sp)
        if (withIdea) {
            SoftButton("Try an idea", page.parts::tryIdea, Modifier.weight(1f).height(maxOf(tall, 48.dp)), glyph = Glyph.IDEA, textSize = 14.sp, glyphSize = 17.dp)
        }
        if (!withSound) return@Row // it has a tab of its own right above
        if (groove.isOnFm1(page.part)) {
            val ch = groove.fm1Channels[page.part]
            SoftButton(
                "Played by the FM-1",
                { page.model.open(com.emilioeh.tomo.Sheet.PART) },
                Modifier.weight(1.1f).height(maxOf(tall, 48.dp)),
                fill = Tomo.Panel,
                textSize = 14.sp,
                spoken = "Played by the FM-1, Track $ch",
            )
        } else {
            val sound = groove.of(page.part).sound
            SoftButton(sound.title, { page.model.open(com.emilioeh.tomo.Sheet.PART) }, Modifier.weight(1f).height(maxOf(tall, 48.dp)), glyph = Glyph.NOTE, textSize = 15.sp, glyphSize = 16.dp, spoken = "Sound: ${sound.title}")
        }
    }

// ---- playing live

@Composable
private fun Live(page: TapePage, layout: Layout, modifier: Modifier) {
    if (page.recorded) return RecordingInTheWay(page, modifier)
    val pads: @Composable (Modifier) -> Unit = { m -> LivePads(page, layout, m) }
    if (layout == Layout.COVER_SIDEWAYS) {
        Row(modifier.padding(top = 6.dp), Arrangement.spacedBy(12.dp)) {
            pads(Modifier.weight(1.25f).fillMaxHeight())
            Column(Modifier.weight(1f), Arrangement.spacedBy(6.dp)) {
                LiveStrip(page, Modifier.fillMaxWidth().weight(1f))
                RecordRow(page, 62.dp, Modifier.fillMaxWidth(), narrow = true)
                Feels(page, Modifier.fillMaxWidth(), narrow = true)
            }
        }
        return
    }
    val open = layout == Layout.UNFOLDED
    Column(modifier) {
        LiveStrip(page, Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 8.dp).height(if (open) 84.dp else 62.dp))
        pads(Modifier.fillMaxWidth().weight(1f))
        RecordRow(page, if (open) 82.dp else 76.dp, Modifier.fillMaxWidth().padding(vertical = 6.dp), folded = !open)
        Feels(page, Modifier.fillMaxWidth())
    }
}

@Composable
private fun LivePads(page: TapePage, layout: Layout, modifier: Modifier) {
    val lanes = lanesOf(page.part, page.groove.key)
    val partColor = page.partColor()
    // When the finger really came down, for whatever follows from it.
    val touched = remember { longArrayOf(0) }
    PebbleGrid(
        pads = lanes.mapIndexed { i, lane -> PadLook(lane.label, lane.spoken, if (i % 2 == 0) Side.LEFT else Side.RIGHT, (i + page.part.ordinal) * 4.3f + 1) },
        columns = if (lanes.size <= 4) 2 else 4,
        down = page.groove.down,
        color = partColor,
        fm1 = false,
        onDown = { finger, pad -> page.parts.padDown(finger, pad, touched[0]) },
        onUp = { finger -> page.parts.padUp(finger, touched[0]) },
        modifier = modifier,
        gapX = if (layout == Layout.UNFOLDED) 22.dp else 12.dp,
        onTime = { touched[0] = it },
    )
}

/** What is in the part, from the first bar to the last, and where the music is. */
@Composable
private fun LiveStrip(page: TapePage, modifier: Modifier) {
    val groove = page.groove
    val part = page.part
    val partColor = page.partColor()
    val now = groove.shown(part)
    val measurer = rememberTextMeasurer()
    val hot = page.hot
    val tape = page.tape.now
    Spacer(modifier.semantics { contentDescription = if (now.hasNotes) "${now.count} notes in ${now.bars} ${if (now.bars == 1) "bar" else "bars"}" else "Nothing here yet" }.drawWithCache {
        val top = 12.dp.toPx()
        val gap = 7.dp.toPx()
        val high = size.height - top
        val barWide = (size.width - gap * (now.bars - 1)) / now.bars
        val inset = 7.dp.toPx()
        fun x(beat: Double): Float = (beat / 4).toInt().coerceAtMost(now.bars - 1).let { b -> b * (barWide + gap) + inset + ((beat - b * 4) / 4).toFloat() * (barWide - 2 * inset) }
        val lanes = lanesOf(part, groove.key)
        val chords = part == GroovePart.RHYTHM
        val pitches = now.timing.notes.map { note -> if (part == GroovePart.DRUMS) note.note.drum!!.ordinal else note.note.place?.let { groove.key.jam.note(it) } ?: 0 }
        val low = minOf(lanes.first().pitch(groove.key.jam), pitches.minOrNull() ?: Int.MAX_VALUE)
        val span = maxOf(lanes.last().pitch(groove.key.jam), pitches.maxOrNull() ?: 0) - low
        val long = now.timing.notes.soundingBeats(part, now.beats)
        val thick = if (chords) high * .7f else minOf(high * .15f, 11.dp.toPx())
        var lastName = ""
        val marks = now.timing.notes.zip(pitches).sortedBy { it.first.beat }.map { (one, pitch) ->
            val y = if (chords) top + high / 2 else top + high * (.86f - .72f * (pitch - low) / span.coerceAtLeast(1))
            val wide = (((long[one.at] ?: .0) / 4).toFloat() * (barWide - 2 * inset)).coerceAtLeast(if (chords) 9.dp.toPx() else thick)
            val from = x(one.beat)
            val name = if (chords) nameOf(one.note, groove.key) else ""
            // Only the first of each chord carries its name.
            val word = if (name.isNotEmpty() && name != lastName && wide > 20.dp.toPx()) measurer.oneLine(name, words(16.sp, 800, Tomo.Ink), wide * .86f) else null
            lastName = name
            Triple(one.beat, floatArrayOf(from, y - thick / 2, minOf(wide, x(minOf(one.beat + 8, now.beats.toDouble())) - from + inset / 2), thick), word)
        }
        val dimmed = mix(partColor, Tomo.Control, .52f)
        val head = pick(0f, 0f, 8.dp.toPx(), 180f)
        onDrawBehind {
            for (b in 0 until now.bars) {
                val left = b * (barWide + gap)
                bar(Tomo.Control, left, top, barWide, high, 14.dp.toPx())
                for (beat in 1..3) bar(Tomo.Line, left + inset + beat * (barWide - 2 * inset) / 4 - 1.dp.toPx(), top + high * .1f, 2.dp.toPx(), high * .8f, 1.dp.toPx())
            }
            val since = tape.beatsIn(page.time.beats.doubleValue)
            val at = if (since == null || since < 0) -1.0 else since.mod(now.beats.toDouble())
            for ((beat, r, word) in marks) {
                bar(if (at < 0 || beat <= at) partColor else dimmed, r[0], r[1], r[2], r[3], minOf(r[2], r[3]) / 2 * if (chords) .5f else 1f)
                if (word != null) drawWord(word, r[0] + r[2] / 2, r[1] + r[3] / 2)
            }
            if (at >= 0) {
                val line = x(at)
                bar(hot, line - 1.5.dp.toPx(), top - 4.dp.toPx(), 3.dp.toPx(), high + 6.dp.toPx(), 1.5.dp.toPx())
                translate(line, 7.dp.toPx()) { drawPath(head, hot) }
            }
        }
    })
}

private inline fun androidx.compose.ui.graphics.drawscope.DrawScope.translate(x: Float, y: Float, block: androidx.compose.ui.graphics.drawscope.DrawScope.() -> Unit) {
    drawContext.transform.translate(x, y)
    try { block() } finally { drawContext.transform.translate(-x, -y) }
}

@Composable
private fun RecordRow(page: TapePage, tall: Dp, modifier: Modifier, narrow: Boolean = false, folded: Boolean = narrow) = Row(modifier.height(tall), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
    val groove = page.groove
    val grain = LocalGrain.current
    val measurer = rememberTextMeasurer()
    val on = groove.recording
    val has = groove.of(page.part).hasNotes
    val now = page.tape.now
    val fm1Ch = groove.fm1Channels[page.part]
    Pressable({ page.parts.record(page.model.phone.nanos) }, Modifier.size(tall * 1.08f, tall), spoken = if (on) "Stop recording" else "Record what you play") {
        Spacer(Modifier.matchParentSize().drawWithCache {
            val shape = pebble(Side.LEFT, 5f, size.width / 2, size.height / 2, size.width, size.height)
            val count = (1..4).map { measurer.oneLine("$it", words((size.height * .42f / density / fontScale).sp, 900, Tomo.Ink), size.width) }
            onDrawBehind {
                print(shape, Tomo.Coral, grain)
                val before = if (on && now.playing) -(page.time.beats.doubleValue - now.zeroBeat) else 0.0
                val middle = Offset(size.width / 2, size.height / 2)
                val r = size.height * .15f
                when {
                    before > 0 -> count[ceil(before).toInt().coerceIn(1, 4) - 1].let { drawWord(it, middle.x, middle.y) }
                    on -> bar(Tomo.Ink, middle.x - r, middle.y - r, 2 * r, 2 * r, r * .45f)
                    else -> drawCircle(Tomo.Ink, r * 1.15f, middle)
                }
            }
        })
    }
    Column(Modifier.weight(1f)) {
        val (first, second) = when {
            on -> "Recording" to "Loops exactly as you play it"
            groove.fresh == page.part -> "Your take is looping" to "Tap to play more on top"
            has -> "Play more on top" to "What is there stays"
            else -> "Tap, then play" to "Loops exactly as you play it"
        }
        Line(first, if (narrow) 17.sp else 20.sp, 800, Modifier.semantics { heading() })
        Line(
            when {
                fm1Ch == null || (folded && (on || groove.fresh == page.part)) -> second
                folded -> "Pads, or FM-1 Track $fm1Ch" // one short line, or it gets too small to read
                else -> "$second. Play the pads or Track $fm1Ch on the FM-1."
            },
            if (narrow) 13.sp else 15.sp, 500, color = Tomo.QuietText,
        )
    }
    if (has || on) UndoButton(page, if (narrow) "Undo" else "Undo take", Modifier.width(if (narrow) 94.dp else 128.dp))
}

private val FEELS = listOf(Feel.AS_PLAYED to "As I played it", Feel.A_LITTLE_TIGHTER to "A little tighter", Feel.TIGHT to "Tight", Feel.SWUNG to "Swung")

/** Under a take that he played: pick by ear how it is heard. */
@Composable
private fun Feels(page: TapePage, modifier: Modifier, narrow: Boolean = false) {
    val take = page.groove.of(page.part).book.now.takes.lastOrNull() ?: return
    if (take.tapped || page.groove.recording) return
    Column(modifier) {
        Line("Pick by ear. Your own timing is always kept.", 15.sp, 700, Modifier.padding(start = 4.dp, bottom = 4.dp))
        if (narrow) {
            // Two and two, so that the words stay big enough to read.
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                for (two in FEELS.chunked(2)) Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for ((feel, word) in two) SoftButton(word, { page.parts.setFeel(feel) }, Modifier.weight(1f).height(48.dp), on = feel == take.feel, textSize = 15.sp)
                }
            }
            return@Column
        }
        Choices(FEELS.map { (_, word) -> Choice(word) }, FEELS.indexOfFirst { it.first == take.feel }, { page.parts.setFeel(FEELS[it].first) }, Modifier.fillMaxWidth(), textSize = 15.sp)
    }
}

/** Beside Play live on the open screen: what plays along, and the sound under his fingers. */
@Composable
fun LiveSide(page: TapePage, modifier: Modifier = Modifier) = Column(modifier, Arrangement.spacedBy(12.dp)) {
    WaysRow(page, Modifier.fillMaxWidth())
    Line("Playing along", 20.sp, 800, Modifier.padding(top = 6.dp).semantics { heading() })
    for (part in GroovePart.entries) if (part != page.part) {
        PartPad(part, page.groove, page.tape, page.ui.fm1Ready, page.time, { page.parts.tapPart(part) }, null, Modifier.weight(1f).fillMaxWidth(), behind = Tomo.Panel, wordSize = 15.sp)
    }
    KeyButton(page, Modifier.fillMaxWidth())
    if (page.groove.isOnFm1(page.part)) {
        val ch = page.groove.fm1Channels[page.part]
        com.emilioeh.tomo.ui.Quiet("Played by the FM-1, Track $ch")
    } else {
        SoundButton(page)
    }
    Loudness(page)
}
