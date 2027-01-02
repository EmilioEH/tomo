package com.emilioeh.tomo.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.emilioeh.tomo.Levels
import com.emilioeh.tomo.Sheet
import com.emilioeh.tomo.TrackTab
import com.emilioeh.tomo.audio.ShapeKnob
import com.emilioeh.tomo.audio.fx.DirtKind
import com.emilioeh.tomo.audio.fx.FxKnob
import com.emilioeh.tomo.audio.fx.TRACK_KNOBS
import com.emilioeh.tomo.audio.fx.TRACK_MOVES
import com.emilioeh.tomo.audio.fx.idOn
import com.emilioeh.tomo.audio.fx.levelOf
import com.emilioeh.tomo.audio.groove.PartSound
import com.emilioeh.tomo.contracts.DrumVoice
import com.emilioeh.tomo.contracts.GroovePart
import com.emilioeh.tomo.contracts.PartPlayer
import com.emilioeh.tomo.fxsample.word
import com.emilioeh.tomo.groove.FIRST_PARTS
import com.emilioeh.tomo.groove.color
import com.emilioeh.tomo.groove.side
import com.emilioeh.tomo.play.ToSounds
import com.emilioeh.tomo.play.name
import com.emilioeh.tomo.tape.TapePage
import com.emilioeh.tomo.tape.dim
import com.emilioeh.tomo.ui.parts.ButtonRow
import com.emilioeh.tomo.ui.parts.Choice
import com.emilioeh.tomo.ui.parts.Choices
import com.emilioeh.tomo.ui.parts.HoldButton
import com.emilioeh.tomo.ui.parts.MovesHelp
import com.emilioeh.tomo.ui.parts.Moving
import com.emilioeh.tomo.ui.parts.Pressable
import com.emilioeh.tomo.ui.parts.SoftButton
import com.emilioeh.tomo.ui.parts.WideSlider
import com.emilioeh.tomo.ui.parts.inHundreds
import com.emilioeh.tomo.ui.theme.Glyph
import com.emilioeh.tomo.ui.theme.Line
import com.emilioeh.tomo.ui.theme.LocalControl
import com.emilioeh.tomo.ui.theme.LocalGrain
import com.emilioeh.tomo.ui.theme.OnASheet
import com.emilioeh.tomo.ui.theme.Tomo
import com.emilioeh.tomo.ui.theme.bar
import com.emilioeh.tomo.ui.theme.fitsHeight
import com.emilioeh.tomo.ui.theme.lozenge
import com.emilioeh.tomo.ui.theme.mix
import com.emilioeh.tomo.ui.theme.pick
import com.emilioeh.tomo.ui.theme.print
import com.emilioeh.tomo.ui.words.side
import kotlin.math.abs
import kotlinx.coroutines.launch

// Everything about one track: where it stands in the mix, its sound, its effects, and the track itself. It slides up under the
// pads, or stands beside them, and the music plays on, so that he hears every change at once.

/** How high it is where it comes from below. Under it stay the buttons of the song, and above it two rows of pads. */
fun sheetHigh(room: Dp): Dp = (room * .56f).coerceIn(300.dp, 388.dp)

/** From below, over the foot of the page. He pulls it away at its handle or its name, and nowhere else, so that no slider ever moves it. */
@Composable
fun TrackSheetBelow(page: TapePage, high: Dp, modifier: Modifier = Modifier) {
    val down = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val far = with(density) { high.toPx() }
    val pulls = Modifier.pointerInput(far) {
        val speed = VelocityTracker()
        var pulled = 0f
        detectVerticalDragGestures(
            onDragStart = { speed.resetTracking(); pulled = 0f },
            onDragEnd = { if (pulled > far * .28f || speed.calculateVelocity().y > FLING * density.density && pulled > 0) page.model.closeOver() else scope.launch { down.animateTo(0f, spring(dampingRatio = .8f, stiffness = 500f)) } },
            onDragCancel = { scope.launch { down.animateTo(0f) } },
        ) { change, by ->
            // The sheet goes along, so the finger hardly moves on it.
            pulled = (pulled + by).coerceAtLeast(0f)
            speed.addPosition(change.uptimeMillis, change.position.copy(y = pulled))
            change.consume()
            val to = pulled
            scope.launch { down.snapTo(to) }
        }
    }
    Column(modifier.fillMaxWidth().height(high).graphicsLayer { translationY = down.value }.onlyTouchesItself().ground(fromBelow = true)) {
        Box(Modifier.fillMaxWidth().height(15.dp).then(pulls), Alignment.Center) { Spacer(Modifier.size(44.dp, 5.dp).drawBehind { bar(mix(Tomo.QuietText, Tomo.Bar, .35f), 0f, 0f, size.width, size.height, size.height / 2) }) }
        Head(page, pulls.fillMaxWidth().padding(horizontal = 12.dp))
        Inside(page, Modifier.fillMaxWidth().weight(1f).padding(horizontal = 12.dp))
    }
}

