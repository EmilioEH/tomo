package com.emilioeh.tomo.ui

import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.emilioeh.tomo.TrackTab
import com.emilioeh.tomo.audio.fx.FxKnob
import com.emilioeh.tomo.audio.fx.WHOLE_KNOBS
import com.emilioeh.tomo.audio.fx.idOn
import com.emilioeh.tomo.audio.fx.levelOf
import com.emilioeh.tomo.audio.tape.EVERYTHING
import com.emilioeh.tomo.contracts.GroovePart
import com.emilioeh.tomo.fxsample.EffectsPane
import com.emilioeh.tomo.fxsample.SoundPage
import com.emilioeh.tomo.groove.color
import com.emilioeh.tomo.tape.TapePage
import com.emilioeh.tomo.ui.parts.Choice
import com.emilioeh.tomo.ui.parts.Choices
import com.emilioeh.tomo.ui.parts.MovesHelp
import com.emilioeh.tomo.ui.parts.MovingSides
import com.emilioeh.tomo.ui.parts.MovingSlider
import com.emilioeh.tomo.ui.parts.Pressable
import com.emilioeh.tomo.ui.parts.SideSlider
import com.emilioeh.tomo.ui.parts.SoftButton
import com.emilioeh.tomo.ui.parts.TallSlider
import com.emilioeh.tomo.tape.dim
import com.emilioeh.tomo.ui.theme.Glyph
import com.emilioeh.tomo.ui.theme.GlyphIcon
import com.emilioeh.tomo.ui.theme.Line
import com.emilioeh.tomo.ui.theme.LocalSizes
import com.emilioeh.tomo.ui.theme.Sizes
import com.emilioeh.tomo.ui.theme.Tomo
import com.emilioeh.tomo.ui.theme.lozenge
import com.emilioeh.tomo.ui.theme.mix
import kotlin.math.abs

/** Everything that sounds, side by side, and the effects on all of it. It lies over any page, and the bar under it stays. */
@Composable
fun Mixer(page: TapePage, effects: SoundPage, layout: Layout, tab: Int, modifier: Modifier = Modifier) = when (layout) {
    Layout.UNFOLDED -> Column(modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().weight(1f).padding(top = 8.dp), Arrangement.spacedBy(MIXER_GAP)) {
            val share = page.slidersShare
            Loudness(page, wide = true, Modifier.weight(share))
            EffectsPane(effects, Modifier.weight(1 - share), named = true)
        }
    }
    Layout.COVER -> Column(modifier.fillMaxSize()) {
        if (tab == 0) Loudness(page, wide = false, Modifier.weight(1f)) else EffectsPane(effects, Modifier.weight(1f).padding(horizontal = 4.dp))
    }
    Layout.COVER_SIDEWAYS -> if (tab == 0) Loudness(page, wide = false, modifier) else Column(modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        EffectsPane(effects, Modifier.height(420.dp))
    }
}

/** Every track has to be in reach while he plays, so many tracks take more of the open screen. The names in the row stand under them. */
val TapePage.slidersShare get() = if (groove.tracks.size > 5) .66f else .56f
val MIXER_GAP = 20.dp

private val LEVELS = GroovePart.entries.flatMap { listOf(levelOf(it.ordinal), FxKnob.PAN.idOn(it.ordinal)) }
private val WHOLE = WHOLE_KNOBS.map { it.id }

@Composable
private fun Moves(page: TapePage, these: List<String>, modifier: Modifier, small: Boolean) {
    val moves = page.model.sound.moves
    val ui by moves.state.collectAsState()
    MovesHelp(moves, ui, these, modifier, small)
}

/** The way back from what he did with the sliders of this [tab], or of both. */
@Composable
fun MixerMoves(page: TapePage, tab: Int?, modifier: Modifier, small: Boolean) = Moves(page, when (tab) { null -> LEVELS + WHOLE; 0 -> LEVELS; else -> WHOLE }, modifier, small)

@Composable
fun MixerTabs(tab: Int, onTab: (Int) -> Unit, modifier: Modifier) =
    Choices(listOf(Choice("Loudness"), Choice("Effects")), tab, onTab, modifier, color = if (tab == 1) Tomo.Gold else Tomo.Chosen, tall = 48.dp)

