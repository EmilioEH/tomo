package com.emilioeh.tomo.play

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.emilioeh.tomo.audio.tape.LoopState
import com.emilioeh.tomo.contracts.Feel
import com.emilioeh.tomo.contracts.GroovePart
import com.emilioeh.tomo.groove.Lane
import com.emilioeh.tomo.groove.NoteStrip
import com.emilioeh.tomo.groove.PadLights
import com.emilioeh.tomo.groove.StringLights
import com.emilioeh.tomo.groove.color
import com.emilioeh.tomo.groove.padsOf
import com.emilioeh.tomo.groove.shown
import com.emilioeh.tomo.groove.string
import com.emilioeh.tomo.groove.stringCount
import com.emilioeh.tomo.tape.TapePage
import com.emilioeh.tomo.ui.Layout
import com.emilioeh.tomo.ui.parts.Choice
import com.emilioeh.tomo.ui.parts.Choices
import com.emilioeh.tomo.ui.parts.Harp
import com.emilioeh.tomo.ui.parts.PART_HARP
import com.emilioeh.tomo.ui.parts.PadLook
import com.emilioeh.tomo.ui.parts.PebbleGrid
import com.emilioeh.tomo.ui.parts.SoftButton
import com.emilioeh.tomo.ui.theme.Glyph
import com.emilioeh.tomo.ui.theme.Line
import com.emilioeh.tomo.ui.theme.Side
import com.emilioeh.tomo.ui.theme.Tomo
import com.emilioeh.tomo.ui.theme.mix

val FEELS = listOf(Feel.AS_PLAYED to "As I played it", Feel.A_LITTLE_TIGHTER to "A bit tighter", Feel.TIGHT to "Tight", Feel.SWUNG to "Swung")

private val Feel.short get() = when (this) { Feel.AS_PLAYED -> "Mine"; Feel.A_LITTLE_TIGHTER -> "Closer"; Feel.TIGHT -> "Tight"; Feel.SWUNG -> "Swung" }

/** Its last take was played by hand, so its timing can be picked by ear. */
private val TapePage.playedTake get() = groove.of(part).book.now.takes.lastOrNull()?.takeIf { !it.tapped && !holdsSound && !recording }

/** What the part sounds like, or who plays it. */
fun TapePage.soundWord(): String = if (groove.isOnFm1(part)) "Played by the FM-1" else if (part == GroovePart.DRUMS) "Tomo's drums" else groove.of(part).sound.title

/** What Play shows: the pads, all four parts, or the pads of an FM-1 whose parts cannot be told apart. */
enum class PlayView { FM1, FREE, ARRANGE }

/** Free or Arrange, and the FM-1's own pads where it has some. */
@Composable
fun ViewSwitch(page: TapePage, view: PlayView, own: Boolean, wide: Boolean, onView: (PlayView) -> Unit, modifier: Modifier = Modifier) {
    val views = listOfNotNull(PlayView.FM1.takeIf { own }, PlayView.FREE, PlayView.ARRANGE.takeIf { !wide })
    val names = views.map { Choice(when (it) { PlayView.FM1 -> "FM-1"; PlayView.FREE -> "Free"; PlayView.ARRANGE -> "Arrange" }, spoken = when (it) { PlayView.FM1 -> "The FM-1's own pads"; PlayView.FREE -> "Free: play"; PlayView.ARRANGE -> "Arrange: all four parts" }) }
    Choices(names, views.indexOf(view), { onView(views[it]) }, modifier, color = if (view == PlayView.FM1) Tomo.Mint else page.part.color, tall = 48.dp, textSize = if (views.size > 2) 14.sp else 16.sp)
}

/** The chord pads can add a seventh and go on by themselves. */
@Composable
fun ChordExtras(page: TapePage, modifier: Modifier = Modifier) {
    if (page.part == GroovePart.DRUMS) return
    val groove = page.groove
    Row(modifier, Arrangement.spacedBy(6.dp)) {
        SoftButton("+7th", { page.parts.setSeventh(!groove.seventh) }, Modifier.width(64.dp).height(48.dp), on = groove.seventh, textSize = 14.sp, spoken = "Add a seventh")
        SoftButton("Hold", { page.parts.setHold(!groove.hold) }, Modifier.width(64.dp).height(48.dp), on = groove.hold, textSize = 14.sp, spoken = "Hold the chord")
    }
}

