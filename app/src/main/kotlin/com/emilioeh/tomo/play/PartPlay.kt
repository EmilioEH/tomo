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
import androidx.compose.material3.Text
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
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.emilioeh.tomo.Sheet
import com.emilioeh.tomo.audio.groove.octavesOf
import com.emilioeh.tomo.audio.tape.LoopState
import com.emilioeh.tomo.contracts.Feel
import com.emilioeh.tomo.contracts.GroovePart
import com.emilioeh.tomo.groove.Lane
import com.emilioeh.tomo.groove.NoteStrip
import com.emilioeh.tomo.groove.PadLights
import com.emilioeh.tomo.groove.StringLights
import com.emilioeh.tomo.groove.color
import com.emilioeh.tomo.groove.lines
import com.emilioeh.tomo.groove.padsOf
import com.emilioeh.tomo.groove.string
import com.emilioeh.tomo.groove.stringCount
import com.emilioeh.tomo.groove.word
import com.emilioeh.tomo.recording
import com.emilioeh.tomo.tape.TapePage
import com.emilioeh.tomo.tape.dim
import com.emilioeh.tomo.ui.COVER_SIDEWAYS
import com.emilioeh.tomo.ui.Layout
import com.emilioeh.tomo.ui.Page
import com.emilioeh.tomo.ui.parts.Choice
import com.emilioeh.tomo.ui.parts.Choices
import com.emilioeh.tomo.ui.parts.Harp
import com.emilioeh.tomo.ui.parts.PART_HARP
import com.emilioeh.tomo.ui.parts.PadLook
import com.emilioeh.tomo.ui.parts.PebbleGrid
import com.emilioeh.tomo.ui.parts.Pressable
import com.emilioeh.tomo.ui.parts.SoftButton
import com.emilioeh.tomo.ui.parts.fingers
import com.emilioeh.tomo.ui.theme.Glyph
import com.emilioeh.tomo.ui.theme.GlyphIcon
import com.emilioeh.tomo.ui.theme.Line
import com.emilioeh.tomo.ui.theme.LocalSizes
import com.emilioeh.tomo.ui.theme.Side
import com.emilioeh.tomo.ui.theme.Tomo
import com.emilioeh.tomo.ui.theme.fitsHeight
import com.emilioeh.tomo.ui.theme.glyph
import com.emilioeh.tomo.ui.theme.lozenge
import com.emilioeh.tomo.ui.theme.mix
import kotlin.math.abs
import kotlinx.coroutines.flow.map

/** How the timing of a take can be heard, as he picks it by ear. */
val FEELS = listOf(Feel.AS_PLAYED to "As I played it", Feel.A_LITTLE_TIGHTER to "A bit tighter", Feel.TIGHT to "Tight", Feel.SWUNG to "Swung")

private val Feel.short get() = when (this) { Feel.AS_PLAYED -> "Mine"; Feel.A_LITTLE_TIGHTER -> "Closer"; Feel.TIGHT -> "Tight"; Feel.SWUNG -> "Swung" }

/** Its last take was played by hand, so its timing can be picked by ear. */
val TapePage.playedTake get() = groove.of(part).book.now.takes.lastOrNull()?.takeIf { !it.tapped && !holdsSound && !recording }

/** What the part sounds like, or who plays it. */
fun TapePage.soundWord(): String = if (groove.isOnFm1(part)) "Played by the FM-1" else groove.of(part).sound.title

/** What Play shows: the pads, all tracks, or the pads of an FM-1 whose parts cannot be told apart. */
enum class PlayView { FM1, FREE, ARRANGE }

/** Free or Arrange, and the FM-1's own pads where it has some. */
@Composable
fun ViewSwitch(page: TapePage, view: PlayView, own: Boolean, wide: Boolean, onView: (PlayView) -> Unit, modifier: Modifier = Modifier) {
    val views = listOfNotNull(PlayView.FM1.takeIf { own }, PlayView.FREE, PlayView.ARRANGE.takeIf { !wide })
    val names = views.map { Choice(when (it) { PlayView.FM1 -> "FM-1"; PlayView.FREE -> "Free"; PlayView.ARRANGE -> "Arrange" }, spoken = when (it) { PlayView.FM1 -> "The FM-1's own pads"; PlayView.FREE -> "Free: play"; PlayView.ARRANGE -> "Arrange: all tracks" }) }
    Choices(names, views.indexOf(view), { onView(views[it]) }, modifier, color = if (view == PlayView.FM1) Tomo.Mint else page.color, tall = 48.dp, textSize = 14.sp)
}

