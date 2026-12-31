package com.emilioeh.tomo.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventTimeoutCancellationException
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.emilioeh.tomo.Over
import com.emilioeh.tomo.contracts.GroovePart
import com.emilioeh.tomo.groove.FormPicture
import com.emilioeh.tomo.groove.GrooveUi
import com.emilioeh.tomo.groove.PartForms
import com.emilioeh.tomo.groove.color
import com.emilioeh.tomo.groove.side
import com.emilioeh.tomo.live.LiveRoom
import com.emilioeh.tomo.live.staysUp
import com.emilioeh.tomo.tape.TapePage
import com.emilioeh.tomo.ui.parts.Pressable
import com.emilioeh.tomo.ui.parts.rememberTaffy
import com.emilioeh.tomo.ui.parts.taffyPath
import com.emilioeh.tomo.ui.theme.Glyph
import com.emilioeh.tomo.ui.theme.GlyphIcon
import com.emilioeh.tomo.ui.theme.Line
import com.emilioeh.tomo.ui.theme.LocalGrain
import com.emilioeh.tomo.ui.theme.LocalLessMotion
import com.emilioeh.tomo.ui.theme.Tomo
import com.emilioeh.tomo.ui.theme.bar
import com.emilioeh.tomo.ui.theme.disc
import com.emilioeh.tomo.ui.theme.fitsHeight
import com.emilioeh.tomo.ui.theme.mix
import com.emilioeh.tomo.ui.theme.pebble
import com.emilioeh.tomo.ui.theme.print
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

// His tracks, in one row right above the timeline and in the same place on every page. Put away, a thin line of their colors is left.

/** How high the row is. */
fun rowHigh(layout: Layout): Dp = when (layout) { Layout.UNFOLDED -> 62.dp; Layout.COVER -> 56.dp; Layout.COVER_SIDEWAYS -> 48.dp }

/**
 * How high the line is to the touch. What he sees of it is much thinner. Nothing else feels a finger here: a touch on the
 * strings plays at once, and one on the timeline holds the music, so neither may lie under it.
 */
fun lineHigh(layout: Layout): Dp = when (layout) { Layout.UNFOLDED -> 32.dp; Layout.COVER -> 30.dp; Layout.COVER_SIDEWAYS -> 28.dp }

/** How far away the row is, from 0 to 1, while it moves and after. */
class TracksRoom {
    internal val away = Animatable(0f)
    internal var most by mutableIntStateOf(0)
    internal var counts by mutableStateOf(false)

    /** In pixels, what the page has more of now than with the row there. To be read while things are laid out. */
    val spare: Int get() = if (counts) (away.value.coerceIn(0f, 1f) * most).roundToInt() else 0
}

/** Laid out as if the row were there, so that nothing in here moves when he puts it away. What is left over stays free at the foot. */
fun Modifier.asIfShown(spare: () -> Int): Modifier = layout { measurable, room ->
    val inside = measurable.measure(room.copy(minHeight = 0, maxHeight = (room.maxHeight - spare()).coerceAtLeast(0)))
    layout(inside.width, inside.height.coerceAtLeast(room.minHeight)) { inside.place(0, 0) }
}

/** Pads over strings. The pads take [share] of the height there is with the row, and the strings get all that is left. */
@Composable
fun PadsOverStrings(share: Float, spare: () -> Int, modifier: Modifier, pads: @Composable () -> Unit, strings: @Composable () -> Unit) =
    Layout(listOf(pads, strings), modifier) { (above, below), room ->
        val first = ((room.maxHeight - spare()) * share).roundToInt().coerceAtLeast(0)
        val some = above.single().measure(Constraints.fixed(room.maxWidth, first))
        val rest = below.single().measure(Constraints.fixed(room.maxWidth, (room.maxHeight - first).coerceAtLeast(0)))
        layout(room.maxWidth, room.maxHeight) {
            some.place(0, 0)
            rest.place(0, first)
        }
    }