/** The same at the side of the open screen. */
@Composable
fun TrackSheetBeside(page: TapePage, modifier: Modifier = Modifier) = Column(modifier.fillMaxSize().onlyTouchesItself().ground(fromBelow = false).padding(start = 16.dp, end = 12.dp, top = 8.dp)) {
    Head(page, Modifier.fillMaxWidth())
    Inside(page, Modifier.fillMaxWidth().weight(1f))
}

private const val FLING = 420f

/** Nothing under it feels a finger that comes down between its buttons. */
private fun Modifier.onlyTouchesItself() = pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent().changes.forEach { if (it.pressed && !it.previousPressed) it.consume() } } }

/** With a gold line where it meets the pads. */
private fun Modifier.ground(fromBelow: Boolean) = drawWithCache {
    val round = CornerRadius(22.dp.toPx())
    val shape = Path().apply { addRoundRect(if (fromBelow) RoundRect(Rect(0f, 0f, size.width, size.height), round, round) else RoundRect(Rect(Offset.Zero, size), round)) }
    val line = 2.5.dp.toPx()
    onDrawBehind {
        drawPath(shape, Tomo.Bar)
        if (fromBelow) bar(Tomo.Gold, round.x, 0f, size.width - 2 * round.x, line, line / 2) else bar(Tomo.Gold, 0f, round.y, line, size.height - 2 * round.y, line / 2)
    }
}

/** Which track it is, the sound it has, and the way out. */
@Composable
private fun Head(page: TapePage, modifier: Modifier) = Row(modifier.height(50.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
    Spacer(Modifier.padding(start = 4.dp).size(24.dp).drawBehind { drawRoundRect(page.color, cornerRadius = CornerRadius(7.dp.toPx())) })
    Line(page.name, 21.sp, 800, Modifier.weight(1f).semantics { heading() })
    if (page.kind != GroovePart.SAMPLES && !page.holdsSound) {
        val open = page.ui.trackTab == TrackTab.INSTRUMENT
        val title = page.groove.of(page.part).soundName
        Pressable({ page.model.showTrackTab(if (open) TrackTab.SOUND else TrackTab.INSTRUMENT) }, Modifier.weight(1.15f).height(48.dp).semantics { selected = open }.drawBehind { drawPath(lozenge(0f, 4.dp.toPx(), size.width, size.height - 8.dp.toPx()), if (open) Tomo.Chosen else mix(Tomo.Line, Tomo.Bar, .45f)) }, spoken = "Instrument: $title. Change it") {
            val ink = if (open) Tomo.Ink else Tomo.Text
            Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                Line(title, 16.sp, 700, Modifier.weight(1f), ink)
                Spacer(Modifier.size(12.dp).drawBehind { drawPath(pick(size.width / 2, size.height / 2, size.width * .5f, if (open) 0f else 180f), if (open) Tomo.Ink else Tomo.QuietText) })
            }
        }
    }
    CloseButton(page.model::closeOver, "Close the settings of ${page.name}")
}

private val TABS = listOf(TrackTab.MIX to "Mix", TrackTab.SOUND to "Sound", TrackTab.EFFECTS to "Effects", TrackTab.TRACK to "Track")

