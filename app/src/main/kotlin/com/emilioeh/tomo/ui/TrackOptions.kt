package com.emilioeh.tomo.ui

import com.emilioeh.tomo.ui.theme.GlyphIcon
import androidx.compose.ui.unit.TextUnit
import com.emilioeh.tomo.Sheet
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyHorizontalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.emilioeh.tomo.Over
import com.emilioeh.tomo.audio.fx.TRACK_KNOBS
import com.emilioeh.tomo.audio.fx.idOn
import com.emilioeh.tomo.audio.fx.levelOf
import com.emilioeh.tomo.audio.groove.PartSound
import com.emilioeh.tomo.contracts.GroovePart
import com.emilioeh.tomo.contracts.PartPlayer
import com.emilioeh.tomo.fxsample.MovesUi
import com.emilioeh.tomo.fxsample.word
import com.emilioeh.tomo.groove.FIRST_PARTS
import com.emilioeh.tomo.groove.color
import com.emilioeh.tomo.groove.word
import com.emilioeh.tomo.play.ToSounds
import com.emilioeh.tomo.tape.TapePage
import com.emilioeh.tomo.tape.dim
import com.emilioeh.tomo.ui.parts.Choice
import com.emilioeh.tomo.ui.parts.Choices
import com.emilioeh.tomo.ui.parts.HoldButton
import com.emilioeh.tomo.ui.parts.MovesHelp
import com.emilioeh.tomo.ui.parts.MovingSlider
import com.emilioeh.tomo.ui.parts.Pressable
import com.emilioeh.tomo.ui.parts.SoftButton
import com.emilioeh.tomo.ui.parts.TallSlider
import com.emilioeh.tomo.ui.theme.Glyph
import com.emilioeh.tomo.ui.theme.Line
import com.emilioeh.tomo.ui.theme.LocalGrain
import com.emilioeh.tomo.ui.theme.LocalSizes
import com.emilioeh.tomo.ui.theme.Side
import com.emilioeh.tomo.ui.theme.Tomo
import com.emilioeh.tomo.ui.theme.fitsHeight
import com.emilioeh.tomo.ui.theme.lozenge
import com.emilioeh.tomo.ui.theme.mix
import com.emilioeh.tomo.ui.theme.pebble
import com.emilioeh.tomo.ui.theme.print
import kotlin.math.abs

/** One part's own options: what it sounds like, who plays it, its effects and its place in the mix. Or what can be added. */
@Composable
fun TrackHead(page: TapePage, modifier: Modifier = Modifier, /** The button that closes it stands here too. */ done: Boolean = true) = Row(modifier.height(50.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
    val adds = page.ui.over == Over.ADD
    if (adds) Line("Add a track", 25.sp, 800, Modifier.weight(1f).semantics { heading() })
    else {
        NameToChange(page.name, page.color, 25.sp, { page.model.open(Sheet.RENAME_TRACK) }, Modifier.weight(1f).semantics { heading() })
        SoftButton("Copy", page.model::copyTrack, Modifier.width(74.dp).height(48.dp), textSize = 16.sp, spoken = "Make a copy of ${page.name}")
    }
    if (done) SoftButton(if (adds) "Not now" else "Done", page.model::closeOver, Modifier.width(86.dp).height(48.dp), textSize = 16.sp)
}

/** A name with a pen beside it: a tap changes it. [after] is what else he should know, in small words. */
@Composable
fun NameToChange(name: String, color: Color, size: TextUnit, onChange: () -> Unit, modifier: Modifier = Modifier, after: String? = null) =
    Pressable(onChange, modifier, spoken = listOfNotNull(name, after).joinToString(", ") + ". Rename") {
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            Line(name, size, 800, Modifier.weight(1f, fill = false), color)
            GlyphIcon(Glyph.PEN, LocalSizes.current.glyph(17.dp), Tomo.QuietText)
            if (after != null) Line(after, 14.sp, 500, color = Tomo.QuietText)
        }
    }