/**
 * A tap picks a track, and every page is about it from then on. A tap on the picked one opens its options, and holding one mutes
 * it or brings it back. A swipe down puts the row away. In the mixer each name stands under its own slider, so there it stays:
 * [across] is how much of the width the sliders take.
 */
@Composable
fun TracksRow(page: TapePage, forms: PartForms, frame: State<Long>, layout: Layout, room: TracksRoom, across: Float = 1f, gap: Dp = 0.dp, /** Where he can pull it up into Live, and how far that is. */ live: LiveRoom? = null, liveFar: Dp = 0.dp) {
    val model = page.model
    val mixing = page.ui.mixer
    val hidden = page.ui.tracksHidden && !mixing
    val less = LocalLessMotion.current
    val density = LocalDensity.current
    val full = with(density) { rowHigh(layout).roundToPx() }
    val most = full - with(density) { lineHigh(layout).roundToPx() }
    SideEffect { room.most = most; room.counts = true }
    val scope = rememberCoroutineScope()
    val settle: suspend (Float) -> Unit = { to -> if (less) room.away.snapTo(to) else room.away.animateTo(to, spring(dampingRatio = .82f, stiffness = 520f)) }
    LaunchedEffect(hidden) { settle(if (hidden) 1f else 0f) }

    val away = room.away
    val rowThere by remember { derivedStateOf { away.value < .98f } }
    val lineThere by remember { derivedStateOf { away.value > .3f } }
    val lifts = if (live == null || hidden || mixing) null else { by: Float -> scope.launch { live.to(by / with(density) { liveFar.toPx() }) }; Unit }
    val lower = remember { intArrayOf(0) } // how far its top edge has come down, as it is laid out right now
    Box(
        Modifier.fillMaxWidth()
            .then(if (live == null) Modifier else Modifier.onGloballyPositioned { live.row = it.boundsInRoot() })
            .layout { measurable, all ->
                val high = full - (away.value.coerceIn(0f, 1f) * most).roundToInt()
                val inside = measurable.measure(Constraints.fixed(all.maxWidth, high))
                lower[0] = full - high
                layout(all.maxWidth, high) { inside.place(0, 0) }
            }
            .pullsDown(
                enabled = !hidden && !mixing,
                lower = { lower[0] },
                onPull = { by -> scope.launch { away.snapTo((by / most).coerceIn(0f, 1f)) } },
                onLift = lifts,
                onLifted = { speed -> if (live != null) { if (staysUp(live.up, speed / density.density, wasUp = false)) model.showLive() else scope.launch { live.settle(false, less) } } },
                onLetGo = { speed -> if (away.value > .45f || speed > FLING * density.density && away.value > .08f) model.showTracks(false) else scope.launch { settle(0f) } },
            ),
    ) {
        if (rowThere) Row(
            Modifier.layout { measurable, all ->
                val inside = measurable.measure(Constraints.fixed(all.maxWidth, full))
                layout(all.maxWidth, all.maxHeight) { inside.place(0, 0) }
            }.graphicsLayer { alpha = (1 - away.value * 2.4f).coerceIn(0f, 1f); clip = away.value > 0f },
            Arrangement.spacedBy(gap),
        ) {
            Cells(page, forms, frame, low = layout == Layout.COVER_SIDEWAYS, Modifier.weight(across).fillMaxHeight())
            if (across < 1f) Spacer(Modifier.weight(1 - across))
        }
        if (rowThere && !hidden && !mixing) Handle { model.showTracks(false) }
        if (lifts != null) LiveHandle(model::showLive)
        if (lineThere) TracksLine(page, forms, frame, layout, here = hidden, { model.showTracks(true) }, Modifier.matchParentSize().graphicsLayer { alpha = ((away.value - .4f) / .5f).coerceIn(0f, 1f) })
    }
}