@Composable
private fun Inside(page: TapePage, modifier: Modifier) = OnASheet { Column(modifier) {
    val tab = page.ui.trackTab
    val kit by page.model.kit.state.collectAsState()
    if (kit.part == page.part && page.kind == GroovePart.DRUMS) return@Column KitPanel(page, kit, page.sound.sounds, Modifier.fillMaxWidth().weight(1f).padding(vertical = 4.dp))
    Choices(
        TABS.map { (_, word) -> Choice(word, spoken = "$word of ${page.name}") }, TABS.indexOfFirst { it.first == tab }, { page.model.showTrackTab(TABS[it].first) },
        Modifier.fillMaxWidth(), color = page.color, base = Tomo.Night, tall = 46.dp,
    )
    BoxWithConstraints(Modifier.fillMaxWidth().weight(1f).padding(top = 6.dp, bottom = 6.dp)) {
        val room = maxHeight
        if (tab == TrackTab.INSTRUMENT) return@BoxWithConstraints Instruments(page, room)
        val scroll = rememberScrollState()
        // Another page of it begins at its top.
        LaunchedEffect(tab, page.part) { scroll.scrollTo(0) }
        Column(Modifier.fillMaxWidth().verticalScroll(scroll), Arrangement.spacedBy(GAP)) {
            when (tab) {
                TrackTab.MIX -> Mix(page, room)
                TrackTab.SOUND -> Sound(page, room, scroll)
                TrackTab.EFFECTS -> Effects(page, room)
                else -> Itself(page)
            }
        }
    }
} }

private val GAP = 5.dp

/** So high is each of [many] sliders when [other] stands between them. They share what there is, and when that is too little, the page slides. */
private fun each(room: Dp, many: Int, other: Dp): Dp = ((room - other - GAP * (many - 1)) / many).coerceIn(48.dp, 70.dp)

/** A [WideSlider] that stays under his finger until the sound has answered, and that the red button can record: see [MovesModel]. */
@Composable
private fun Slide(
    page: TapePage, name: String, word: String, value: Float, onValue: (Float) -> Unit, modifier: Modifier, rest: Float = 0f, spoken: String = "$name of ${page.name}", what: String? = null,
    enabled: Boolean = true, twoWays: Boolean = false, ends: Pair<String, String>? = null, shown: (Float) -> String = ::inHundreds,
) {
    var moving by remember(spoken) { mutableStateOf<Float?>(null) }
    if (moving != null && abs(moving!! - value) < .004f) moving = null
    val put = { to: Float -> moving = to; onValue(to) }
    val wide = @Composable { now: Float, go: (Float) -> Unit, ink: Color, up: () -> Unit -> WideSlider(name, word, now, go, spoken, modifier.fillMaxWidth(), ink, shown(now), rest, twoWays, ends, enabled, up) }
    if (what == null || !enabled) return wide(moving ?: value, put, page.color) {}
    val moves by page.model.sound.moves.state.collectAsState()
    Moving(page.model.sound.moves, moves, what, page.tape.now.playing, moving ?: value, put, page.color, wide)
}

// ---- Mix

@Composable
private fun Mix(page: TapePage, room: Dp) {
    val part = page.part
    val track = part.ordinal
    val loop = page.tape.loop
    val sound = page.model.sound
    val moves by sound.moves.state.collectAsState()
    val these = listOf(levelOf(track), FxKnob.PAN.idOn(track))
    val high = Modifier.height(each(room, 2, 102.dp + GAP * 2))
    Slide(page, "Volume", if (loop.muted) "muted" else "how loud", loop.volume, { page.model.setPartVolume(part, it) }, high, rest = Levels.LEVEL, what = levelOf(track))
    // The FM-1 plays it on its own outputs. A recording comes from the phone, whoever played it.
    val byFm1 = page.groove.isOnFm1(part) && !page.holdsSound
    Slide(
        page, "Pan", if (byFm1) "not while the FM-1 plays it" else "left or right", page.sound.trackFx(track, FxKnob.PAN), { sound.setTrackFx(track, FxKnob.PAN, it) }, high,
        rest = .5f, what = FxKnob.PAN.idOn(track), enabled = !byFm1, twoWays = true, ends = "L" to "R", shown = ::side,
    )
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
        val solo = page.tape.now.only == track
        val button = Modifier.weight(1f).height(54.dp)
        SoftButton("Mute", { page.parts.setMuted(part, !loop.muted) }, button, on = loop.muted, textSize = 17.sp, under = "silent", spoken = "Mute ${page.name}")
        SoftButton("Solo", { page.model.setOnly(track) }, button, on = solo, fill = if (solo) Tomo.Gold else Tomo.Control, textSize = 17.sp, under = "only this one", spoken = "Hear only ${page.name}")
    }
    if (moves.canUndo || moves.hasAny(these)) MovesHelp(sound.moves, moves, these, Modifier.fillMaxWidth())
    else Box(Modifier.fillMaxWidth().height(30.dp), Alignment.Center) { Line("Double tap a slider to put it back", 14.sp, 500, color = Tomo.QuietText) }
}

