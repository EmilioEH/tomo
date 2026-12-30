package com.emilioeh.tomo.play

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.emilioeh.tomo.contracts.Feel
import com.emilioeh.tomo.contracts.GroovePart
import com.emilioeh.tomo.groove.Lane
import com.emilioeh.tomo.groove.NoteStrip
import com.emilioeh.tomo.groove.color
import com.emilioeh.tomo.groove.padsOf
import com.emilioeh.tomo.groove.word
import com.emilioeh.tomo.tape.TapePage
import com.emilioeh.tomo.tape.dim
import com.emilioeh.tomo.ui.Layout
import com.emilioeh.tomo.ui.parts.Choice
import com.emilioeh.tomo.ui.parts.Choices
import com.emilioeh.tomo.ui.parts.Harp
import com.emilioeh.tomo.ui.parts.PLAY_HARP
import com.emilioeh.tomo.ui.parts.PadLook
import com.emilioeh.tomo.ui.parts.PebbleGrid
import com.emilioeh.tomo.ui.parts.SoftButton
import com.emilioeh.tomo.ui.theme.Glyph
import com.emilioeh.tomo.ui.theme.Line
import com.emilioeh.tomo.ui.theme.Side
import com.emilioeh.tomo.ui.theme.Tomo
import com.emilioeh.tomo.ui.theme.mix

val FEELS = listOf(Feel.AS_PLAYED to "As I played it", Feel.A_LITTLE_TIGHTER to "A little tighter", Feel.TIGHT to "Tight", Feel.SWUNG to "Swung")

/** Its last take was played by hand, so its timing can be picked by ear. */
private val TapePage.playedTake get() = groove.of(part).book.now.takes.lastOrNull()?.takeIf { !it.tapped && !holdsSound && !recording }

/** What the part sounds like, or who plays it. */
fun TapePage.soundWord(): String = if (groove.isOnFm1(part)) "Played by the FM-1" else if (part == GroovePart.DRUMS) "Tomo's drums" else groove.of(part).sound.title

private fun TapePage.hint(): String = when {
    recording -> "It loops just as you play it"
    holdsSound -> "This part is a recording"
    part == GroovePart.DRUMS && !has(part) -> "Tap pads, or start from a beat"
    part == GroovePart.DRUMS -> "Every tap lands where you play it"
    else -> soundWord()
}

/** Which part it is, beside Tomo. The chords also have their seventh and their Hold here. */
@Composable
fun PlayHead(page: TapePage, modifier: Modifier = Modifier) = Row(modifier.height(50.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
    Line(page.part.word, 25.sp, 800, Modifier.semantics { heading() })
    Line(page.hint(), 15.sp, 500, Modifier.weight(1f).padding(start = 4.dp), Tomo.QuietText)
    if (page.part == GroovePart.RHYTHM) {
        val groove = page.groove
        SoftButton("+7th", { page.parts.setSeventh(!groove.seventh) }, Modifier.width(68.dp).height(48.dp), on = groove.seventh, textSize = 15.sp, spoken = "Add a seventh")
        SoftButton("Hold", { page.parts.setHold(!groove.hold) }, Modifier.width(68.dp).height(48.dp), on = groove.hold, textSize = 15.sp, spoken = "Hold the chord")
    }
}

/** The pads of the part he picked: drums and his own sounds, notes, or chords with strings. */
@Composable
fun PartPlay(page: TapePage, layout: Layout, onEmptySound: (slot: Int) -> Unit, modifier: Modifier = Modifier) {
    val strip: @Composable (Modifier) -> Unit = { m -> NoteStrip(page, m) }
    when (layout) {
        Layout.UNFOLDED -> Column(modifier.fillMaxSize().padding(horizontal = 6.dp)) {
            strip(Modifier.fillMaxWidth().padding(start = 30.dp, top = 2.dp).height(66.dp))
            Pads(page, 20.dp, onEmptySound, Modifier.weight(1f).padding(top = 8.dp))
        }
        Layout.COVER -> Column(modifier.fillMaxSize().padding(horizontal = 4.dp)) {
            strip(Modifier.fillMaxWidth().height(64.dp))
            Pads(page, 12.dp, onEmptySound, Modifier.weight(1f).padding(top = 6.dp))
            if (page.groove.fresh == page.part) TakeRow(page, Modifier.padding(top = 4.dp))
            else if (!page.has(page.part) && !page.recording) IdeaButton(page, Modifier.fillMaxWidth().padding(top = 6.dp).height(64.dp))
        }
        Layout.COVER_SIDEWAYS -> Row(modifier.fillMaxSize(), Arrangement.spacedBy(14.dp)) {
            Pads(page, 12.dp, onEmptySound, Modifier.weight(1.5f).fillMaxHeight())
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
                strip(Modifier.fillMaxWidth().height(64.dp))
                PlayTools(page, {})
            }
        }
    }
}

private fun look(i: Int, lane: Lane, part: GroovePart) = PadLook(lane.label, lane.spoken, if (i % 2 == 0) Side.LEFT else Side.RIGHT, (i + part.ordinal) * 4.3f + 1, empty = lane.sound != null && lane.label.isEmpty())

