package com.emilioeh.tomo.ui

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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.emilioeh.tomo.Over
import com.emilioeh.tomo.audio.fx.TRACK_KNOBS
import com.emilioeh.tomo.audio.groove.PartSound
import com.emilioeh.tomo.audio.tape.HIS_SOUNDS
import com.emilioeh.tomo.contracts.PartPlayer
import com.emilioeh.tomo.fxsample.word
import com.emilioeh.tomo.groove.color
import com.emilioeh.tomo.groove.word
import com.emilioeh.tomo.tape.TapePage
import com.emilioeh.tomo.tape.dim
import com.emilioeh.tomo.ui.parts.Choice
import com.emilioeh.tomo.ui.parts.Choices
import com.emilioeh.tomo.ui.parts.Pressable
import com.emilioeh.tomo.ui.parts.SoftButton
import com.emilioeh.tomo.ui.parts.TallSlider
import com.emilioeh.tomo.ui.theme.Glyph
import com.emilioeh.tomo.ui.theme.Line
import com.emilioeh.tomo.ui.theme.LocalGrain
import com.emilioeh.tomo.ui.theme.Side
import com.emilioeh.tomo.ui.theme.Tomo
import com.emilioeh.tomo.ui.theme.mix
import com.emilioeh.tomo.ui.theme.pebble
import com.emilioeh.tomo.ui.theme.print
import kotlin.math.abs