/** Slower than this it was no swipe, in dp a second. */
private const val FLING = 380f

/**
 * One finger that pulls down. The tracks in the row feel every finger, too. So this looks first, and once the finger clearly goes
 * down, it is a pull and no tap any more. A quick tap that slips a little stays a tap. [onPull] hears how far it is by now, in
 * pixels, and [onLetGo] how fast it went at the end. The row sinks under the finger, and [lower] is how far.
 * With [onLift] it can be pulled up just as well, and then these two hear about it: how far up, and how fast upwards at the end.
 */
private fun Modifier.pullsDown(enabled: Boolean, lower: () -> Int, onPull: (Float) -> Unit, onLift: ((Float) -> Unit)? = null, onLifted: (Float) -> Unit = {}, onLetGo: (Float) -> Unit): Modifier = if (!enabled) this else composed {
    val pull by rememberUpdatedState(onPull)
    val letGo by rememberUpdatedState(onLetGo)
    val lift by rememberUpdatedState(onLift)
    val lifted by rememberUpdatedState(onLifted)
    pointerInput(Unit) {
        val slop = viewConfiguration.touchSlop * 1.8f
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            val from = Offset(down.position.x, down.position.y + lower())
            var pulls = false
            var lifts = false
            val speed = VelocityTracker()
            var ended = false
            try {
                while (true) {
                    val one = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id } ?: break
                    val at = Offset(one.position.x, one.position.y + lower())
                    speed.addPosition(one.uptimeMillis, at)
                    val way = at - from
                    if (!pulls && !lifts) {
                        if (!one.pressed || abs(way.x) > slop && abs(way.x) >= abs(way.y)) return@awaitEachGesture
                        pulls = way.y > slop
                        lifts = lift != null && way.y < -slop
                    }
                    if (!pulls && !lifts) continue
                    one.consume()
                    if (!one.pressed) break
                    if (lifts) lift?.invoke((-way.y - slop).coerceAtLeast(0f)) else pull((way.y - slop).coerceAtLeast(0f))
                }
                ended = true
            } finally {
                // Also when Android takes the finger away.
                if (pulls) letGo(if (ended) speed.calculateVelocity().y else 0f)
                if (lifts) lifted(if (ended) -speed.calculateVelocity().y else 0f)
            }
        }
    }
}

/** Says that the row can be pulled down. A screen reader finds a plain button here. */
@Composable
private fun BoxScope.Handle(onHide: () -> Unit) = Spacer(
    Modifier.align(Alignment.TopCenter).size(48.dp, 9.dp)
        .semantics {
            role = Role.Button
            contentDescription = "Hide the tracks"
            onClick { onHide(); true }
        }
        .drawBehind { bar(mix(Tomo.Line, Tomo.QuietText, .25f), size.width / 2 - 12.dp.toPx(), 2.dp.toPx(), 24.dp.toPx(), 2.5.dp.toPx(), 1.25.dp.toPx()) },
)

/** For a screen reader, which cannot pull. */
@Composable
private fun BoxScope.LiveHandle(onLive: () -> Unit) = Spacer(
    Modifier.align(Alignment.TopEnd).size(48.dp, 9.dp).semantics {
        role = Role.Button
        contentDescription = "Live: your tracks as big shapes"
        onClick { onLive(); true }
    },
)

