package com.emilioeh.tomo.play

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.emilioeh.tomo.Sheet
import com.emilioeh.tomo.TrackTab
import com.emilioeh.tomo.audio.groove.KitPad
import com.emilioeh.tomo.audio.groove.octavesOf
import com.emilioeh.tomo.audio.groove.waveOf
import com.emilioeh.tomo.contracts.DrumVoice
import com.emilioeh.tomo.contracts.Feel
import com.emilioeh.tomo.contracts.GroovePart
import com.emilioeh.tomo.groove.Lane
import com.emilioeh.tomo.groove.PadMarks
import com.emilioeh.tomo.groove.StringLights
import com.emilioeh.tomo.groove.color
import com.emilioeh.tomo.groove.padsOf
import com.emilioeh.tomo.groove.rememberPadsLit
import com.emilioeh.tomo.groove.string
import com.emilioeh.tomo.groove.stringCount
import com.emilioeh.tomo.tape.TapePage
import com.emilioeh.tomo.ui.Layout
import com.emilioeh.tomo.ui.PadsOverStrings
import com.emilioeh.tomo.ui.Page
import com.emilioeh.tomo.ui.asIfShown
import com.emilioeh.tomo.ui.parts.Choice
import com.emilioeh.tomo.ui.parts.Choices
import com.emilioeh.tomo.ui.parts.Harp
import com.emilioeh.tomo.ui.parts.PART_HARP
import com.emilioeh.tomo.ui.parts.PadGrid
import com.emilioeh.tomo.ui.parts.PadLook
import com.emilioeh.tomo.ui.parts.Pressable
import com.emilioeh.tomo.ui.parts.SoftButton
import com.emilioeh.tomo.ui.parts.Stepper
import com.emilioeh.tomo.ui.parts.fingers
import com.emilioeh.tomo.ui.theme.Glyph
import com.emilioeh.tomo.ui.theme.Line
import com.emilioeh.tomo.ui.theme.LocalSizes
import com.emilioeh.tomo.ui.theme.Tomo
import com.emilioeh.tomo.ui.theme.fitsHeight
import com.emilioeh.tomo.ui.theme.lozenge
import com.emilioeh.tomo.ui.theme.mix
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** How the timing of a take can be heard, as he picks it by ear. */
val FEELS = listOf(Feel.AS_PLAYED to "As I played it", Feel.A_LITTLE_TIGHTER to "A bit tighter", Feel.TIGHT to "Tight", Feel.SWUNG to "Swung")

private val Feel.short get() = when (this) { Feel.AS_PLAYED -> "Mine"; Feel.A_LITTLE_TIGHTER -> "Closer"; Feel.TIGHT -> "Tight"; Feel.SWUNG -> "Swung" }

/** Its last take was played by hand, so its timing can be picked by ear. */
val TapePage.playedTake get() = groove.of(part).book.now.takes.lastOrNull()?.takeIf { !it.tapped && !holdsSound && !recording }

/** What the part sounds like, or who plays it. */
fun TapePage.soundWord(): String = if (groove.isOnFm1(part)) "Played by the FM-1" else groove.of(part).sound.title

/** The pads of the FM-1 itself, whose parts cannot be told apart, or the jam's. */
@Composable
fun PadsSwitch(own: Boolean, onOwn: (Boolean) -> Unit, modifier: Modifier = Modifier) = Choices(
    listOf(Choice("FM-1", spoken = "The FM-1's own pads"), Choice("Tracks", spoken = "The pads for your tracks")), if (own) 0 else 1, { onOwn(it == 0) }, modifier, color = if (own) Tomo.Mint else Tomo.Chosen, tall = 48.dp, textSize = 14.sp,
)

