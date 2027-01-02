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
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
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
import com.emilioeh.tomo.audio.groove.PatternBook
import com.emilioeh.tomo.audio.groove.SWING
import com.emilioeh.tomo.audio.groove.SWINGS
import com.emilioeh.tomo.audio.groove.timing
import com.emilioeh.tomo.contracts.DrumVoice
import com.emilioeh.tomo.contracts.GrooveNote
import com.emilioeh.tomo.contracts.GroovePart
import com.emilioeh.tomo.contracts.GroovePattern
import com.emilioeh.tomo.contracts.GrooveTake
import com.emilioeh.tomo.contracts.KeyPlace
import com.emilioeh.tomo.contracts.PartPlayer
import com.emilioeh.tomo.contracts.Quantize
import com.emilioeh.tomo.contracts.QuantizeTo
import com.emilioeh.tomo.fxsample.word
import com.emilioeh.tomo.groove.FIRST_PARTS
import com.emilioeh.tomo.groove.PartNow
import com.emilioeh.tomo.groove.StepSize
import com.emilioeh.tomo.groove.color
import com.emilioeh.tomo.groove.count
import com.emilioeh.tomo.groove.shown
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
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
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

private val TABS = listOf(TrackTab.MIX to "Mix", TrackTab.SOUND to "Sound", TrackTab.EFFECTS to "Effects", TrackTab.TIMING to "Timing", TrackTab.TRACK to "Track")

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
                TrackTab.TIMING -> Timing(page, room, scroll)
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
private fun More(what: String, modifier: Modifier = Modifier.fillMaxWidth(), onMore: () -> Unit) = Pressable(onMore, LocalControl.current.let { back -> modifier.height(50.dp).drawBehind { drawPath(lozenge(0f, 0f, size.width, size.height), back) } }, spoken = "More: $what") {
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

// ---- Timing

/** What he reads on it. */
val QuantizeTo.word: String get() = when (this) { QuantizeTo.OFF -> "Off"; QuantizeTo.AUTO -> "Auto"; QuantizeTo.QUARTER -> "1/4"; QuantizeTo.EIGHTH -> "1/8"; QuantizeTo.SIXTEENTH -> "1/16" }

private val QuantizeTo.spoken get() = when (this) { QuantizeTo.OFF -> "Off, as you played it"; QuantizeTo.AUTO -> "Auto, to what you meant"; QuantizeTo.QUARTER -> "Quarter notes"; QuantizeTo.EIGHTH -> "Eighth notes"; QuantizeTo.SIXTEENTH -> "Sixteenth notes" }

private val Quantize.says get() = when {
    to == QuantizeTo.OFF -> "as you played it"
    strength == 0 -> "not at all"
    strength < 50 -> "a little closer"
    strength < 100 -> "nearly on the beat"
    else -> "right on the beat"
}

/** How its notes sit on the beat. What he played is always kept, so Off brings it back. */
@Composable
private fun Timing(page: TapePage, room: Dp, scroll: ScrollState) {
    if (page.holdsSound) return Quiet("A recording keeps the timing it was recorded with.")
    val now = page.groove.shown(page.part)
    val quantize = now.quantized
    val set = { to: Quantize -> page.parts.setQuantize(page.part, to) }
    val off = quantize.to == QuantizeTo.OFF
    val word = if (off) "as you played it" else if (quantize.to == QuantizeTo.AUTO) "onto the beat you meant" else "onto the beat"
    Row(Modifier.fillMaxWidth().height(58.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
        Column(Modifier.width(116.dp).fitsHeight(start = true).padding(start = 3.dp)) {
            Line("Quantize", 20.sp, 800)
            Line(if (off) "as you played it" else "onto the beat", 14.sp, 500, color = Tomo.QuietText)
        }
        Onto(now, page.color, Modifier.weight(1f).fillMaxHeight().padding(vertical = 2.dp).semantics { contentDescription = "Your notes, $word" })
    }
    Choices(
        QuantizeTo.entries.map { Choice(it.word, spoken = "Quantize ${page.name}: ${it.spoken}") }, quantize.to.ordinal, { set(quantize.copy(to = QuantizeTo.entries[it])) },
        Modifier.fillMaxWidth(), color = page.color, base = Tomo.Night, tall = 52.dp, textSize = 17.sp,
    )
    Slide(
        page, "Strength", quantize.says, quantize.strength / 100f, { set(quantize.copy(strength = (it * 100).roundToInt())) }, Modifier.height(each(room, 1, 58.dp + 52.dp + 50.dp + GAP * 3)),
        rest = 1f, spoken = "Strength of Quantize on ${page.name}", enabled = !off,
    )
    var more by remember(page.part) { mutableStateOf(false) }
    // Auto finds threes by itself.
    val sized = !off && quantize.to != QuantizeTo.AUTO
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
        SoftButton("Triplets", { if (sized) set(quantize.copy(triplets = !quantize.triplets)) }, Modifier.weight(if (more) 1f else .42f).height(50.dp).dim(!sized), on = quantize.triplets && sized, fill = if (quantize.triplets && sized) page.color else Tomo.Control, textSize = 16.sp, spoken = "Triplets, three notes where there are two")
        if (!more) More("Swing, Step size, Length", Modifier.weight(1f)) { more = true }
    }
    if (!more) return
    // What he asked for comes to the top.
    var top by remember { mutableIntStateOf(0) }
    LaunchedEffect(top) { if (top > 0) scroll.animateScrollTo(top) }
    Spacer(Modifier.onPlaced { top = it.positionInParent().y.roundToInt() })
    val groove = page.groove
    val wide = (SWINGS.endInclusive - SWINGS.start).toFloat()
    val swings = page.part in groove.swinging
    Slide(
        page, "Swing", if (groove.swing <= SWINGS.start) "straight" else "every second note comes late", ((groove.swing - SWINGS.start) / wide).toFloat(), { page.parts.setSwing(SWINGS.start + it * wide) },
        Modifier.height(56.dp), rest = ((SWING - SWINGS.start) / wide).toFloat(), spoken = "How much the song swings", shown = { "${((SWINGS.start + it * wide) * 100).roundToInt()}%" },
    )
    SoftButton(
        "Swing ${page.name}", { page.parts.letSwing(page.part, !swings) }, Modifier.fillMaxWidth().height(50.dp).dim(page.part !in groove.withNotes), on = swings, fill = if (swings) page.color else Tomo.Control,
        textSize = 16.sp, under = "the amount is the same for the whole song", spoken = "Swing ${page.name}",
    )
    Named("Step size", "how many steps a beat has")
    Choices(
        StepSize.entries.map { Choice(it.title, spoken = "Step size ${it.title}, ${it.count}", under = it.count) }, now.steps.ordinal, { page.parts.setSteps(StepSize.entries[it]) },
        Modifier.fillMaxWidth(), color = page.color, base = Tomo.Night, tall = 52.dp, textSize = 14.sp,
    )
    Named("Length", "then it goes round again")
    Choices(
        PatternBook.BARS.map { Choice(if (it == 1) "1 bar" else "$it bars", spoken = "${page.name} is ${if (it == 1) "1 bar" else "$it bars"} long") }, PatternBook.BARS.indexOf(now.bars), { page.parts.setBars(PatternBook.BARS[it]) },
        Modifier.fillMaxWidth(), color = page.color, base = Tomo.Night, tall = 50.dp,
    )
}

/** The real name of what stands under it, and what that means. */
@Composable
fun Named(name: String, word: String) = Row(Modifier.padding(start = 3.dp, top = 5.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
    Line(name, 17.sp, 700)
    Line(word, 15.sp, 500, color = Tomo.QuietText)
}

/** One bar of it: dashed where he played each note, and under that where it is heard. Without notes some others show what it does. */
@Composable
private fun Onto(now: PartNow, color: Color, modifier: Modifier) {
    val notes = remember(now.timing) {
        val timing = now.timing.notes.ifEmpty { GroovePattern(1, listOf(GrooveTake(SOME.map { GrooveNote(it, .5, place = KeyPlace(0)) }))).timing(now.swing, now.quantized).notes }
        val bar = timing.minOf { it.note.beat }.toInt() / 4 * 4.0
        // Several at once look like one.
        timing.map { one -> one.note.beat - bar to one.beat - bar }.filter { it.first in 0.0..< 4.0 }.sortedBy { it.first }
            .fold(emptyList<Pair<Double, Double>>()) { some, one -> if (some.isNotEmpty() && one.first - some.last().first < .2) some else some + one }.take(8)
    }
    Spacer(modifier.drawWithCache {
        val wide = size.width / 4
        val high = size.height * .28f
        val long = (notes.zipWithNext { a, b -> b.first - a.first }.minOrNull() ?: .5).coerceIn(.24, .5).toFloat() * wide * .86f
        val dash = Stroke(1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 2.5.dp.toPx())))
        val round = CornerRadius(high * .3f)
        val arrow = 1.8.dp.toPx()
        onDrawBehind {
            for (i in 0..16) {
                val strong = i % 4 == 0
                val thick = if (strong) 2.dp.toPx() else 1.dp.toPx()
                bar(if (strong) mix(Tomo.QuietText, Tomo.Bar, .3f) else mix(Tomo.Line, Tomo.Bar, .35f), (i * wide / 4 - thick / 2).coerceIn(0f, size.width - thick), 0f, thick, size.height, thick / 2)
            }
            for ((played, heard) in notes) {
                val from = played.toFloat() * wide
                // The very last one may go to the first beat of the next round, and stands at the end here.
                val to = (if (heard < played - 2) heard + 4 else if (heard > played + 2) heard - 4 else heard).toFloat() * wide
                val end = (to + long).coerceAtMost(size.width)
                drawRoundRect(Tomo.Text, Offset(from, 1.dp.toPx()), Size(minOf(long, size.width - from), high), round, style = dash)
                if (to < size.width - 3.dp.toPx()) drawRoundRect(color, Offset(to.coerceAtLeast(0f), size.height - high), Size(end - to.coerceAtLeast(0f), high), round)
                val shift = long * .4f
                val a = Offset(minOf(from + shift, size.width - arrow), high + 4.dp.toPx())
                val b = Offset((to + shift).coerceIn(arrow, size.width - arrow), size.height - high - 3.dp.toPx())
                drawLine(Tomo.Gold, a, b, arrow, StrokeCap.Round)
                val back = (a - b).let { it / it.getDistance().coerceAtLeast(1f) } * 5.dp.toPx()
                for (turn in listOf(.62f, -.62f)) drawLine(Tomo.Gold, b, b + Offset(back.x * cos(turn) - back.y * sin(turn), back.x * sin(turn) + back.y * cos(turn)), arrow, StrokeCap.Round)
            }
        }
    })
}

private val SOME = listOf(.1, .66, 1.58, 1.92, 2.86, 3.42)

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