/** Chords, or the whole space for a melody. For his own sounds: their pads, or one of them as a tune. */
@Composable
fun NotesSwitch(page: TapePage, modifier: Modifier = Modifier) {
    val first = if (page.kind == GroovePart.SAMPLES) "Pads" else "Chords"
    Choices(
        listOf(Choice(first, spoken = if (page.kind == GroovePart.SAMPLES) "All your sounds on pads" else "Chords to strum"), Choice("Notes", spoken = if (page.kind == GroovePart.SAMPLES) "One sound as a tune" else "Single notes for a melody")),
        if (page.groove.showsNotes(page.part)) 1 else 0, { page.parts.setAllNotes(it == 1) }, modifier, color = Tomo.Chosen, tall = 48.dp, textSize = 14.sp,
    )
}

/** The same in one button, that says which of the two comes next. */
@Composable
fun NotesButton(page: TapePage, modifier: Modifier) {
    val samples = page.kind == GroovePart.SAMPLES
    val notes = page.groove.showsNotes(page.part)
    SoftButton(
        if (!notes) "Notes" else if (samples) "Pads" else "Chords", { page.parts.setAllNotes(!notes) }, modifier, textSize = 14.sp,
        spoken = if (!notes) (if (samples) "One sound as a tune" else "Single notes for a melody") else if (samples) "All your sounds on pads" else "Chords to strum",
    )
}

/** The part he picked, to be played: drums, his own sounds, chords with strings under them, or only strings. Nothing here moves while he plays. */
@Composable
fun PartPlay(page: TapePage, layout: Layout, onEmptySound: (slot: Int) -> Unit, modifier: Modifier = Modifier) = when (layout) {
    Layout.COVER_SIDEWAYS -> Column(modifier.fillMaxSize()) {
        Strip(page, Modifier.fillMaxWidth().padding(start = 16.dp), tall = 54.dp, octave = true)
        Surface(page, 12.dp, onEmptySound, Modifier.weight(1f).padding(top = 4.dp), layout)
    }
    else -> Column(modifier.fillMaxSize().padding(horizontal = 4.dp)) {
        // Tomo reaches down beside it on the open screen. Folded, it is beside Tomo already.
        if (layout == Layout.UNFOLDED) Strip(page, Modifier.fillMaxWidth().padding(start = 24.dp))
        Surface(page, if (layout == Layout.UNFOLDED) 16.dp else 12.dp, onEmptySound, Modifier.weight(1f).padding(top = if (layout == Layout.UNFOLDED) 8.dp else 0.dp), layout)
    }
}

/** What is in the part, to see and to drag like tape. An empty one can start from something that is already good. */
@Composable
fun Strip(page: TapePage, modifier: Modifier, tall: Dp = 64.dp, /** For where the strings have no room for it. */ octave: Boolean = false) {
    val groove = page.groove
    val empty = !page.has(page.part) && !page.recording
    // With nothing of its own yet, it is good to see what the others play.
    val others = groove.marks && groove.lines(page.part).any { it.part != page.part && it.sounds.isNotEmpty() }
    val ideas = page.parts.hasIdeas
    val idea = if (page.kind == GroovePart.DRUMS || page.kind == GroovePart.SAMPLES) "Try a beat" else "Try an idea"
    // The strip leaves a little room on top for the hand of the tape.
    val button = if (tall < 60.dp) Modifier.height(48.dp) else Modifier.padding(top = 12.dp).height(minOf(52.dp, tall - 2.dp))
    val small = LocalSizes.current.air > 0.dp
    if (!empty || others) {
        Row(modifier.height(tall), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
            NoteStrip(page, Modifier.weight(1f).fillMaxHeight())
            if (empty && ideas) SoftButton("", page::tryIdea, button.width(54.dp), fill = page.color, glyph = Glyph.IDEA, glyphSize = 22.dp, spoken = idea)
            if (octave) OctaveKeys(page, Modifier.height(48.dp))
            page.playedTake?.let { TimingButton(page, it.feel, button.width(if (small) 62.dp else 68.dp)) }
            if (!empty && page.canUndo && !page.recording) SoftButton(
                "", page::undo, button.width(if (small) 48.dp else 54.dp), glyph = Glyph.UNDO, glyphSize = 20.dp,
                spoken = if (groove.fresh == page.part) "Undo take" else "Undo",
            )
        }
        return
    }
    val loop = page.tape.loop
    Row(
        modifier.height(tall).drawBehind { drawRoundRect(Tomo.Panel, Offset(0f, 6.dp.toPx()), Size(size.width, size.height - 6.dp.toPx()), CornerRadius(18.dp.toPx())) }.padding(start = 16.dp, end = 6.dp, top = if (small) 0.dp else 6.dp),
        Arrangement.spacedBy(10.dp), Alignment.CenterVertically,
    ) {
        Line(if (loop.state == LoopState.NO_ROOM) "No room. Erase a loop first." else "Nothing here yet", 15.sp, 600, Modifier.weight(1f), Tomo.QuietText)
        if (octave) OctaveKeys(page, Modifier.height(48.dp))
        if (ideas) SoftButton(idea, page::tryIdea, Modifier.height(48.dp), fill = page.color, glyph = Glyph.IDEA, textSize = 15.sp, glyphSize = 18.dp)
    }
}