/** Chords, or the whole space for a melody. For his own sounds: their pads, or one of them as a tune. */
@Composable
fun NotesSwitch(page: TapePage, modifier: Modifier = Modifier) {
    val first = if (page.kind == GroovePart.SAMPLES) "Pads" else "Chords"
    Choices(
        listOf(Choice(first, spoken = if (page.kind == GroovePart.SAMPLES) "All your sounds on pads" else "Chords to strum"), Choice("Notes", spoken = if (page.kind == GroovePart.SAMPLES) "One sound as a tune" else "Single notes for a melody")),
        if (page.groove.showsNotes(page.part)) 1 else 0, { page.parts.setAllNotes(it == 1) }, modifier, color = Tomo.Chosen, tall = 48.dp, textSize = 14.sp,
    )
}

/** The part he picked, to be played: drums, his own sounds, chords with strings under them, or only strings. Nothing here moves while he plays. */
@Composable
fun PartPlay(page: TapePage, layout: Layout, onEmptySound: (slot: Int) -> Unit, modifier: Modifier = Modifier, /** Its settings lie under the pads, so there is only room for those. */ tight: Boolean = false, /** What the page has more of while the tracks are away. Only strings may use it. */ spare: () -> Int = { 0 }) =
    Surface(page, onEmptySound, modifier.fillMaxSize(), layout, tight, spare)