// ---- Sound

/** What he would call it in any music app. */
val ShapeKnob.word: String
    get() = when (this) {
        ShapeKnob.BRIGHT, ShapeKnob.TONE -> "Tone"
        ShapeKnob.START -> "Attack"
        ShapeKnob.LENGTH -> "Decay"
        ShapeKnob.WOBBLE -> "Vibrato"
        ShapeKnob.THICK -> "Unison"
        ShapeKnob.SLIDE -> "Glide"
        ShapeKnob.PITCH -> "Pitch"
    }

/** More attack is a slower start, and Tomo keeps how sharp it starts. So that one is shown from its other end. */
private val ShapeKnob.fromItsEnd get() = this == ShapeKnob.START

/** What that does, in a word or two. [value] is as it is kept. */
fun ShapeKnob.says(value: Float): String {
    val (less, more) = when (this) {
        ShapeKnob.BRIGHT, ShapeKnob.TONE -> "dark" to "bright"
        ShapeKnob.START -> "soft" to "sudden"
        ShapeKnob.LENGTH -> "short" to "long"
        ShapeKnob.PITCH -> "lower" to "higher"
        ShapeKnob.SLIDE -> return if (value <= AT_START) "no slide" else if (value < .5f) "a quick slide" else "a slow slide"
        ShapeKnob.WOBBLE -> return if (value <= AT_START) "no wobble" else if (value < .5f) "a little wobble" else "a lot of wobble"
        ShapeKnob.THICK -> return if (value <= AT_START) "one voice" else if (value < .5f) "a few voices" else "many voices"
    }
    return if (abs(value - start) <= AT_START) "as it was" else if (value < start) less else more
}

private const val AT_START = .004f

/** What he reaches for most. The rest waits under More. */
private val FIRST = listOf(ShapeKnob.BRIGHT, ShapeKnob.START, ShapeKnob.LENGTH)

@Composable
private fun Sound(page: TapePage, room: Dp, scroll: ScrollState) {
    val part = page.part
    // His own sounds are shaped on their page.
    if (page.kind == GroovePart.SAMPLES || page.holdsSound) {
        Quiet(if (page.holdsSound) "A recording keeps the sound it was recorded with." else "Each of your sounds has settings of its own.")
        if (page.kind == GroovePart.SAMPLES) ToSounds(page, Modifier.fillMaxWidth().height(60.dp))
        return
    }
    val own by page.model.own.state.collectAsState()
    val now = page.groove.of(part)
    val drums = page.kind == GroovePart.DRUMS
    val byFm1 = page.groove.isOnFm1(part)
    if (byFm1) Line("The FM-1 makes this sound, so Tomo can't shape it.", 15.sp, 600, Modifier.padding(vertical = 4.dp), Tomo.Mint)
    val names = if (drums) DrumVoice.entries.map(now::drumName) else emptyList()
    val drum = page.ui.trackDrum.takeIf { drums } ?: 0
    if (drums) Choices(
        (listOf("All") + names).mapIndexed { i, name -> Choice(name, spoken = if (i == 0) "All drums" else "Only $name") }, drum, page.model::shapeDrum,
        Modifier.fillMaxWidth().dim(byFm1), color = page.color, base = Tomo.Night, tall = 48.dp, textSize = 15.sp,
    )
    var more by remember(part) { mutableStateOf(false) }
    val knobs = ShapeKnob.of(page.kind)
    val shown = if (drums || more) knobs else FIRST
    val high = Modifier.height(each(room, 3, (if (drums) 98.dp + GAP else 50.dp) + GAP))
    for (knob in shown) key(knob) {
        val id = if (drum == 0) knob.id else knob.of(DrumVoice.entries[drum - 1])
        val value = now.own?.shape?.get(id) ?: knob.start
        fun turned(to: Float) = if (knob.fromItsEnd) 1 - to else to
        Slide(page, knob.word, knob.says(value), turned(value), { page.parts.shape(part, id, turned(it)) }, high, rest = turned(knob.start), spoken = "${knob.word} of ${if (drum == 0) page.name else names[drum - 1]}", enabled = !byFm1)
    }
    if (!drums && !more) return More("Vibrato, Unison, Glide and the rest") { more = true }
    // Opened by him, so he sees the first new one.
    if (more) LaunchedEffect(Unit) { scroll.animateScrollTo(scroll.maxValue) }
    val kept = page.model.own.keptOne(now.own)
    val changed = kept != null && page.model.own.changed(part)
    val worth = page.model.own.worthKeeping(part)
    val nothing = now.own == null || kept == null && now.isHisKit && now.own!!.shape.isEmpty()
    ButtonRow(Modifier.fillMaxWidth()) {
        SoftButton("Reset", { page.model.resetSound(part) }, Modifier.weight(1f).height(50.dp).dim(nothing || byFm1), textSize = 16.sp, under = if (changed) "back to ${kept!!.name}" else "as it was made", spoken = if (changed) "Reset to ${kept!!.name}" else "Reset the sound to how it was made")
        SoftButton(if (worth || kept == null) "Save sound" else "Saved", { if (worth) page.model.open(Sheet.KEEP_SOUND) }, Modifier.weight(1f).height(50.dp).dim(!worth || byFm1), fill = if (worth) Tomo.Gold else Tomo.Control, textSize = 16.sp, under = "for any song", spoken = "Save this sound, for any song")
    }
}