/** An idea is for listening, so the jam runs. */
fun TapePage.tryIdea() {
    parts.tryIdea()
    if (!tape.now.playing && !recording) parts.playOrPause()
}

/** How his last take sits on the beat now. A tap shows all the ways to hear it, and the swing. */
@Composable
private fun TimingButton(page: TapePage, feel: Feel, modifier: Modifier) =
    SoftButton(feel.short, { page.model.open(Sheet.TIMING) }, modifier, on = feel != Feel.AS_PLAYED, textSize = 14.sp, spoken = "Timing: ${FEELS.first { it.first == feel }.second}. Change")

private fun look(i: Int, lane: Lane, part: GroovePart) = PadLook(lane.label, lane.spoken, if (i % 2 == 0) Side.LEFT else Side.RIGHT, (i + part.ordinal) * 4.3f + 1, empty = lane.sound != null && lane.label.isEmpty())

@Composable
private fun Surface(page: TapePage, gap: Dp, onEmptySound: (Int) -> Unit, modifier: Modifier, layout: Layout) {
    val part = page.part
    val kind = page.kind
    val lanes = padsOf(kind, page.groove.key, page.groove.flavor, page.groove.drumPads(part)) { page.sound.sounds[it]?.name }
    // When the finger really came down, for whatever follows from it.
    val touched = remember { longArrayOf(0) }
    val chordNow = rememberChordNow(page)
    val progression = page.groove.progression
    val grid: @Composable (List<Lane>, Int, Color, TextUnit, Int, Modifier) -> Unit = { some, first, color, words, columns, m ->
        Box(m.fillMaxWidth()) {
            PebbleGrid(
                pads = some.mapIndexed { i, lane -> look(first + i, lane, part) },
                columns = columns,
                down = page.groove.down.map { it - first }.filter { it in some.indices }.toSet(),
                color = color,
                onDown = { finger, pad ->
                    val lane = some[pad]
                    if (lane.sound != null && lane.label.isEmpty()) onEmptySound(lane.sound) else {
                        // The sound he tapped last is the one that plays a tune.
                        if (lane.sound != null && kind == GroovePart.SAMPLES) page.model.sound.choose(lane.sound)
                        page.parts.padDown(finger, first + pad, touched[0])
                    }
                },
                onUp = { finger -> page.parts.padUp(finger, touched[0]) },
                modifier = Modifier.fillMaxSize(),
                labelSize = words,
                gapX = gap,
                gapY = 10.dp,
                onTime = { touched[0] = it },
                guide = { if (kind == GroovePart.DRUMS || kind == GroovePart.SAMPLES) null else chordNow.value.takeIf { it >= 0 }?.let { at -> progression[at] to progression[(at + 1) % progression.size] } },
            )
            PadLights(page, some, columns, words, Modifier.matchParentSize())
        }
    }
    val open = layout == Layout.UNFOLDED
    val low = layout == Layout.COVER_SIDEWAYS
    val notes = page.groove.showsNotes(part)
    // Another part is another set of pads, never a morph of the old one under his finger.
    key(part, notes) {
        when {
            // The open screen has room for both, so there only what lies on the strings changes.
            notes && !open -> Column(modifier) {
                if (kind == GroovePart.SAMPLES) TuneOf(page)
                Strings(page, Modifier.fillMaxWidth().weight(1f), octave = !low)
            }
            kind == GroovePart.DRUMS -> if (low) Row(modifier, Arrangement.spacedBy(14.dp)) {
                grid(lanes.take(4), 0, page.color, 22.sp, 4, Modifier.weight(1.3f).fillMaxHeight())
                grid(lanes.drop(4), 4, Tomo.Sounds, 17.sp, 4, Modifier.weight(1f).fillMaxHeight())
            } else Column(modifier) {
                grid(lanes.take(4), 0, page.color, 25.sp, if (open) 4 else 2, Modifier.weight(if (open) 1.3f else 2f))
                Line("Your sounds", 15.sp, 700, Modifier.padding(start = 6.dp, top = 4.dp, bottom = 2.dp), Tomo.Sounds)
                grid(lanes.drop(4), 4, Tomo.Sounds, 17.sp, 4, Modifier.weight(1f))
            }
            kind == GroovePart.SAMPLES -> if (low) Row(modifier, Arrangement.spacedBy(10.dp)) {
                grid(lanes, 0, page.color, 15.sp, 8, Modifier.weight(1f).fillMaxHeight())
                ToSounds(page, Modifier.width(112.dp).height(60.dp).align(Alignment.CenterVertically), narrow = true)
            } else Column(modifier) {
                grid(lanes, 0, page.color, 17.sp, 4, Modifier.weight(1.5f))
                if (open) {
                    TuneOf(page)
                    Strings(page, Modifier.fillMaxWidth().weight(1f))
                } else ToSounds(page, Modifier.fillMaxWidth().padding(top = 8.dp).height(52.dp))
            }
            low -> Row(modifier, Arrangement.spacedBy(14.dp)) {
                grid(lanes, 0, page.color, 28.sp, 4, Modifier.weight(1.2f).fillMaxHeight())
                Strings(page, Modifier.weight(1f).fillMaxHeight(), octave = false)
            }
            else -> Column(modifier) {
                grid(lanes, 0, page.color, 34.sp, 4, Modifier.weight(1.3f))
                Strings(page, Modifier.fillMaxWidth().padding(top = 8.dp).weight(1f))
            }
        }
    }
}