/** Beside Tomo, over the pads: which track they play and its options, chords or notes, how his last take sits, and the way back. */
@Composable
fun PlayTools(page: TapePage, layout: Layout, modifier: Modifier = Modifier, named: Boolean = true) = Row(modifier.height(48.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
    val empty = !page.has(page.part) && !page.recording
    val drums = page.kind == GroovePart.DRUMS
    val low = layout == Layout.COVER_SIDEWAYS
    val button = if (layout == Layout.UNFOLDED) 60.dp else 50.dp
    if (!named) Spacer(Modifier.weight(1f)) else Pressable({ page.model.openTrack(page.part) }, Modifier.weight(1f).fillMaxHeight(), spoken = "${page.name}: ${page.soundWord()}. Settings") {
        Column(Modifier.fillMaxWidth().fitsHeight(3.dp, start = true).padding(start = 4.dp)) {
            Line(page.name, 19.sp, 800, color = page.color)
            Line(page.soundWord(), 13.sp, 500, color = Tomo.QuietText)
        }
    }
    if (!drums) NotesSwitch(page, Modifier.width(if (layout == Layout.UNFOLDED) 170.dp else 128.dp))
    if (low) OctaveKeys(page, Modifier.height(48.dp)) // the strings have no room for it there
    if (empty) {
        if (page.parts.hasIdeas) SoftButton("", page::tryIdea, Modifier.width(button).height(48.dp), fill = page.color, glyph = Glyph.IDEA, glyphSize = 20.dp, spoken = if (drums || page.kind == GroovePart.SAMPLES) "Try a beat" else "Try an idea")
        return@Row
    }
    page.playedTake?.let { TimingButton(page, it.feel, Modifier.width(button + 8.dp).height(48.dp)) }
    if (page.canUndo && !page.recording) SoftButton("", page::undo, Modifier.width(button).height(48.dp), glyph = Glyph.UNDO, glyphSize = 20.dp, spoken = page.undoes)
}

/** What the way back takes back, for a screen reader. */
val TapePage.undoes get() = if (groove.fresh == part) "Undo take" else "Undo"

/** An idea is for listening, so the jam runs. */
fun TapePage.tryIdea() {
    parts.tryIdea()
    if (!tape.now.playing && !recording) parts.playOrPause()
}

/** How his last take sits on the beat now. A tap shows all the ways to hear it, and the swing. */
@Composable
private fun TimingButton(page: TapePage, feel: Feel, modifier: Modifier) =
    SoftButton(feel.short, { page.model.open(Sheet.TIMING) }, modifier, on = feel != Feel.AS_PLAYED, textSize = 14.sp, spoken = "Timing: ${FEELS.first { it.first == feel }.second}. Change")

/** How the sound of each drum goes, to draw it on its pad. Null until that is known. */
@Composable
private fun rememberWaves(page: TapePage): List<FloatArray?> {
    val now = page.groove.of(page.part)
    val kit = remember(now.own?.pads, now.sound) { if (page.kind != GroovePart.DRUMS) emptyList() else page.model.groove.kitOf(now)?.pads ?: DrumVoice.entries.map { KitPad(now.sound, it) } }
    return produceState(List<FloatArray?>(kit.size) { null }, kit) {
        // Until its recordings are there, another sound plays in its place. If they never come, it is that one.
        var waits = 20
        while (waits-- > 0 && kit.any { it.sample == null && it.kit.pack?.ready == false }) delay(300)
        value = withContext(Dispatchers.Default) { kit.map { waveOf(it, WAVE_BARS) } }
    }.value
}

private const val WAVE_BARS = 30

@Composable
private fun Surface(page: TapePage, onEmptySound: (Int) -> Unit, modifier: Modifier, layout: Layout, tight: Boolean, spare: () -> Int) {
    val part = page.part
    val kind = page.kind
    val lanes = padsOf(kind, page.groove.key, page.groove.flavor, page.groove.drumPads(part), page.groove.padChords) { page.sound.sounds[it]?.name }
    val waves = rememberWaves(page)
    // When the finger really came down, for whatever follows from it.
    val touched = remember { longArrayOf(0) }
    val chordNow = rememberChordNow(page)
    val progression = page.groove.progressionPads
    val grid: @Composable (List<Lane>, Int, Color, TextUnit, Int, Modifier) -> Unit = { some, first, color, words, columns, m ->
        Box(m.fillMaxWidth()) {
            val lit = rememberPadsLit(page, some)
            val drums = kind == GroovePart.DRUMS && first == 0
            PadGrid(
                pads = some.mapIndexed { i, lane -> PadLook(lane.label, lane.spoken, empty = lane.sound != null && lane.label.isEmpty(), wave = if (drums) waves.getOrNull(i) ?: NO_WAVE else null) },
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
                onTime = { touched[0] = it },
                guide = { if (kind == GroovePart.DRUMS || kind == GroovePart.SAMPLES) null else chordNow.value.takeIf { it >= 0 }?.let { at -> progression[at] to progression[(at + 1) % progression.size] } },
                lit = { lit.value[it] and (1 shl part.ordinal) != 0 },
                picked = (page.ui.trackDrum - 1).takeIf { drums && page.ui.track && page.ui.trackTab == TrackTab.SOUND && it >= 0 },
                // A chord that he holds keeps sounding, so only drums open here. Any track opens from its name.
                onHold = if (!drums || page.recording) null else ({ page.model.openTrack(part, TrackTab.SOUND, drum = it + 1) }),
                holdWord = "Its settings",
            )
            PadMarks(page, lit, some.size, columns, Modifier.matchParentSize())
        }
    }
    val open = layout == Layout.UNFOLDED
    // With its settings beside them, the pads have no more width than upright.
    val low = layout == Layout.COVER_SIDEWAYS && !tight
    val notes = page.groove.showsNotes(part)
    val between = 8.dp
    // Another part is another set of pads, never a morph of the old one under his finger.
    key(part, notes) {
        when {
            // The open screen has room for both, so there only what lies on the strings changes.
            notes && !open -> Column(modifier) {
                if (kind == GroovePart.SAMPLES) TuneOf(page)
                Strings(page, Modifier.fillMaxWidth().weight(1f), octave = !low)
            }
            kind == GroovePart.DRUMS -> if (low) Row(modifier.asIfShown(spare), Arrangement.spacedBy(between)) {
                grid(lanes.take(4), 0, page.color, 24.sp, 4, Modifier.weight(1.3f).fillMaxHeight())
                grid(lanes.drop(4), 4, Tomo.Sounds, 17.sp, 4, Modifier.weight(1f).fillMaxHeight())
            } else Column(modifier.asIfShown(spare)) {
                grid(lanes.take(4), 0, page.color, 29.sp, 2, Modifier.weight(2.4f))
                if (!tight) Line("Your sounds", 15.sp, 700, Modifier.padding(start = 6.dp, top = 4.dp, bottom = 2.dp), Tomo.Sounds)
                if (!tight) grid(lanes.drop(4), 4, Tomo.Sounds, 17.sp, 4, Modifier.weight(1f))
            }
            kind == GroovePart.SAMPLES -> if (low) Row(modifier.asIfShown(spare), Arrangement.spacedBy(between)) {
                grid(lanes, 0, page.color, 15.sp, 8, Modifier.weight(1f).fillMaxHeight())
                ToSounds(page, Modifier.width(112.dp).height(60.dp).align(Alignment.CenterVertically), narrow = true)
            } else if (open) PadsOverStrings(.56f, spare, modifier, { grid(lanes, 0, page.color, 17.sp, 4, Modifier) }) {
                Column {
                    TuneOf(page)
                    Strings(page, Modifier.fillMaxWidth().weight(1f))
                }
            } else Column(modifier.asIfShown(spare)) {
                grid(lanes, 0, page.color, if (tight) 15.sp else 17.sp, if (tight && layout == Layout.COVER) 8 else 4, Modifier.weight(1.5f))
                if (!tight) ToSounds(page, Modifier.fillMaxWidth().padding(top = 8.dp).height(52.dp))
            }
            low -> Row(modifier, Arrangement.spacedBy(between)) {
                grid(lanes, 0, page.color, 28.sp, 4, Modifier.weight(1.2f).fillMaxHeight().asIfShown(spare))
                Strings(page, Modifier.weight(1f).fillMaxHeight(), octave = false)
            }
            else -> PadsOverStrings(if (tight) 1f else CHORDS_SHARE, spare, modifier, { grid(lanes, 0, page.color, 34.sp, 4, Modifier) }) { if (!tight) Strings(page, Modifier.fillMaxSize().padding(top = 8.dp)) }
        }
    }
}

/** The way to the page where sounds are recorded and changed. It is there before he has any. */
@Composable
fun ToSounds(page: TapePage, modifier: Modifier, narrow: Boolean = false) = SoftButton(
    if (narrow) "Sounds" else if (page.sound.sounds.any { it != null }) "Record, split and change sounds" else "Record your first sound", { page.model.openPage(Page.SAMPLE) }, modifier,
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
private fun Flavors(page: TapePage, octave: Boolean, modifier: Modifier) = Row(modifier.height(48.dp), Arrangement.spacedBy(3.dp)) {
    val groove = page.groove
    for (flavor in Flavor.entries) FlavorButton(flavor, groove.flavor == flavor, { page.parts.flavorDown(flavor, it) }, { page.parts.flavorUp(flavor, it) }, Modifier.weight(1f).fillMaxHeight())
    SoftButton("Hold", { page.parts.setHold(!groove.hold) }, Modifier.weight(1f).fillMaxHeight(), on = groove.hold, textSize = 14.sp, spoken = "Hold the chord")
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
    val state = if (now == 0) "Its own octave" else "${abs(now)} ${if (abs(now) == 1) "octave" else "octaves"} ${if (now > 0) "up" else "down"}"
    Stepper("Octave", if (now > 0) "+$now" else "$now", "One octave down", "One octave up", now > can.first, now < can.last, { page.parts.setOctave(now - 1) }, { page.parts.setOctave(now + 1) }, modifier.width(OCTAVE_WIDE), state, if (now == 0) Tomo.Text else page.color)
}

/** How much of the height the chord pads take. The strings have the rest. */
const val CHORDS_SHARE = .565f

private val OCTAVE_WIDE = 130.dp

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
    ) { Line(flavor.word, 17.sp, 800, Modifier.padding(horizontal = 4.dp), if (on) Tomo.Ink else Tomo.Text) }
}

/** A pad that will have a wave has its name in the corner from the start, so that it never jumps there. */
private val NO_WAVE = FloatArray(0)

/** From the key's own note up to the fifth above the next one. */
private const val MELODY_STRINGS = 12