/** One slider for each track, and the whole song's at the end. Each is as wide as its name in the row of tracks, which stands right under them. */
@Composable
private fun Loudness(page: TapePage, wide: Boolean, modifier: Modifier) = BoxWithConstraints(modifier.fillMaxSize()) {
    val model = page.model
    val groove = page.groove
    val now = page.tape.now
    val levels = page.ui.levels
    val moves by model.sound.moves.state.collectAsState()
    val only = now.only
    val tracks = groove.tracks
    val each = maxWidth / (tracks.size + 1)
    val anyFm1 = tracks.any(groove::isOnFm1)
    val tight = each < 60.dp
    val low = !wide && maxHeight < 300.dp && each > 104.dp
    Row(Modifier.fillMaxSize()) {
        for (part in tracks) key(part) {
            val loop = now.loops[part.ordinal]
            Strip(
                groove.name(part), groove.color(part), loop.volume, { model.setPartVolume(part, it) }, wide,
                quiet = now.isQuiet(part.ordinal), muted = loop.muted, onMute = { page.parts.setMuted(part, !loop.muted) },
                only = only == part.ordinal, onOnly = { model.setOnly(part.ordinal) }, fm1 = groove.isOnFm1(part).takeIf { anyFm1 }, Modifier.weight(1f), tight, low,
                slider = { value, put, color, fat, fit -> MovingSlider(model.sound.moves, moves, levelOf(part.ordinal), now.playing, value, put, "Loudness of ${groove.name(part)}", fit, color, fat) },
                sides = { fit -> Sides(page, part, named = false, fit) },
            )
        }
        Strip("The whole song", Tomo.Gold, levels.whole, { model.setLevels(levels.copy(whole = it)) }, wide, false, false, null, false, null, false.takeIf { anyFm1 }, Modifier.weight(1f), tight, low)
    }
}

/** Folded, this stands beside Tomo like the head of any page, with one half of the mixer at a time. */
@Composable
fun MixerHead(page: TapePage, tab: Int, onTab: (Int) -> Unit, wide: Boolean, modifier: Modifier = Modifier) = Row(modifier.height(50.dp), Arrangement.spacedBy(if (wide) 12.dp else 5.dp), Alignment.CenterVertically) {
    val only = page.tape.now.only
    if (wide) {
        Line("Mixer", 25.sp, 800, Modifier.padding(start = 6.dp).semantics { heading() })
        Line(if (only == EVERYTHING) "Tap a name twice for that track's own options" else "Only ${GroovePart.entries.getOrNull(only)?.let(page.groove::name).orEmpty()}", 15.sp, 500, Modifier.weight(1f), Tomo.QuietText)
    } else {
        MixerTabs(tab, onTab, Modifier.weight(1f))
    }
    MixerMoves(page, if (wide) null else tab, if (wide) Modifier.width(212.dp) else Modifier, small = !wide)
    RecordSong(page, Modifier.width(if (wide) 136.dp else 82.dp).height(48.dp), short = !wide)
}

/** Everything he hears from now on, with his mutes and slider moves, as one recording. It begins and ends here or on Songs. */
@Composable
fun RecordSong(page: TapePage, modifier: Modifier, short: Boolean) {
    val performances = page.model.performances
    // While it runs, the end of the timeline ends it, on every page.
    val running = performances.state.collectAsState().value.running
    if (!performances.possible) return
    if (running == null) SoftButton(if (short) "Rec song" else "Record song", page.model::perform, modifier, textSize = 14.sp, spoken = "Record your song live")
}