@Composable
private fun More(what: String, onMore: () -> Unit) = Pressable(onMore, LocalControl.current.let { back -> Modifier.fillMaxWidth().height(50.dp).drawBehind { drawPath(lozenge(0f, 0f, size.width, size.height), back) } }, spoken = "More: $what") {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        Line("More", 17.sp, 700)
        Line(what, 14.sp, 500, Modifier.weight(1f), Tomo.QuietText)
        Spacer(Modifier.size(12.dp).drawBehind { drawPath(pick(size.width / 2, size.height / 2, size.width * .5f, 180f), Tomo.QuietText) })
    }
}

// ---- Effects

/** How much there is after his first tap on a kind. */
private const val FIRST_DIRT = .45f

private fun FxKnob.says(value: Float): String {
    fun of(none: String, little: String, much: String) = if (value < .01f) none else if (value < .5f) little else much
    return when (this) {
        FxKnob.DIRT -> of("clean", "a little rough", "rough")
        FxKnob.WARMTH -> of("plain", "a little warm", "warm")
        FxKnob.ECHO -> of("no echo", "a little echo", "a lot of echo")
        else -> of("no room", "a small room", "a big room")
    }
}

@Composable
private fun Effects(page: TapePage, room: Dp) {
    val track = page.part.ordinal
    val sound = page.model.sound
    // A recording comes from the phone, whoever played it.
    val byFm1 = page.groove.isOnFm1(page.part) && !page.holdsSound
    if (byFm1) Line("The FM-1 makes this sound, so phone effects miss it.", 15.sp, 600, Modifier.padding(vertical = 4.dp), Tomo.Mint)
    val dirt = page.sound.trackFx(track, FxKnob.DIRT)
    // One tap is enough for a dirty sound. The slider says how much.
    Choices(
        listOf(Choice("Clean", spoken = "No distortion on ${page.name}")) + DirtKind.entries.map { Choice(it.word, spoken = "${it.word} on ${page.name}") }, if (dirt == 0f) 0 else page.sound.dirtKind(track).ordinal + 1,
        { pick ->
            if (!byFm1) {
                if (pick > 0) sound.setTrackFx(track, FxKnob.DIRT_KIND, DirtKind.entries[pick - 1].knob)
                if (pick == 0) sound.setTrackFx(track, FxKnob.DIRT, 0f) else if (dirt == 0f) sound.setTrackFx(track, FxKnob.DIRT, FIRST_DIRT)
            }
        },
        Modifier.fillMaxWidth().dim(byFm1), color = page.color, base = Tomo.Night, tall = 46.dp, textSize = 15.sp,
    )
    val high = Modifier.height(each(room, TRACK_KNOBS.size, 48.dp + GAP))
    for (knob in TRACK_KNOBS) page.sound.trackFx(track, knob).let { value ->
        Slide(page, knob.word, knob.says(value), value, { sound.setTrackFx(track, knob, it) }, high, spoken = "${knob.word} on ${page.name}", what = knob.idOn(track), enabled = !byFm1)
    }
    val moves by sound.moves.state.collectAsState()
    val these = TRACK_MOVES.map { it.idOn(track) }
    if (moves.hasAny(these)) MovesHelp(sound.moves, moves, these, Modifier.fillMaxWidth())
}