@Composable
private fun Cells(page: TapePage, forms: PartForms, frame: State<Long>, low: Boolean, modifier: Modifier) {
    val groove = page.groove
    val tracks = groove.tracks
    val mixing = page.ui.mixer
    val adds = groove.canAdd && !mixing
    val places = tracks.size + if (adds || mixing) 1 else 0
    val taffy = rememberTaffy(tracks.indexOf(page.part).coerceAtLeast(0))
    val color = page.color
    val ring = page.recording
    val shape = remember { Path() }
    val grain = LocalGrain.current
    Row(
        modifier.drawBehind {
            drawRoundRect(Tomo.Bar, cornerRadius = CornerRadius(20.dp.toPx()))
            val each = size.width / places
            val edge = 3.dp.toPx()
            val top = 2 * edge // the handle stands over it
            taffyPath(each * (taffy.lead.value + .5f), each * (taffy.tail.value + .5f), top, each - 2 * asideOf(places).toPx(), size.height - top - edge, cornerOf(places).toPx(), shape)
            if (ring) drawPath(shape, Tomo.Record, style = Stroke(5.dp.toPx()))
            print(shape, color, grain)
        },
    ) {
        for (part in tracks) key(part) { Track(page, forms, part, frame, ring, low, tight = places > 7, Modifier.weight(1f).fillMaxHeight()) }
        // The slider at the end is that of the whole song.
        if (mixing) Column(Modifier.weight(1f).fillMaxHeight(), Arrangement.Center, Alignment.CenterHorizontally) { Line("All", 17.sp, 800, color = Tomo.Gold) }
        val open = page.ui.over == Over.ADD
        if (adds) Pressable({ if (open) page.model.closeOver() else page.model.openAdd() }, Modifier.weight(1f).fillMaxHeight().semantics { selected = open }, spoken = "Add a track") {
            PictureAndName(low, "Add", Tomo.QuietText, places > 7) { GlyphIcon(Glyph.PLUS, 15.dp, Tomo.QuietText, Tomo.Bar) }
        }
    }
}

/** Side by side where the row is low. */
@Composable
private fun PictureAndName(low: Boolean, name: String, ink: Color, tight: Boolean, picture: @Composable () -> Unit) {
    val word = @Composable { Line(name, if (tight) 12.sp else 14.sp, 700, color = ink) }
    // Many names have no room beside their pictures.
    if (low && !tight) Row(Modifier.padding(horizontal = 6.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) { picture(); word() }
    else Column(Modifier.fitsHeight(3.dp).padding(start = 1.5.dp, end = 1.5.dp, top = 5.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.height(25.dp), Alignment.Center) { picture() }
        word()
    }
}

@Composable
private fun Track(page: TapePage, forms: PartForms, part: GroovePart, frame: State<Long>, ring: Boolean, low: Boolean, tight: Boolean, modifier: Modifier) {
    val groove = page.groove
    val name = groove.name(part)
    val own = groove.color(part)
    val on = part == page.part
    val full = page.has(part)
    val quiet = page.tape.now.isQuiet(part.ordinal)
    val onFm1 = groove.isOnFm1(part)
    val muted = page.tape.now.loops[part.ordinal].muted
    val state = listOfNotNull(if (on && ring) "Recording" else if (!full) "Empty" else if (muted) "Muted" else if (quiet) "Left out" else null, if (onFm1) "Played by the FM-1" else null).joinToString(", ").ifEmpty { null }
    val ink = if (on) Tomo.Ink else if (full) Tomo.Text else Tomo.QuietText
    Pressable(
        { page.model.tapPart(part) }, modifier.semantics { selected = on }, spoken = if (on) "$name, options" else name, state = state,
        onHold = if (full) ({ page.parts.setMuted(part, !muted) }) else null, holdWord = if (muted) "Unmute $name" else "Mute $name",
    ) {
        PictureAndName(low, name, if (quiet && full) mix(ink, if (on) own else Tomo.Bar, .4f) else ink, tight) {
            MiniForm(forms, part, frame, full || (on && ring), muted && full, if (on) Tomo.Ink else if (full) own else Tomo.QuietText, if (on) own else Tomo.Bar, quiet, if (onFm1) (if (on) Tomo.Ink else Tomo.Mint) else null)
        }
    }
}

/** Around long names in narrow places, rounder corners would cut into the words, and more air would shorten them. */
private fun cornerOf(places: Int) = if (places > 7) 10.dp else 16.dp
private fun asideOf(places: Int) = if (places > 7) 1.dp else 3.dp

/** Alive while it plays, dotted while it is empty, and crossed out while it is muted. */
@Composable
private fun MiniForm(forms: PartForms, part: GroovePart, frame: State<Long>, full: Boolean, crossed: Boolean, color: Color, behind: Color, quiet: Boolean, dot: Color?) {
    val picture = remember { FormPicture(16) }
    Spacer(Modifier.size(34.dp, 25.dp).drawWithCache {
        val empty = pebble(part.side, part.ordinal * 3f + 1, size.width / 2, size.height / 2, size.height * .74f, size.height * .86f)
        val dots = Stroke(1.8.dp.toPx(), cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(.6.dp.toPx(), 4.dp.toPx())))
        val ink = if (quiet) mix(color, behind, .55f) else color
        val reach = Offset(size.height * .52f, -size.height * .4f)
        onDrawBehind {
            if (full) {
                frame.value
                val z = size.height * .94f * forms[part].size.coerceIn(.6f, 1.12f)
                picture.draw(this, forms[part].form, size.width / 2, size.height / 2, z, z, ink)
            } else {
                drawPath(empty, color, style = dots)
            }
            if (crossed) {
                drawLine(behind, center - reach, center + reach, 6.dp.toPx(), StrokeCap.Round)
                drawLine(if (behind == Tomo.Bar) Tomo.Text else Tomo.Ink, center - reach, center + reach, 2.4.dp.toPx(), StrokeCap.Round)
            }
            if (dot != null) disc(dot, size.width * .06f, size.height * .2f, 3.5.dp.toPx())
        }
    })
}