/** Below [TrackHead]. The jam plays on, so every change is heard at once. */
@Composable
fun TrackOptions(page: TapePage, modifier: Modifier = Modifier) = BoxWithConstraints(modifier.fillMaxSize()) {
    // With big words there is no room for the sliders either, so then it all slides.
    val low = maxHeight < 400.dp || LocalDensity.current.fontScale > 1.5f
    Column(if (low) Modifier.verticalScroll(rememberScrollState()) else Modifier) {
        if (page.ui.over == Over.ADD) Kinds(page, low) else PartOptions(page, low)
    }
}

/** What a new track can be. */
@Composable
private fun ColumnScope.Kinds(page: TapePage, low: Boolean) {
    val left = GroovePart.entries.size - page.groove.tracks.size
    Line("It gets a sound, effects and a loudness of its own.", 15.sp, 500, Modifier.padding(horizontal = 4.dp, vertical = 8.dp), Tomo.QuietText)
    val each = Modifier.fillMaxWidth().padding(vertical = 4.dp).then(if (low) Modifier.height(64.dp) else Modifier.weight(1f).heightIn(max = 92.dp))
    for ((kind, what) in KINDS) Kind(kind.word, what, kind.color, "Add ${kind.word}: $what", each) { page.model.addTrack(kind) }
    Kind("A copy of ${page.name}", "with all that is on it", Tomo.Control, "Add a copy of ${page.name}", each) { page.model.copyTrack() }
    Line(if (left == 1) "This is the last one that fits." else "$left more fit.", 14.sp, 500, Modifier.padding(horizontal = 4.dp, vertical = 8.dp), Tomo.QuietText)
}