// ---- Track

/** What he does with the track itself. */
@Composable
private fun Itself(page: TapePage) {
    val part = page.part
    val high = Modifier.height(64.dp)
    ButtonRow(Modifier.fillMaxWidth()) {
        SoftButton("Rename", { page.model.open(Sheet.RENAME_TRACK) }, high.weight(1f), textSize = 17.sp, under = "your own name", spoken = "Rename ${page.name}")
        SoftButton("Copy", page.model::copyTrack, high.weight(1f), textSize = 17.sp, under = "one more like it", spoken = "Make a copy of ${page.name}")
    }
    ButtonRow(Modifier.fillMaxWidth()) {
        HoldButton("Hold to clear", page::erase, high.weight(1f).dim(!page.has(part)), textSize = 17.sp, under = "erase its notes")
        // The first five are always there.
        if (part.ordinal >= FIRST_PARTS) HoldButton("Hold to remove", { page.model.removeTrack(part) }, high.weight(1f), textSize = 17.sp, under = "take it out")
    }
    // The FM-1 has four tracks, for the first four.
    if (part.ordinal < GroovePart.SAMPLES.ordinal) PlayerRow(page, Modifier.fillMaxWidth())
    else if (part == GroovePart.SAMPLES) Quiet("Your sounds are on the Sample page and under your drums, too.")
}

/** The phone or the FM-1. The FM-1 can only play parts on firmwares that tell them apart. */
@Composable
private fun PlayerRow(page: TapePage, modifier: Modifier) = Column(modifier) {
    Line("Who plays it", 15.sp, 700, Modifier.padding(bottom = 4.dp), Tomo.QuietText)
    val part = page.part
    val wanted = page.groove.of(part).player
    val can = part in page.groove.fm1Channels
    val fm1 = when {
        can || wanted == PartPlayer.FM1 -> "FM-1"
        page.ui.fm1Ready -> "Not on this FM-1"
        else -> "No FM-1 plugged in"
    }
    Choices(
        listOf(Choice("Phone", spoken = "The phone plays ${page.name}"), Choice(fm1, spoken = if (can) "The FM-1 plays ${page.name}" else fm1)), if (wanted == PartPlayer.FM1) 1 else 0,
        { if (it == 0) page.parts.setPlayer(part, PartPlayer.PHONE) else if (can) page.parts.setPlayer(part, PartPlayer.FM1) },
        Modifier.fillMaxWidth(), base = Tomo.Night, color = if (wanted == PartPlayer.FM1) Tomo.Mint else Tomo.Chosen, tall = 48.dp,
    )
    // He wants the FM-1 to play it, but it cannot right now.
    if (wanted == PartPlayer.FM1 && !can) Line(
        if (page.ui.fm1Ready) "${page.ui.profile?.displayName} can't play tracks one by one, so the phone plays it." else "The phone plays it until the FM-1 is plugged in.",
        14.sp, 500, Modifier.padding(start = 6.dp, top = 4.dp), Tomo.QuietText,
    )
}

// ---- which instrument

/** The one source that asks for it. All of them are in assets/instruments-credits.txt. */
private const val CREDIT = "Wurlitzer: Greg Sullivan, CC BY 3.0, changed"