// ---- put away

/**
 * What is left of the row: a piece in the color of each track, and the picked one is the thick one. A tap or a swipe up brings the
 * row back. Sliding along it, or resting on it, shows the names over his finger, and where he lets go is what he picks.
 */
@Composable
private fun TracksLine(page: TapePage, forms: PartForms, frame: State<Long>, layout: Layout, here: Boolean, onShow: () -> Unit, modifier: Modifier) {
    val groove = page.groove
    val tracks = groove.tracks
    var under by remember { mutableStateOf<Int?>(null) }
    val show by rememberUpdatedState(onShow)
    val pick by rememberUpdatedState { i: Int -> tracks.getOrNull(i)?.let { if (it != page.part) page.model.tapPart(it) } }
    val count by rememberUpdatedState(tracks.size)
    val touch = if (!here) Modifier else Modifier
        .pointerInput(Unit) {
            fun at(x: Float) = (x / size.width * count).toInt().coerceIn(0, count - 1)
            awaitEachGesture {
                val down = awaitFirstDown()
                down.consume()
                val slop = viewConfiguration.touchSlop
                var last: PointerInputChange = down
                try {
                    // First, which of the three it is.
                    var slides = false
                    while (!slides) {
                        val left = REST_MS - (last.uptimeMillis - down.uptimeMillis)
                        val event = try {
                            withTimeout(left.coerceAtLeast(1)) { awaitPointerEvent() }
                        } catch (_: PointerEventTimeoutCancellationException) {
                            slides = true
                            break
                        }
                        last = event.changes.firstOrNull { it.id == down.id } ?: return@awaitEachGesture
                        last.consume()
                        val moved = last.position - down.position
                        when {
                            !last.pressed -> return@awaitEachGesture show()
                            abs(moved.x) > slop && abs(moved.x) >= abs(moved.y) -> slides = true
                            moved.y < -slop -> {
                                show()
                                while (last.pressed) last = awaitPointerEvent().changes.onEach { it.consume() }.firstOrNull { it.id == down.id } ?: break
                                return@awaitEachGesture
                            }
                        }
                    }
                    under = at(last.position.x)
                    while (last.pressed) {
                        last = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: return@awaitEachGesture
                        last.consume()
                        under = at(last.position.x)
                    }
                    pick(under!!)
                } finally {
                    under = null
                }
            }
        }
        .semantics {
            role = Role.Button
            contentDescription = "Show the tracks. ${page.name} is picked"
            onClick { show(); true }
            customActions = tracks.filter { it != page.part }.map { CustomAccessibilityAction("Pick ${groove.name(it)}") { page.model.tapPart(it); true } }
        }
    val chosen = under ?: tracks.indexOf(page.part)
    val ring = page.recording
    val grain = LocalGrain.current
    Box(modifier.then(touch)) {
        Spacer(Modifier.matchParentSize().drawWithCache {
            val each = size.width / tracks.size
            val aside = 3.dp.toPx()
            val thin = 5.dp.toPx()
            val thick = 12.dp.toPx()
            fun piece(i: Int, high: Float) = Path().apply { addRoundRect(androidx.compose.ui.geometry.RoundRect(i * each + aside, (size.height - high) / 2, (i + 1) * each - aside, (size.height + high) / 2, CornerRadius(minOf(high / 2, 5.dp.toPx())))) }
            val pieces = tracks.mapIndexed { i, part ->
                val quiet = !page.has(part) || page.tape.now.isQuiet(part.ordinal)
                Triple(piece(i, if (i == chosen) thick else thin), mix(groove.color(part), Tomo.Night, if (i == chosen) 0f else if (quiet) .72f else .4f), i == chosen)
            }
            onDrawBehind {
                for ((path, color, on) in pieces) {
                    if (on && ring) drawPath(path, Tomo.Record, style = Stroke(4.dp.toPx()))
                    print(path, color, grain.takeIf { on })
                }
            }
        })
        under?.let { NamesOver(page, groove, forms, frame, it, rowHigh(layout)) }
    }
}