@Composable
private fun Pads(page: TapePage, gap: Dp, onEmptySound: (Int) -> Unit, modifier: Modifier) {
    val part = page.part
    val lanes = padsOf(part, page.groove.key, page.groove.seventh) { page.sound.sounds[it]?.name }
    // When the finger really came down, for whatever follows from it.
    val touched = remember { longArrayOf(0) }
    val grid: @Composable (List<Lane>, Int, Int, androidx.compose.ui.graphics.Color, Modifier) -> Unit = { some, first, columns, color, m ->
        PebbleGrid(
            pads = some.mapIndexed { i, lane -> look(first + i, lane, part) },
            columns = columns,
            down = page.groove.down.map { it - first }.filter { it in some.indices }.toSet(),
            color = color,
            onDown = { finger, pad -> if (some[pad].sound != null && some[pad].label.isEmpty()) onEmptySound(some[pad].sound!!) else page.parts.padDown(finger, first + pad, touched[0]) },
            onUp = { finger -> page.parts.padUp(finger, touched[0]) },
            modifier = m.fillMaxWidth(),
            labelSize = if (part == GroovePart.DRUMS) 25.sp else 36.sp,
            gapX = gap,
            gapY = 10.dp,
            onTime = { touched[0] = it },
        )
    }
    Column(modifier) {
        // Another part is another set of pads, never a morph of the old one under his finger.
        key(part) {
            when (part) {
                GroovePart.DRUMS -> {
                    grid(lanes.take(4), 0, 4, part.color, Modifier.weight(1.45f))
                    Line("Your sounds", 15.sp, 700, Modifier.padding(start = 6.dp, top = 4.dp, bottom = 2.dp), Tomo.Sounds)
                    grid(lanes.drop(4), 4, 4, Tomo.Sounds, Modifier.weight(1f))
                }
                GroovePart.RHYTHM -> {
                    grid(lanes, 0, 4, part.color, Modifier.weight(1.3f))
                    val string = mix(part.color, androidx.compose.ui.graphics.Color.White, .4f)
                    Harp(List(16) { string }, Tomo.Gold, { _, i -> page.parts.strum(i, page.model.phone.nanos) }, {}, Modifier.fillMaxWidth().padding(top = 8.dp).weight(1f), PLAY_HARP)
                }
                else -> grid(lanes, 0, 4, part.color, Modifier.weight(1f))
            }
        }
    }
}

/** An empty part can start from something that is already good. */
@Composable
private fun IdeaButton(page: TapePage, modifier: Modifier) =
    SoftButton(if (page.part == GroovePart.DRUMS) "Try a beat" else "Try an idea", { page.parts.tryIdea(); page.startIfStill() }, modifier, fill = page.part.color, glyph = Glyph.IDEA, textSize = 19.sp, glyphSize = 23.dp)

/** An idea is for listening, so the jam runs. */
fun TapePage.startIfStill() { if (!tape.now.playing && !recording) parts.playOrPause() }

/** Folded, right after a take: keep it, take it back, or pick another timing for it. */
@Composable
private fun TakeRow(page: TapePage, modifier: Modifier) = Column(modifier, Arrangement.spacedBy(4.dp)) {
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(start = 4.dp)) {
            Line("Your take is looping", 19.sp, 800)
            Line("Record again to play on top", 14.sp, 500, color = Tomo.QuietText)
        }
        UndoButton(page, Modifier.width(134.dp))
    }
    val take = page.playedTake ?: return@Column
    Choices(FEELS.map { Choice(it.second) }, FEELS.indexOfFirst { it.first == take.feel }, { page.parts.setFeel(FEELS[it].first) }, Modifier.fillMaxWidth(), textSize = 14.sp)
}

@Composable
fun UndoButton(page: TapePage, modifier: Modifier, word: String = "Undo take") =
    SoftButton(word, page::undo, modifier.height(52.dp).dim(!page.canUndo), glyph = Glyph.UNDO, textSize = 16.sp, glyphSize = 17.dp)

/** Beside the pads on the open screen. */
@Composable
fun PlayTools(page: TapePage, onSound: (() -> Unit)?, modifier: Modifier = Modifier) = Column(modifier, Arrangement.spacedBy(10.dp)) {
    val part = page.part
    val has = page.has(part)
    Column {
        Line(if (page.recording) "Recording" else if (page.groove.fresh == part) "Your take is looping" else if (has) "${part.word} is ${if (page.tape.now.isQuiet(part.ordinal)) "muted" else if (page.tape.now.playing) "looping" else "ready"}" else "Nothing here yet", 21.sp, 800, Modifier.semantics { heading() })
        Line(if (page.recording) "It loops just as you play it" else if (has) "Record to play on top" else "Record, then play", 15.sp, 500, color = Tomo.QuietText)
    }
    UndoButton(page, Modifier.fillMaxWidth())
    if (!page.holdsSound) SoftButton(if (part == GroovePart.DRUMS) "Try a beat" else "Try an idea", { page.parts.tryIdea(); page.startIfStill() }, Modifier.fillMaxWidth(), glyph = Glyph.IDEA)
    val take = page.playedTake
    if (take != null) Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Line("Timing, picked by ear", 16.sp, 700, Modifier.padding(top = 6.dp), Tomo.QuietText)
        for ((feel, word) in FEELS) SoftButton(word, { page.parts.setFeel(feel) }, Modifier.fillMaxWidth().height(48.dp), on = feel == take.feel, textSize = 16.sp)
    }
    if (onSound == null) return@Column
    Spacer(Modifier.height(4.dp))
    Line("Sounds like", 16.sp, 700, color = Tomo.QuietText)
    SoftButton(page.soundWord(), onSound, Modifier.fillMaxWidth(), fill = if (page.groove.isOnFm1(part)) Tomo.Mint else part.color, textSize = 17.sp, spoken = "${part.word} sounds like ${page.soundWord()}. Change")
}