/** One part's own options: what it sounds like, who plays it, its effects and its place in the mix. */
@Composable
fun TrackHead(page: TapePage, modifier: Modifier = Modifier) = Row(modifier.height(50.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
    val yours = page.ui.over == Over.YOURS
    Line(if (yours) "Your sounds" else page.part.word, 25.sp, 800, Modifier.semantics { heading() }, if (yours) Tomo.Sounds else page.part.color)
    Line("Only this track", 15.sp, 500, Modifier.weight(1f), Tomo.QuietText)
    SoftButton("Done", page.model::closeOver, Modifier.width(86.dp).height(48.dp), textSize = 16.sp)
}

/** Below [TrackHead]. The jam plays on, so every change is heard at once. */
@Composable
fun TrackOptions(page: TapePage, modifier: Modifier = Modifier) = BoxWithConstraints(modifier.fillMaxSize()) {
    val low = maxHeight < 400.dp
    Column(if (low) Modifier.verticalScroll(rememberScrollState()) else Modifier) {
        if (page.ui.over == Over.YOURS) YourOptions(page, low) else PartOptions(page, low)
    }
}

@Composable
private fun ColumnScope.PartOptions(page: TapePage, low: Boolean) {
    val part = page.part
    val loop = page.tape.loop
    val now = page.tape.now
    // A recording comes from the phone, whoever played it.
    val byFm1 = page.groove.isOnFm1(part) && !page.holdsSound
    val opening = page.groove.opening?.takeIf { it.part == part }
    Line(
        when {
            page.holdsSound -> "A recording: it keeps the sound it was recorded with."
            opening != null -> "Opening ${opening.title}. The jam plays on."
            page.groove.of(part).sound == PartSound.WURLITZER -> CREDIT
            else -> "Tap a sound. The jam plays on."
        },
        15.sp, 500, Modifier.padding(horizontal = 4.dp, vertical = 8.dp), Tomo.QuietText,
    )
    SoundChoice(page, Modifier.fillMaxWidth().then(if (low) Modifier.height(96.dp) else Modifier.weight(if (PartSound.of(part).size > ONE_ROW) 1.25f else .7f)))
    PlayerRow(page, Modifier.fillMaxWidth().padding(top = 8.dp))
    Sliders(page, part.ordinal, loop.volume, { page.model.setPartVolume(part, it) }, part.color, part.word, byFm1, if (low) Modifier.height(190.dp) else Modifier.weight(1.4f))
    MuteAndOnly(loop.muted, { page.parts.setMuted(part, !loop.muted) }, now.only == part.ordinal, { page.model.setOnly(part.ordinal) }, part.word)
}

@Composable
private fun ColumnScope.YourOptions(page: TapePage, low: Boolean) {
    val levels = page.ui.levels
    val model = page.model
    Line("All the sounds you recorded, as you tap them and where they loop with your drums.", 15.sp, 500, Modifier.padding(horizontal = 4.dp, vertical = 12.dp), Tomo.QuietText)
    Sliders(page, HIS_SOUNDS, levels.sounds, { model.setLevels(levels.copy(sounds = it)) }, Tomo.Sounds, "your sounds", false, if (low) Modifier.height(190.dp) else Modifier.weight(1f))
    MuteAndOnly(levels.soundsMuted, { model.setLevels(levels.copy(soundsMuted = !levels.soundsMuted)) }, page.tape.now.only == HIS_SOUNDS, { model.setOnly(HIS_SOUNDS) }, "your sounds")
}

/** The one source that asks for it. All of them are in assets/instruments-credits.txt. */
private const val CREDIT = "Wurlitzer: Greg Sullivan, CC BY 3.0, changed"

/** Up to this many sounds lie in one row. More take two, and all of them slide sideways. */
private const val ONE_ROW = 4

/** The sounds of the part, each a pebble. The jam plays on while he tries them. */
@Composable
private fun SoundChoice(page: TapePage, modifier: Modifier) = BoxWithConstraints(modifier) {
    val part = page.part
    val sounds = PartSound.of(part)
    val rows = if (sounds.size > ONE_ROW && maxHeight > 130.dp) 2 else 1
    // The last one that fits is cut in half, so that he sees there are more.
    val wide = if (sounds.size <= 3) maxWidth / sounds.size.coerceAtLeast(2) else maxWidth / 3.5f
    val now = page.groove.of(part).sound
    val state = rememberLazyGridState()
    LaunchedEffect(part) { state.scrollToItem((sounds.indexOf(now) / rows * rows - rows).coerceAtLeast(0)) }
    val color = if (page.groove.isOnFm1(part)) mix(part.color, Tomo.Night, .45f) else part.color
    LazyHorizontalGrid(GridCells.Fixed(rows), Modifier.fillMaxSize(), state) {
        items(sounds.size) { i -> SoundPebble(sounds[i], i, sounds[i] == now, color, Modifier.width(wide)) { page.model.setPartSound(sounds[i]) } }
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
        Column(Modifier.padding(horizontal = 14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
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
        listOf(Choice("Phone plays it", spoken = "The phone plays ${part.word}"), Choice(fm1, spoken = if (can) "The FM-1 plays ${part.word}" else fm1)), if (wanted == PartPlayer.FM1) 1 else 0,
        { if (it == 0) page.parts.setPlayer(part, PartPlayer.PHONE) else if (can) page.parts.setPlayer(part, PartPlayer.FM1) },
        Modifier.fillMaxWidth(), color = if (wanted == PartPlayer.FM1) Tomo.Mint else Tomo.Chosen, tall = 48.dp,
    )
    // He wants the FM-1 to play it, but it cannot right now.
    if (wanted == PartPlayer.FM1 && !can) Line(
        if (page.ui.fm1Ready) "${page.ui.profile?.displayName} has no separate parts, so the phone plays it." else "The phone plays it until the FM-1 is plugged in.",
        14.sp, 500, Modifier.padding(start = 6.dp, top = 4.dp), Tomo.QuietText,
    )
}

/** How loud, and its own warmth, echo and space. */
@Composable
private fun Sliders(page: TapePage, track: Int, volume: Float, onVolume: (Float) -> Unit, color: Color, spoken: String, byFm1: Boolean, modifier: Modifier) = Column(modifier.fillMaxWidth().padding(top = 10.dp)) {
    var moving by remember(track) { mutableStateOf<Float?>(null) }
    if (moving != null && abs(moving!! - volume) < .004f) moving = null
    Row(Modifier.fillMaxWidth().weight(1f)) {
        One("Loudness", moving ?: volume, { moving = it; onVolume(it) }, "Loudness of $spoken", color, off = false)
        for (knob in TRACK_KNOBS) One(knob.word, page.sound.trackFx(track, knob), { page.model.sound.setTrackFx(track, knob, it) }, "${knob.word} on $spoken", Tomo.Gold, off = byFm1)
    }
    if (byFm1) Line("The FM-1 makes this sound, so phone effects miss it.", 14.sp, 600, Modifier.align(Alignment.CenterHorizontally).padding(top = 4.dp), Tomo.Mint)
}

@Composable
private fun RowScope.One(word: String, value: Float, onValue: (Float) -> Unit, spoken: String, color: Color, off: Boolean) = Column(Modifier.weight(1f).fillMaxHeight().dim(off), horizontalAlignment = Alignment.CenterHorizontally) {
    TallSlider(value, { if (!off) onValue(it) }, if (off) "$spoken, not while the FM-1 plays it" else spoken, Modifier.fillMaxWidth().widthIn(max = 80.dp).weight(1f), color)
    Line(word, 15.sp, 700, Modifier.padding(top = 4.dp))
}

@Composable
private fun MuteAndOnly(muted: Boolean, onMute: () -> Unit, only: Boolean, onOnly: () -> Unit, spoken: String) = Row(Modifier.fillMaxWidth().padding(top = 10.dp), Arrangement.spacedBy(8.dp)) {
    SoftButton(if (muted) "Muted" else "Mute", onMute, Modifier.weight(1f).height(52.dp), on = muted, glyph = if (muted) Glyph.MUTE else Glyph.SOUND, glyphSize = 18.dp, spoken = "Mute $spoken")
    SoftButton("Only this", onOnly, Modifier.weight(1f).height(52.dp), on = only, spoken = "Hear only $spoken")
}