/** So long he may rest on the line before it counts as wanting the names. */
private const val REST_MS = 220L

/** Over his finger while he slides along the line. It takes no touch, and what lies under it stays as it is. */
@Composable
private fun NamesOver(page: TapePage, groove: GrooveUi, forms: PartForms, frame: State<Long>, at: Int, high: Dp) {
    val color = groove.color(groove.tracks[at])
    val low = high < 50.dp
    Row(
        Modifier.layout { measurable, all ->
            val inside = measurable.measure(Constraints.fixed(all.maxWidth, high.roundToPx()))
            layout(all.maxWidth, all.maxHeight) { inside.place(0, -inside.height - 6.dp.roundToPx()) }
        }.drawBehind {
            val round = CornerRadius(20.dp.toPx())
            drawRoundRect(mix(Tomo.Control, Tomo.Line, .55f), cornerRadius = round)
            drawRoundRect(mix(Tomo.Line, Tomo.QuietText, .3f), cornerRadius = round, style = Stroke(1.5.dp.toPx()))
            val each = size.width / groove.tracks.size
            val edge = 3.dp.toPx()
            val aside = asideOf(groove.tracks.size).toPx()
            drawRoundRect(color, Offset(at * each + aside, edge), androidx.compose.ui.geometry.Size(each - 2 * aside, size.height - 2 * edge), CornerRadius(cornerOf(groove.tracks.size).toPx()))
        },
    ) {
        groove.tracks.forEachIndexed { i, part ->
            val on = i == at
            val full = page.has(part)
            Box(Modifier.weight(1f).fillMaxHeight(), Alignment.Center) {
                PictureAndName(low, groove.name(part), if (on) Tomo.Ink else Tomo.Text, groove.tracks.size > 7) {
                    MiniForm(forms, part, frame, full, full && page.tape.now.loops[part.ordinal].muted, if (on) Tomo.Ink else if (full) groove.color(part) else Tomo.QuietText, if (on) color else Tomo.Control, page.tape.now.isQuiet(part.ordinal), null)
                }
            }
        }
    }
}