/** All sounds that the track can have, those he saved himself in front. A tap puts one in, and the music plays on. */
@Composable
private fun Instruments(page: TapePage, room: Dp) = Column(Modifier.fillMaxSize(), Arrangement.spacedBy(GAP)) {
    val part = page.part
    val own by page.model.own.state.collectAsState()
    val now = page.groove.of(part)
    val saved = own.like(page.kind)
    val sounds = PartSound.of(page.kind)
    val mine = page.model.own.keptOne(now.own)
    val byFm1 = page.groove.isOnFm1(part)
    val here = saved.indexOfFirst { it.id == now.own?.id }.takeIf { it >= 0 } ?: (saved.size + sounds.indexOf(now.sound))
    val color = if (byFm1) mix(page.color, Tomo.Night, .45f) else page.color
    val state = rememberLazyGridState()
    BoxWithConstraints(Modifier.fillMaxWidth().weight(1f)) {
        val across = if (maxWidth > 560.dp) 4 else 3
        LaunchedEffect(part, saved.size) { state.scrollToItem((here / across * across - across).coerceAtLeast(0)) }
        LazyVerticalGrid(GridCells.Fixed(across), Modifier.fillMaxSize(), state, verticalArrangement = Arrangement.spacedBy(6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(saved.size) { i -> Instrument(saved[i].name, i == here, color, his = true) { page.model.setPartSound(saved[i], part) } }
            items(sounds.size) { i -> Instrument(sounds[i].title, saved.size + i == here, color) { page.model.setPartSound(sounds[i], part) } }
        }
    }
    if (mine != null) Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
        SoftButton("Rename", { page.model.open(Sheet.RENAME_KEPT) }, Modifier.weight(1f).height(48.dp), textSize = 15.sp, glyph = Glyph.PEN, glyphSize = 15.dp, spoken = "Rename ${mine.name}")
        HoldButton("Hold to delete", { page.model.own.delete(mine.id) }, Modifier.weight(1f).height(48.dp), textSize = 15.sp)
    }
    val says = if (page.groove.opening == now.sound) "Opening ${now.soundName}. The music plays on." else if (byFm1) "The FM-1 plays this track, so the phone's sounds wait." else if (now.sound == PartSound.WURLITZER) CREDIT else null
    // Loading one that he saved changes the distortion too, and this brings both back.
    val back = part in own.back
    if (says != null || back) Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        Line(says ?: "${now.soundName} is in.", 14.sp, 500, Modifier.weight(1f), if (byFm1) Tomo.Mint else Tomo.QuietText)
        if (back) SoftButton("Undo", { page.model.takeSoundBack(part) }, Modifier.width(76.dp).height(48.dp), textSize = 15.sp, spoken = "Back to the sound from before")
    }
    if (page.kind == GroovePart.DRUMS) SoftButton(
        if (now.isHisKit) "Change its drums" else "Make your own kit", { if (!byFm1) page.model.kit.open(part) }, Modifier.fillMaxWidth().height(50.dp).dim(byFm1), textSize = 16.sp, under = "pick each drum yourself",
        spoken = if (now.isHisKit) "Change the drums of ${now.soundName}" else "Make your own kit from ${now.sound.title}",
    )
}

/** A plain tile. One that is [his] has a little of the track's color also while another one plays. */
@Composable
private fun Instrument(name: String, on: Boolean, color: Color, his: Boolean = false, onPick: () -> Unit) {
    val grain = LocalGrain.current
    val back = LocalControl.current
    Pressable(
        onPick, Modifier.fillMaxWidth().height(58.dp).semantics { selected = on }.drawWithCache {
            val shape = lozenge(0f, 0f, size.width, size.height)
            onDrawBehind { print(shape, if (on) color else if (his) mix(back, color, .3f) else back, grain.takeIf { on }) }
        },
        spoken = if (his) "$name, your own" else name,
    ) {
        Column(Modifier.fitsHeight(4.dp).padding(horizontal = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            (if (name.length > 12) name.inTwoLines() else listOf(name)).forEach { Line(it, 15.sp, 700, color = if (on) Tomo.Ink else Tomo.Text) }
        }
    }
}

/** "FM electric piano" becomes "FM electric" and "piano". */
internal fun String.inTwoLines(): List<String> {
    val spaces = indices.filter { this[it] == ' ' }
    val at = spaces.minByOrNull { abs(it - length / 2) } ?: return listOf(this)
    return listOf(substring(0, at), substring(at + 1))
}