@Composable
private fun Kind(word: String, what: String, color: Color, spoken: String, modifier: Modifier, onAdd: () -> Unit) = Pressable(onAdd, modifier, spoken = spoken) {
    val grain = LocalGrain.current
    val plain = color == Tomo.Control
    val ink = if (plain) Tomo.Text else Tomo.Ink
    Spacer(Modifier.matchParentSize().drawWithCache {
        val shape = lozenge(0f, 0f, size.width, size.height)
        onDrawBehind { print(shape, color, grain.takeIf { !plain }) }
    })
    Row(Modifier.fillMaxWidth().padding(horizontal = 26.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
        Line(word, 21.sp, 800, Modifier.weight(1f, fill = false), ink)
        Line(what, 15.sp, 600, color = ink)
    }
}

private val KINDS = listOf(
    GroovePart.DRUMS to "another kit", GroovePart.BASS to "another low line", GroovePart.RHYTHM to "more chords", GroovePart.LEAD to "another melody", GroovePart.SAMPLES to "more of your sounds",
)

@Composable
private fun ColumnScope.PartOptions(page: TapePage, low: Boolean) {
    val part = page.part
    val loop = page.tape.loop
    val now = page.tape.now
    val his = page.kind == GroovePart.SAMPLES
    val added = part.ordinal >= FIRST_PARTS
    // A recording comes from the phone, whoever played it.
    val byFm1 = page.groove.isOnFm1(part) && !page.holdsSound
    val sound = page.groove.of(part).sound
    if (!his || page.holdsSound) Line(
        when {
            page.holdsSound -> "A recording: it keeps the sound it was recorded with."
            page.groove.opening == sound -> "Opening ${sound.title}. The music plays on."
            sound == PartSound.WURLITZER -> CREDIT
            else -> "Tap a sound. The music plays on."
        },
        15.sp, 500, Modifier.padding(horizontal = 4.dp, vertical = 8.dp), Tomo.QuietText,
    )
    if (his) ToSounds(page, Modifier.fillMaxWidth().padding(top = 10.dp).height(64.dp))
    else SoundChoice(page, Modifier.fillMaxWidth().then(
        when {
            // Folded, the sliders get the room.
            LocalSizes.current.air > 0.dp -> Modifier.height(((if (PartSound.of(page.kind).size > ONE_ROW) 114 else 58) * (LocalDensity.current.fontScale * .86f).coerceIn(1f, 1.5f)).dp)
            low -> Modifier.height(96.dp)
            else -> Modifier.weight(if (PartSound.of(page.kind).size > ONE_ROW) 1.35f else .7f)
        },
    ))
    // The FM-1 has four tracks, for the first four.
    if (part.ordinal < GroovePart.SAMPLES.ordinal) PlayerRow(page, Modifier.fillMaxWidth().padding(top = 8.dp))
    Sliders(page, part.ordinal, loop.volume, { page.model.setPartVolume(part, it) }, page.color, page.name, byFm1, if (low) Modifier.height(190.dp) else Modifier.weight(1.4f))
    if (part == GroovePart.SAMPLES) Line("On the Sample page and under your drums, too.", 14.sp, 500, Modifier.padding(start = 4.dp, top = 6.dp), Tomo.QuietText)
    MuteAndOnly(page, TRACK_KNOBS.map { it.idOn(part.ordinal) } + levelOf(part.ordinal), loop.muted, { page.parts.setMuted(part, !loop.muted) }, now.only == part.ordinal, { page.model.setOnly(part.ordinal) }, page.name)
    if (added) HoldButton("Hold to take ${page.name} out", { page.model.removeTrack(part) }, Modifier.fillMaxWidth().padding(top = 8.dp), textSize = 15.sp)
}

/** The one source that asks for it. All of them are in assets/instruments-credits.txt. */
private const val CREDIT = "Wurlitzer: Greg Sullivan, CC BY 3.0, changed"

/** Up to this many sounds lie in one row. More take two, and all of them slide sideways. */
private const val ONE_ROW = 4

/** The sounds of the part, each a pebble. The jam plays on while he tries them. */
@Composable
private fun SoundChoice(page: TapePage, modifier: Modifier) = BoxWithConstraints(modifier) {
    val part = page.part
    val sounds = PartSound.of(page.kind)
    val rows = if (sounds.size > ONE_ROW && maxHeight > 112.dp) 2 else 1
    // The last one that fits is cut in half, so that he sees there are more.
    val wide = if (sounds.size <= 3) maxWidth / sounds.size.coerceAtLeast(2) else maxWidth / 3.5f
    val now = page.groove.of(part).sound
    val state = rememberLazyGridState()
    LaunchedEffect(part) { state.scrollToItem((sounds.indexOf(now) / rows * rows - rows).coerceAtLeast(0)) }
    val color = if (page.groove.isOnFm1(part)) mix(page.color, Tomo.Night, .45f) else page.color
    LazyHorizontalGrid(GridCells.Fixed(rows), Modifier.fillMaxSize(), state) {
        items(sounds.size) { i -> SoundPebble(sounds[i], i, sounds[i] == now, color, Modifier.width(wide)) { page.model.setPartSound(sounds[i], part) } }
    }
}

@Composable
private fun SoundPebble(sound: PartSound, i: Int, on: Boolean, color: Color, modifier: Modifier, onPick: () -> Unit) {
    val grain = LocalGrain.current
    Pressable(onPick, modifier.fillMaxHeight().semantics { selected = on }, spoken = sound.title) {
        Spacer(Modifier.matchParentSize().drawWithCache {
            val shape = pebble(if (i % 2 == 0) Side.LEFT else Side.RIGHT, i * 5f + 2, size.width / 2, size.height / 2, size.width - 12.dp.toPx(), size.height - 9.dp.toPx())
            val edge = Stroke(4.dp.toPx())
            onDrawBehind {
                if (on) drawPath(shape, Tomo.Text, style = edge)
                print(shape, if (on) color else Tomo.Control, grain.takeIf { on })
            }
        })
        Column(Modifier.fitsHeight(6.dp).padding(horizontal = 14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            sound.title.inTwoLines().forEach { Line(it, 17.sp, 800, color = if (on) Tomo.Ink else Tomo.Text) }
        }
    }
}

/** "FM electric piano" becomes "FM electric" and "piano". */
internal fun String.inTwoLines(): List<String> {
    val spaces = indices.filter { this[it] == ' ' }
    val at = spaces.minByOrNull { abs(it - length / 2) } ?: return listOf(this)
    return listOf(substring(0, at), substring(at + 1))
}

/** The phone or the FM-1. The FM-1 can only play parts on firmwares that tell them apart. */
@Composable
private fun PlayerRow(page: TapePage, modifier: Modifier) = Column(modifier) {
    val part = page.part
    val wanted = page.groove.of(part).player
    val can = part in page.groove.fm1Channels
    val fm1 = when {
        can || wanted == PartPlayer.FM1 -> "FM-1 plays it"
        page.ui.fm1Ready -> "Not on this FM-1"
        else -> "No FM-1 plugged in"
    }
    Choices(
        listOf(Choice("Phone plays it", spoken = "The phone plays ${page.name}"), Choice(fm1, spoken = if (can) "The FM-1 plays ${page.name}" else fm1)), if (wanted == PartPlayer.FM1) 1 else 0,
        { if (it == 0) page.parts.setPlayer(part, PartPlayer.PHONE) else if (can) page.parts.setPlayer(part, PartPlayer.FM1) },
        Modifier.fillMaxWidth(), color = if (wanted == PartPlayer.FM1) Tomo.Mint else Tomo.Chosen, tall = 48.dp,
    )
    // He wants the FM-1 to play it, but it cannot right now.
    if (wanted == PartPlayer.FM1 && !can) Line(
        if (page.ui.fm1Ready) "${page.ui.profile?.displayName} can't play tracks one by one, so the phone plays it." else "The phone plays it until the FM-1 is plugged in.",
        14.sp, 500, Modifier.padding(start = 6.dp, top = 4.dp), Tomo.QuietText,
    )
}

/** How loud, and its own warmth, echo and space. */
@Composable
private fun Sliders(page: TapePage, track: Int, volume: Float, onVolume: (Float) -> Unit, color: Color, spoken: String, byFm1: Boolean, modifier: Modifier) = Column(modifier.fillMaxWidth().padding(top = 10.dp)) {
    var moving by remember(track) { mutableStateOf<Float?>(null) }
    if (moving != null && abs(moving!! - volume) < .004f) moving = null
    val moves = page.model.sound.moves
    val ui by moves.state.collectAsState()
    Row(Modifier.fillMaxWidth().weight(1f)) {
        One(page, ui, levelOf(track), "Loudness", moving ?: volume, { moving = it; onVolume(it) }, "Loudness of $spoken", color, off = false)
        for (knob in TRACK_KNOBS) One(page, ui, knob.idOn(track), knob.word, page.sound.trackFx(track, knob), { page.model.sound.setTrackFx(track, knob, it) }, "${knob.word} on $spoken", Tomo.Gold, off = byFm1)
    }
    if (byFm1) Line("The FM-1 makes this sound, so phone effects miss it.", 14.sp, 600, Modifier.align(Alignment.CenterHorizontally).padding(top = 4.dp), Tomo.Mint)
}

@Composable
private fun RowScope.One(page: TapePage, moves: MovesUi, what: String, word: String, value: Float, onValue: (Float) -> Unit, spoken: String, color: Color, off: Boolean) = Column(Modifier.weight(1f).fillMaxHeight().dim(off), horizontalAlignment = Alignment.CenterHorizontally) {
    val fit = Modifier.fillMaxWidth().widthIn(max = 80.dp).weight(1f)
    if (off) TallSlider(value, {}, "$spoken, not while the FM-1 plays it", fit, color)
    else MovingSlider(page.model.sound.moves, moves, what, page.tape.now.playing, value, onValue, spoken, fit, color)
    Line(word, 15.sp, 700, Modifier.padding(top = 4.dp))
}

/** Beside the way back from what he did with the sliders. */
@Composable
private fun MuteAndOnly(page: TapePage, these: List<String>, muted: Boolean, onMute: () -> Unit, only: Boolean, onOnly: () -> Unit, spoken: String) = Row(Modifier.fillMaxWidth().padding(top = 10.dp), Arrangement.spacedBy(6.dp)) {
    val moves = page.model.sound.moves
    val ui by moves.state.collectAsState()
    SoftButton("", onMute, Modifier.weight(.7f).height(48.dp), on = muted, glyph = if (muted) Glyph.MUTE else Glyph.SOUND, glyphSize = 18.dp, spoken = "Mute $spoken")
    SoftButton("Only", onOnly, Modifier.weight(.8f).height(48.dp), on = only, textSize = 15.sp, spoken = "Hear only $spoken")
    MovesHelp(moves, ui, these, Modifier.weight(1.7f))
}