/** Where a track stands between left and right, here and among its own options. */
@Composable
fun Sides(page: TapePage, part: GroovePart, named: Boolean, modifier: Modifier) {
    val sound = page.model.sound
    val moves by sound.moves.state.collectAsState()
    val value = page.sound.trackFx(part.ordinal, FxKnob.PAN)
    val name = page.groove.name(part)
    // The FM-1 plays it on its own outputs. A recording comes from the phone, whoever played it.
    if (page.groove.isOnFm1(part) && page.tape.now.loops[part.ordinal].bars == 0) SideSlider(value, {}, "Left or right of $name, not while the FM-1 plays it", modifier.dim(true), page.groove.color(part), named, enabled = false)
    else MovingSides(sound.moves, moves, FxKnob.PAN.idOn(part.ordinal), page.tape.now.playing, value, { sound.setTrackFx(part.ordinal, FxKnob.PAN, it) }, "Left or right of $name", modifier, page.groove.color(part), named)
}

@Composable
private fun Strip(
    spoken: String,
    color: Color,
    value: Float,
    onValue: (Float) -> Unit,
    wide: Boolean,
    quiet: Boolean,
    muted: Boolean,
    onMute: (() -> Unit)?,
    only: Boolean,
    onOnly: (() -> Unit)?,
    /** Null when no track is on it, so that the sliders have that much more room. */
    fm1: Boolean?,
    modifier: Modifier,
    tight: Boolean,
    /** Mute and Only stand side by side, so that the slider keeps some length. */
    low: Boolean,
    sides: (@Composable (Modifier) -> Unit)? = null,
    slider: @Composable (value: Float, put: (Float) -> Unit, color: Color, fat: Dp, modifier: Modifier) -> Unit = { now, put, ink, fat, fit -> TallSlider(now, put, "Loudness of $spoken", fit, ink, fat) },
) = Column(
    modifier.fillMaxHeight().padding(horizontal = if (tight) 1.dp else 3.dp).drawBehind { if (onMute == null) drawRoundRect(mix(Tomo.Control, Tomo.Line, .3f), cornerRadius = CornerRadius(26.dp.toPx())) }.padding(vertical = if (wide) 8.dp else 3.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
) {
    // The engine answers a moment later, so the slider shows the finger until then.
    var moving by remember { mutableStateOf<Float?>(null) }
    if (moving != null && abs(moving!! - value) < .004f) moving = null
    if (fm1 != null) Box(Modifier.height(if (wide) 26.dp else 20.dp), Alignment.Center) {
        if (fm1) Line("FM-1", 13.sp, 800, Modifier.drawBehind { drawPath(lozenge(-9.dp.toPx(), -3.dp.toPx(), size.width + 18.dp.toPx(), size.height + 6.dp.toPx()), Tomo.Mint) }, Tomo.Ink)
    }
    slider(moving ?: value, { moving = it; onValue(it) }, if (quiet) mix(color, Tomo.Panel, .62f) else color, if (wide) 46.dp else LocalSizes.current.slider, Modifier.fillMaxWidth().widthIn(max = 72.dp).weight(1f))
    if (onMute == null || onOnly == null) {
        Column(Modifier.height(if (wide) 150.dp else if (low) 96.dp else 144.dp), Arrangement.spacedBy(1.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
            Line("Whole", 14.sp, 600, color = Tomo.QuietText)
            Line("song", 14.sp, 600, color = Tomo.QuietText)
        }
        return@Column
    }
    sides?.invoke(Modifier.widthIn(max = 112.dp).fillMaxWidth().height(48.dp))
    val solo = @Composable { fit: Modifier -> SoftButton("Only", onOnly, fit, on = only, fill = if (only) color else Tomo.Control, textSize = 15.sp, spoken = "Hear only $spoken") }
    val mute = @Composable { fit: Modifier -> SoftButton("", onMute, fit, on = muted, glyph = if (muted) Glyph.MUTE else Glyph.SOUND, glyphSize = 18.dp, textSize = 15.sp, spoken = "Mute $spoken") }
    if (low) return@Column Row(Modifier.fillMaxWidth().height(48.dp), Arrangement.spacedBy(3.dp)) { mute(Modifier.weight(1f).fillMaxHeight()); solo(Modifier.weight(1f).fillMaxHeight()) }
    val fit = Modifier.widthIn(max = 112.dp).fillMaxWidth().height(48.dp)
    mute(fit)
    if (wide) Spacer(Modifier.height(6.dp))
    solo(fit)
}