/** The way to the page where sounds are recorded and changed. It is there before he has any. */
@Composable
fun ToSounds(page: TapePage, modifier: Modifier, narrow: Boolean = false) = SoftButton(
    if (narrow) "Sounds" else if (page.sound.sounds.any { it != null }) "Record, split and change sounds" else "Record your first sound", { page.model.openPage(Page.SOUND) }, modifier,
    glyph = Glyph.MIC, textSize = 15.sp, glyphSize = 17.dp, spoken = "Open your sounds",
)

/** Which of his sounds the strings play. */
@Composable
private fun TuneOf(page: TapePage) = Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
    val sounds = page.sound.sounds
    val now = sounds[page.sound.chosen]
    Column(Modifier.weight(1f).padding(start = 6.dp)) {
        Line(now?.name ?: "No sound here", 17.sp, 800, color = page.color)
        Line(if (now == null) "Pick one of your pads first" else if (now.note == null) "It has no clear note, so it plays as recorded" else "As a tune", 14.sp, 500, color = Tomo.QuietText)
    }
    val there = sounds.indices.filter { sounds[it] != null }
    if (there.size > 1 || now == null && there.isNotEmpty()) SoftButton("Next sound", { page.model.sound.choose(there.firstOrNull { it > page.sound.chosen } ?: there.first()) }, Modifier.height(48.dp), textSize = 14.sp)
}