/** The part he picked, to be played: drums and his own sounds, or chords with strings under them. */
@Composable
fun PartPlay(page: TapePage, layout: Layout, onEmptySound: (slot: Int) -> Unit, modifier: Modifier = Modifier) = when (layout) {
    Layout.COVER_SIDEWAYS -> Row(modifier.fillMaxSize(), Arrangement.spacedBy(14.dp)) {
        Pads(page, 12.dp, onEmptySound, Modifier.weight(1.5f).fillMaxHeight())
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
            Strip(page, Modifier.fillMaxWidth())
            TimingRow(page, Modifier, narrow = true)
        }
    }
    else -> Column(modifier.fillMaxSize().padding(horizontal = 4.dp)) {
        // Tomo reaches down beside it on the open screen.
        Strip(page, Modifier.fillMaxWidth().padding(start = if (layout == Layout.UNFOLDED) 24.dp else 0.dp))
        Pads(page, if (layout == Layout.UNFOLDED) 16.dp else 12.dp, onEmptySound, Modifier.weight(1f).padding(top = 8.dp))
        TimingRow(page, Modifier.padding(top = 6.dp))
    }
}

/** What is in the part, to see and to drag like tape. An empty one can start from something that is already good. */
@Composable
private fun Strip(page: TapePage, modifier: Modifier) {
    val empty = !page.has(page.part) && !page.recording
    // With nothing of its own yet, it is good to see what the others play.
    val others = page.part != GroovePart.DRUMS && page.groove.marks && GroovePart.entries.any { it != GroovePart.DRUMS && it != page.part && page.groove.shown(it).hasNotes }
    val idea = if (page.part == GroovePart.DRUMS) "Try a beat" else "Try an idea"
    if (!empty || others) {
        Row(modifier.height(64.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            NoteStrip(page, Modifier.weight(1f).fillMaxHeight())
            if (empty) SoftButton("", page::tryIdea, Modifier.padding(top = 12.dp).width(54.dp).height(52.dp), fill = page.part.color, glyph = Glyph.IDEA, glyphSize = 22.dp, spoken = idea)
            else if (page.canUndo && !page.recording) SoftButton(
                "", page::undo, Modifier.padding(top = 12.dp).width(54.dp).height(52.dp), glyph = Glyph.UNDO, glyphSize = 20.dp,
                spoken = if (page.groove.fresh == page.part) "Undo take" else "Undo",
            )
        }
        return
    }
    val loop = page.tape.loop
    Row(
        modifier.height(64.dp).drawBehind { drawRoundRect(Tomo.Panel, Offset(0f, 6.dp.toPx()), Size(size.width, size.height - 6.dp.toPx()), CornerRadius(18.dp.toPx())) }.padding(start = 16.dp, end = 6.dp, top = 6.dp),
        Arrangement.spacedBy(10.dp), Alignment.CenterVertically,
    ) {
        Line(if (loop.state == LoopState.NO_ROOM) "No room. Erase a loop first." else "Nothing here yet", 15.sp, 600, Modifier.weight(1f), Tomo.QuietText)
        SoftButton(idea, page::tryIdea, Modifier.height(48.dp), fill = page.part.color, glyph = Glyph.IDEA, textSize = 15.sp, glyphSize = 18.dp)
    }
}

/** An idea is for listening, so the jam runs. */
fun TapePage.tryIdea() {
    parts.tryIdea()
    if (!tape.now.playing && !recording) parts.playOrPause()
}

/** Right after a take: its timing, picked by ear. */
@Composable
private fun TimingRow(page: TapePage, modifier: Modifier, narrow: Boolean = false) {
    if (page.groove.fresh != page.part) return
    val take = page.playedTake ?: return
    Choices(FEELS.map { (feel, word) -> Choice(if (narrow) feel.short else word, spoken = word) }, FEELS.indexOfFirst { it.first == take.feel }, { page.parts.setFeel(FEELS[it].first) }, modifier.fillMaxWidth(), textSize = 14.sp)
}

private fun look(i: Int, lane: Lane, part: GroovePart) = PadLook(lane.label, lane.spoken, if (i % 2 == 0) Side.LEFT else Side.RIGHT, (i + part.ordinal) * 4.3f + 1, empty = lane.sound != null && lane.label.isEmpty())

@Composable
private fun Pads(page: TapePage, gap: Dp, onEmptySound: (Int) -> Unit, modifier: Modifier) {
    val part = page.part
    val lanes = padsOf(part, page.groove.key, page.groove.seventh) { page.sound.sounds[it]?.name }
    // When the finger really came down, for whatever follows from it.
    val touched = remember { longArrayOf(0) }
    val grid: @Composable (List<Lane>, Int, Color, Modifier) -> Unit = { some, first, color, m ->
        Box(m.fillMaxWidth()) {
            PebbleGrid(
                pads = some.mapIndexed { i, lane -> look(first + i, lane, part) },
                columns = 4,
                down = page.groove.down.map { it - first }.filter { it in some.indices }.toSet(),
                color = color,
                onDown = { finger, pad -> if (some[pad].sound != null && some[pad].label.isEmpty()) onEmptySound(some[pad].sound!!) else page.parts.padDown(finger, first + pad, touched[0]) },
                onUp = { finger -> page.parts.padUp(finger, touched[0]) },
                modifier = Modifier.fillMaxSize(),
                labelSize = if (part == GroovePart.DRUMS) 25.sp else 34.sp,
                gapX = gap,
                gapY = 10.dp,
                onTime = { touched[0] = it },
            )
            PadLights(page, some, 4, if (part == GroovePart.DRUMS) 25.sp else 34.sp, Modifier.matchParentSize())
        }
    }
    Column(modifier) {
        // Another part is another set of pads, never a morph of the old one under his finger.
        key(part) {
            if (part == GroovePart.DRUMS) {
                grid(lanes.take(4), 0, part.color, Modifier.weight(1.3f))
                Line("Your sounds", 15.sp, 700, Modifier.padding(start = 6.dp, top = 4.dp, bottom = 2.dp), Tomo.Sounds)
                grid(lanes.drop(4), 4, Tomo.Sounds, Modifier.weight(1f))
            } else {
                grid(lanes, 0, part.color, Modifier.weight(1.3f))
                Strings(page, Modifier.fillMaxWidth().padding(top = 8.dp).weight(1f))
            }
        }
    }
}

/** The strings under the chords. Above the short ones he picks what lies on them: the chord, or all notes of the key. */
@Composable
private fun Strings(page: TapePage, modifier: Modifier) = Box(modifier) {
    val part = page.part
    val groove = page.groove
    val count = part.stringCount
    val string = mix(part.color, Color.White, .4f)
    val letters = if (groove.allNotes) List(count) { groove.key.nameOf(groove.key.string(part, it)) } else null
    Harp(
        List(count) { string }, Tomo.Gold,
        onPluck = { finger, i -> page.parts.strum(finger, i, page.model.phone.nanos) },
        onUp = { finger -> page.parts.stringUp(finger, page.model.phone.nanos) },
        Modifier.fillMaxSize(), PART_HARP, letters,
    )
    val chord = page.parts.stringChord().takeIf { !groove.allNotes }
    StringLights(page, List(count) { chord?.string(part, it) ?: groove.key.string(part, it) }, letters, Modifier.matchParentSize())
    Row(Modifier.align(Alignment.TopEnd), Arrangement.spacedBy(6.dp)) {
        SoftButton("", { page.parts.setMarks(!groove.marks) }, Modifier.width(50.dp).height(48.dp), on = groove.marks, glyph = Glyph.MARKS, glyphSize = 20.dp, spoken = "Show what the other parts play")
        SoftButton(
            if (groove.allNotes) "All notes" else "Chord notes", { page.parts.setAllNotes(!groove.allNotes) }, Modifier.width(118.dp).height(48.dp),
            on = groove.allNotes, textSize = 14.sp, spoken = if (groove.allNotes) "The strings have all notes of ${groove.key.spoken}. Change to the chord's" else "The strings have the chord's notes. Change to all notes",
        )
    }
}