/** The strings: the chord's notes under the pads, or all notes of the key. */
@Composable
private fun Strings(page: TapePage, modifier: Modifier, octave: Boolean = true) {
    val groove = page.groove
    val kind = page.kind
    val all = groove.hasAllNotes(page.part)
    val count = if (all) MELODY_STRINGS else kind.stringCount
    val string = mix(page.color, Color.White, .4f)
    val letters = if (all) List(count) { groove.key.nameOf(groove.key.string(kind, it)) } else null
    Column(modifier) {
        // Between the pads and the strings, so that one hand holds a flavor while the other plays.
        if (!all) Flavors(page, octave, Modifier.fillMaxWidth().padding(bottom = 6.dp))
        else if (octave && page.hasOctaves) Row(Modifier.fillMaxWidth().padding(bottom = 6.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            Line("All notes of ${groove.key.name}", 15.sp, 500, Modifier.weight(1f).padding(start = 6.dp), Tomo.QuietText)
            OctaveKeys(page, Modifier.height(48.dp))
        }
        Box(Modifier.weight(1f)) {
            Harp(
                List(count) { string }, Tomo.Gold,
                onPluck = { finger, i -> page.parts.strum(finger, i, page.model.phone.nanos) },
                onUp = { finger -> page.parts.stringUp(finger, page.model.phone.nanos) },
                Modifier.fillMaxSize(), PART_HARP, letters,
            )
            val chord = page.parts.stringChord().takeIf { !all }
            StringLights(page, List(count) { chord?.string(kind, it) ?: groove.key.string(kind, it) }, letters, Modifier.matchParentSize())
        }
    }
}

/** What a second button adds to a chord: for as long as he holds it, or from tap to tap. [Hold] keeps the chord itself. */
@Composable
private fun Flavors(page: TapePage, octave: Boolean, modifier: Modifier) = Row(modifier.height(48.dp), Arrangement.spacedBy(4.dp)) {
    val groove = page.groove
    for (flavor in Flavor.entries) FlavorButton(flavor, groove.flavor == flavor, { page.parts.flavorDown(flavor, it) }, { page.parts.flavorUp(flavor, it) }, Modifier.weight(1f).fillMaxHeight())
    SoftButton("Hold", { page.parts.setHold(!groove.hold) }, Modifier.weight(1.25f).fillMaxHeight(), on = groove.hold, textSize = 14.sp, spoken = "Hold the chord")
    if (octave) OctaveKeys(page, Modifier.fillMaxHeight())
}

/** A recording keeps the pitch it has, and so do his sounds and the drums. */
private val TapePage.hasOctaves get() = !holdsSound && octavesOf(kind) != 0..0

/** The whole track lower or higher: these pads and strings, and what is in it. */
@Composable
private fun OctaveKeys(page: TapePage, modifier: Modifier) {
    if (!page.hasOctaves) return
    val now = page.groove.of(page.part).octave
    val can = octavesOf(page.kind)
    val air = LocalSizes.current.air
    val state = if (now == 0) "Its own octave" else "${abs(now)} ${if (abs(now) == 1) "octave" else "octaves"} ${if (now > 0) "up" else "down"}"
    Row(modifier.width(OCTAVE_WIDE).drawBehind { drawPath(lozenge(0f, air.toPx(), size.width, size.height - 2 * air.toPx()), Tomo.Control) }, verticalAlignment = Alignment.CenterVertically) {
        val key = Modifier.width(48.dp).fillMaxHeight()
        Pressable({ if (now > can.first) page.parts.setOctave(now - 1) }, key.dim(now == can.first), spoken = "One octave down", state = state) { GlyphIcon(Glyph.MINUS, 15.dp, Tomo.Text, Tomo.Control) }
        Column(Modifier.weight(1f).fitsHeight(air + 2.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Line("Octave", 12.sp, 600, color = Tomo.QuietText)
            Line(if (now > 0) "+$now" else "$now", 15.sp, 800, color = if (now == 0) Tomo.Text else page.color)
        }
        Pressable({ if (now < can.last) page.parts.setOctave(now + 1) }, key.dim(now == can.last), spoken = "One octave up", state = state) { GlyphIcon(Glyph.PLUS, 15.dp, Tomo.Text, Tomo.Control) }
    }
}

private val OCTAVE_WIDE = 138.dp

@Composable
private fun FlavorButton(flavor: Flavor, on: Boolean, onDown: (Long) -> Unit, onUp: (Long) -> Unit, modifier: Modifier) {
    val at = remember { longArrayOf(0) }
    val fingers = remember { mutableSetOf<Long>() }
    val air = LocalSizes.current.air
    Box(
        modifier
            .fingers({ at[0] = it }, { finger, _, _ -> if (fingers.add(finger) && fingers.size == 1) onDown(at[0]) }, { finger -> if (fingers.remove(finger) && fingers.isEmpty()) onUp(at[0]) })
            .drawBehind { drawPath(lozenge(0f, air.toPx(), size.width, size.height - 2 * air.toPx()), if (on) Tomo.Chosen else Tomo.Control) }
            .semantics(mergeDescendants = true) {
                role = Role.Button
                contentDescription = flavor.spoken
                stateDescription = if (on) "On" else "Off"
                onClick { onDown(at[0]); onUp(at[0]); true }
            },
        Alignment.Center,
    ) { Line(flavor.word, 17.sp, 800, color = if (on) Tomo.Ink else Tomo.Text) }
}

/** From the key's own note up to the fifth above the next one. */
private const val MELODY_STRINGS = 12
