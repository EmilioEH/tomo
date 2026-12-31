package com.emilioeh.tomo.live

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventTimeoutCancellationException
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.emilioeh.tomo.audio.fx.levelOf
import com.emilioeh.tomo.contracts.GroovePart
import com.emilioeh.tomo.groove.FormPicture
import com.emilioeh.tomo.groove.LettersRow
import com.emilioeh.tomo.groove.PartForms
import com.emilioeh.tomo.groove.color
import com.emilioeh.tomo.groove.side
import com.emilioeh.tomo.tape.TapePage
import com.emilioeh.tomo.tape.beatsIn
import com.emilioeh.tomo.ui.Layout
import com.emilioeh.tomo.ui.Page
import com.emilioeh.tomo.ui.PlayButton
import com.emilioeh.tomo.ui.being.rememberFrames
import com.emilioeh.tomo.ui.parts.Pressable
import com.emilioeh.tomo.ui.theme.Glyph
import com.emilioeh.tomo.ui.theme.Line
import com.emilioeh.tomo.ui.theme.LocalGrain
import com.emilioeh.tomo.ui.theme.LocalLessMotion
import com.emilioeh.tomo.ui.theme.LocalSizes
import com.emilioeh.tomo.ui.theme.Tomo
import com.emilioeh.tomo.ui.theme.bar
import com.emilioeh.tomo.ui.theme.disc
import com.emilioeh.tomo.ui.theme.drawWord
import com.emilioeh.tomo.ui.theme.glyph
import com.emilioeh.tomo.ui.theme.lozenge
import com.emilioeh.tomo.ui.theme.mix
import com.emilioeh.tomo.ui.theme.oneLine
import com.emilioeh.tomo.ui.theme.pebble
import com.emilioeh.tomo.ui.theme.words
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

// Live: his tracks as big shapes around the one Tomo. He pulls their row up into it, and pulls it down to go back.

/** How far up it is, from 0 to 1. The row, the shapes and Tomo all go by it, so they move as one under his finger. */
class LiveRoom(open: Boolean) {
    internal val way = Animatable(if (open) 1f else 0f)
    val up: Float get() = way.value.coerceIn(0f, 1f)

    /** Something of it can be seen. */
    val there by derivedStateOf { way.value > 0f }

    /** Nothing of the page can be seen any more. */
    val full by derivedStateOf { way.value >= .999f }

    /** The row of tracks on the screen, where the shapes come from. */
    var row by mutableStateOf<Rect?>(null)

    suspend fun settle(open: Boolean, less: Boolean) { if (less) way.snapTo(if (open) 1f else 0f) else way.animateTo(if (open) 1f else 0f, spring(dampingRatio = .9f, stiffness = 260f)) }
    suspend fun to(up: Float) = way.snapTo(up.coerceIn(0f, 1f))
}

/** Slower than this it was no swipe, in dp a second. */
const val LIVE_FLING = 420f

/** He lets go [up] so far, and so fast upwards, in dp a second. */
fun staysUp(up: Float, speed: Float, wasUp: Boolean): Boolean = if (abs(speed) > LIVE_FLING) speed > 0 else up > if (wasUp) .72f else .34f

/** What one shape looks like right now. */
private class LiveShape {
    var loud = -1f
        private set
    var out = 0f
        private set
    private var speed = 0f

    fun step(dt: Float, toLoud: Float, toOut: Boolean) {
        if (loud < 0) return stand(toLoud, toOut)
        speed += ((toLoud - loud) * 420 - speed * 26) * dt
        loud += speed * dt
        out += ((if (toOut) 1f else 0f) - out) * (1 - exp(-dt * 12))
    }

    fun stand(toLoud: Float, toOut: Boolean) {
        loud = toLoud
        speed = 0f
        out = if (toOut) 1f else 0f
    }
}

/** What a finger does to a shape. */
private enum class Touch { DOWN, SLIDES, HOLDS }

/** Everything of Live but Tomo, which is the same one as everywhere and lies over it. [plan] is where things are, inside [bars]. */
@Composable
fun LiveScreen(page: TapePage, room: LiveRoom, plan: LivePlan, forms: PartForms, beat: State<Long>, night: Color, modifier: Modifier, tips: @Composable ColumnScope.() -> Unit) {
    val model = page.model
    val groove = page.groove
    val tape = page.tape.now
    val tracks = groove.tracks
    val less = LocalLessMotion.current
    val moves by model.sound.moves.state.collectAsState()
    val shapes = remember { List(GroovePart.entries.size) { LiveShape() } }
    // The sound answers a moment later, so a shape goes with the finger until then.
    val fingers = remember { mutableStateMapOf<GroovePart, Float>() }
    val touches = remember { mutableStateMapOf<GroovePart, Touch>() }
    fun loud(part: GroovePart): Float = fingers[part] ?: levelOf(part.ordinal).let { if (tape.playing && it in moves.moves) model.sound.moves.now(it) else null } ?: tape.loops[part.ordinal].volume
    val step by rememberUpdatedState { dt: Float -> for (part in tracks) shapes[part.ordinal].step(dt, loud(part), if (part in fingers) false else page.has(part) && tape.isQuiet(part.ordinal)) }
    val frame = rememberFrames { seconds -> val some = (seconds / .012f).toInt().coerceIn(1, 8); repeat(some) { step(min(seconds, .1f) / some) } }
    if (less) for (part in tracks) shapes[part.ordinal].stand(loud(part), page.has(part) && tape.isQuiet(part.ordinal) && part !in fingers)

    // Tomo turns round when the others drop out, and jumps when they are back.
    val turns = tape.turnIsOn
    val turned = remember { booleanArrayOf(false) }
    LaunchedEffect(turns) {
        if (turns != turned[0] && !less) model.being.run { if (turns) spin() else bounce(1f) }
        turned[0] = turns
    }

    val density = LocalDensity.current.density
    var corner by remember { mutableStateOf(Offset.Zero) }
    val scope = rememberCoroutineScope()
    val open = plan.layout == Layout.UNFOLDED
    val back = { scope.launch { room.settle(true, less) }; model.closeOver() }
    val pulling = Modifier.pullsBack(
        onPull = { by -> scope.launch { room.to(1 - by / (plan.pull * density)) } },
        onLetGo = { speed -> if (staysUp(room.up, -speed / density, wasUp = true)) scope.launch { room.settle(true, less) } else model.closeOver() },
    )
    Box(
        Modifier.fillMaxSize().drawBehind {
            val dark = (room.up * 1.7f).coerceAtMost(1f)
            val top = corner.y + plan.top * density - 2 * density
            drawRect(night, Offset(0f, top), Size(size.width, size.height - top), alpha = dark)
            if (plan.handleBeside) drawRect(night, Offset(corner.x + plan.toolsFrom * density - 5 * density, 0f), Size(size.width, top), alpha = dark)
        }.then(modifier).onGloballyPositioned { corner = it.positionInRoot() },
    ) {
        // All that is under the tabs feels a pull, so that he needn't aim. The shapes lie over it.
        Box(Modifier.fillMaxSize().padding(top = plan.top.dp).then(pulling))
        Handle(page, plan, room, pulling, back)
        Picture(page, room, plan, forms, beat, frame, shapes, touches, corner)
        tracks.forEachIndexed { i, part -> key(part) { ShapeTouch(page, part, plan.place(i), room, touches, fingers, less) } }
        if (groove.canAdd) plan.place(tracks.size).let { at ->
            Pressable(model::openAdd, Modifier.offset((at.x - 32).dp, (at.y - 32).dp).size(64.dp), spoken = "Add a track") {}
        }
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().graphicsLayer { alpha = (room.up * 2 - 1).coerceIn(0f, 1f); translationY = (1 - room.up) * 24 * density }) { Foot(page, plan) }
        // Whatever he should know stands where it does on every page.
        Column(Modifier.fillMaxWidth().padding(top = (plan.top + 2).dp, start = if (open) 12.dp else 6.dp, end = if (open) 12.dp else 6.dp)) { tips() }
    }
}

/** What he pulls down. A tap does the same. */
@Composable
private fun Handle(page: TapePage, plan: LivePlan, room: LiveRoom, pulling: Modifier, back: () -> Unit) {
    val where = if (page.ui.page == Page.PLAY) "the pads" else page.ui.page.word
    val fit = if (plan.handleBeside) Modifier.offset(plan.toolsFrom.dp, 0.dp).padding(end = 0.dp).fillMaxWidth() else Modifier.offset(0.dp, plan.top.dp).fillMaxWidth()
    Box(fit.then(pulling).graphicsLayer { alpha = (room.up * 2 - 1).coerceIn(0f, 1f) }, Alignment.TopCenter) {
        val wide = Modifier.width(230.dp).height(48.dp)
        Pressable(back, if (plan.handleBeside) wide.align(Alignment.TopStart) else wide, spoken = "Back to $where") {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Spacer(Modifier.size(44.dp, 5.dp).drawBehind { bar(mix(Tomo.Line, Tomo.QuietText, .25f), 0f, 0f, size.width, size.height, size.height / 2) })
                Line("Pull down for $where", 14.sp, 600, color = Tomo.QuietText)
            }
        }
    }
}

/** All shapes in one picture. Each flies from its place in the row to its place on the stage. */
@Composable
private fun BoxScope.Picture(page: TapePage, room: LiveRoom, plan: LivePlan, forms: PartForms, beat: State<Long>, frame: State<Long>, shapes: List<LiveShape>, touches: Map<GroovePart, Touch>, corner: Offset) {
    val groove = page.groove
    val tracks = groove.tracks
    val adds = groove.canAdd
    val measurer = rememberTextMeasurer()
    val grain = LocalGrain.current
    val picture = remember { FormPicture(56) }
    val sizes = LocalSizes.current
    Spacer(Modifier.matchParentSize().drawWithCache {
        val wide = plan.shapeWide.dp.toPx()
        val high = plan.shapeHigh.dp.toPx()
        val big = if (plan.layout == Layout.UNFOLDED) 23.sp else 21.sp
        fun name(part: GroovePart, ink: Color): TextLayoutResult = measurer.oneLine(groove.name(part), words(sizes.words(big), 800, ink), wide * .72f)
        val inside = tracks.map { name(it, Tomo.Ink) }
        val outside = tracks.map { name(it, Tomo.QuietText) }
        val homes = tracks.map { part -> pebble(part.side, part.ordinal * 3f + 1, 0f, 0f, wide * .8f, high * .8f) }
        val line = Stroke(2.dp.toPx(), cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(.7.dp.toPx(), 6.dp.toPx())))
        val ring = 11.dp.toPx()
        val small = 24.dp.toPx()
        onDrawBehind {
            frame.value
            beat.value
            val up = room.up
            if (up <= 0f) return@onDrawBehind
            turnRing(page, plan)
            val row = room.row
            val count = tracks.size + if (adds) 1 else 0
            tracks.forEachIndexed { i, part ->
                val to = plan.place(i)
                val goal = Offset(to.x.dp.toPx(), to.y.dp.toPx())
                val from = if (row == null) goal else Offset(row.left - corner.x + row.width / count * (i + .5f), row.top - corner.y + row.height * .38f)
                // They leave one after the other, and all land together.
                val go = ((up - .03f * i) / (1 - .03f * i)).coerceIn(0f, 1f)
                val x = from.x + (goal.x - from.x) * go
                val y = from.y + (goal.y - from.y) * go
                val shape = shapes[part.ordinal]
                val color = groove.color(part)
                val touch = touches[part]
                val full = page.has(part)
                val ready = ((up - .55f) / .45f).coerceIn(0f, 1f)
                if (!full || shape.out > .01f) translated(x, y, small / (wide * .8f) + (1 - small / (wide * .8f)) * go) {
                    drawPath(homes[i], mix(color, Tomo.Night, if (full) .45f else .3f), alpha = ready * if (full) shape.out else 1f, style = line)
                }
                if (full) {
                    // As loud as it is, and it moves with its own notes. One that is out melts into a flat, dim puddle.
                    val much = LEAST + (1 - LEAST) * shape.loud.coerceIn(0f, 1f)
                    val alive = 1 + (forms[part].size.coerceIn(.7f, 1.15f) - 1) * .55f
                    val inn = 1 - shape.out
                    val w = small + ((wide * (much * alive * inn + .74f * shape.out)) - small) * go
                    val h = small + ((high * (much * alive * inn + .3f * shape.out)) - small) * go
                    val low = high * .17f * shape.out * go
                    if (touch != null) picture.draw(this, forms[part].form, x, y + low, w + ring, h + ring, if (touch == Touch.DOWN) mix(color, Tomo.Night, .5f) else Tomo.Gold)
                    picture.draw(this, forms[part].form, x, y + low, w, h, mix(color, Tomo.Night, .58f * shape.out), grain)
                }
                val quiet = if (full) shape.out else 1f
                if (ready > 0) {
                    if (quiet < .5f) drawWord(inside[i], x, y, Tomo.Ink.copy(alpha = ready * (1 - 2 * quiet)))
                    else drawWord(outside[i], x, y - high * (if (full) .1f else 0f), Tomo.Text.copy(alpha = ready * (2 * quiet - 1) * .8f))
                }
            }
            if (adds) plan.place(tracks.size).let {
                val goal = Offset(it.x.dp.toPx(), it.y.dp.toPx())
                val ready = ((up - .55f) / .45f).coerceIn(0f, 1f)
                if (ready > 0) {
                    drawCircle(mix(Tomo.QuietText, Tomo.Night, .4f), 27.dp.toPx(), goal, alpha = ready, style = line)
                    glyph(Glyph.PLUS, goal.x, goal.y, 15.dp.toPx(), mix(Tomo.Night, Tomo.QuietText, ready), Tomo.Night)
                }
            }
        }
    })
}

private inline fun DrawScope.translated(x: Float, y: Float, much: Float, draw: DrawScope.() -> Unit) {
    drawContext.canvas.save()
    drawContext.canvas.translate(x, y)
    drawContext.canvas.scale(much, much)
    draw()
    drawContext.canvas.restore()
}

/** Around Tomo, in gold: it closes until his turn begins, and opens again until everyone is back. */
private fun DrawScope.turnRing(page: TapePage, plan: LivePlan) {
    val tape = page.tape.now
    val turn = tape.turn ?: return
    val at = (tape.beatsIn(page.time.tape.doubleValue) ?: return) + tape.zeroBeat
    val full = (if (at < turn.from) 1 - (turn.from - at) / 4 else (turn.until - at) / 4).toFloat().coerceIn(0f, 1f)
    val tomo = plan.tomo(1f)
    val r = tomo.big.dp.toPx() * .5f
    val middle = Offset(tomo.x.dp.toPx(), tomo.y.dp.toPx())
    drawCircle(mix(Tomo.Gold, Tomo.Night, .75f), r, middle, style = Stroke(3.dp.toPx()))
    drawArc(Tomo.Gold, -90f, 360 * full, false, middle - Offset(r, r), Size(2 * r, 2 * r), style = Stroke(3.5.dp.toPx(), cap = StrokeCap.Round))
}

/** So small is a shape that makes no sound. He can still take hold of it. */
private const val LEAST = .4f

/** What he feels of one shape: a tap brings it in or takes it out, a slide is how loud, and as long as he holds it there is only this one. */
@Composable
private fun ShapeTouch(page: TapePage, part: GroovePart, at: Place, room: LiveRoom, touches: MutableMap<GroovePart, Touch>, fingers: MutableMap<GroovePart, Float>, less: Boolean) {
    val model = page.model
    val live = model.live
    val name = page.groove.name(part)
    val loop = page.tape.now.loops[part.ordinal]
    val full = page.has(part)
    val out = page.tape.now.isQuiet(part.ordinal)
    val haptics = LocalHapticFeedback.current
    val tap by rememberUpdatedState {
        // With nothing in it there is nothing to bring in, so he gets what he needs for that.
        if (!live.tap(part)) { model.groove.choose(part); model.openPage(Page.PLAY) }
    }
    val before = fingers[part]
    if (before != null && part !in touches && abs(before - loop.volume) < .01f) LaunchedEffect(loop.volume) { fingers -= part }
    val wide = minOf(at.wide - 4, at.high * 1.4f)
    val high = at.high - 4
    Box(
        Modifier.offset((at.x - wide / 2).dp, (at.y - high / 2).dp).size(wide.dp, high.dp)
            .semantics {
                role = Role.Button
                contentDescription = name
                stateDescription = if (!full) "Empty" else if (out) "Out" else "In, loudness ${(loop.volume * 100).roundToInt()} percent"
                onClick(if (!full) "Play something on it" else if (out) "Bring it in" else "Take it out") { tap(); true }
                if (full) customActions = listOf(
                    CustomAccessibilityAction("Louder") { live.slide(part)?.run { to(.1f); end() }; true },
                    CustomAccessibilityAction("Softer") { live.slide(part)?.run { to(-.1f); end() }; true },
                    CustomAccessibilityAction("Hear only $name") { model.setOnly(part.ordinal); true },
                )
            }
            .pointerInput(part) {
                val slop = viewConfiguration.touchSlop
                val whole = SLIDE.dp.toPx()
                awaitEachGesture {
                    val down = awaitFirstDown()
                    down.consume()
                    if (room.up < .6f) return@awaitEachGesture
                    touches[part] = Touch.DOWN
                    var slide: LiveModel.Slide? = null
                    var last = down
                    try {
                        // First, which of the three it is.
                        while (true) {
                            val left = viewConfiguration.longPressTimeoutMillis - (last.uptimeMillis - down.uptimeMillis)
                            val event = try {
                                withTimeout(left.coerceAtLeast(1)) { awaitPointerEvent() }
                            } catch (_: PointerEventTimeoutCancellationException) {
                                if (!page.has(part)) { while (last.pressed) last = awaitPointerEvent().changes.firstOrNull { it.id == down.id }?.also { it.consume() } ?: break; return@awaitEachGesture tap() }
                                touches[part] = Touch.HOLDS
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                live.hold(part)
                                break
                            }
                            last = event.changes.firstOrNull { it.id == down.id } ?: return@awaitEachGesture
                            last.consume()
                            if (!last.pressed) return@awaitEachGesture tap()
                            if (abs(last.position.y - down.position.y) > slop) {
                                slide = live.slide(part)
                                if (slide != null) touches[part] = Touch.SLIDES
                                break
                            }
                        }
                        val from = last.position.y
                        while (last.pressed) {
                            last = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                            last.consume()
                            slide?.to((from - last.position.y) / whole)?.let { fingers[part] = it }
                        }
                    } finally {
                        // Also when Android takes the finger away.
                        slide?.end()
                        live.letGo(part)
                        touches -= part
                    }
                }
            },
    )
}

/** So far he slides from silence to as loud as it goes, in dp. */
private const val SLIDE = 210f

/** Parts, play, recording it all, and everyone out or in at once. */
@Composable
private fun Foot(page: TapePage, plan: LivePlan) {
    val open = plan.layout == Layout.UNFOLDED
    val gap = if (open) 8.dp else 5.dp
    if (plan.layout == Layout.COVER) {
        LettersRow(page, Modifier.fillMaxWidth().padding(horizontal = 6.dp))
        Spacer(Modifier.height(4.dp))
    }
    Row(
        Modifier.padding(horizontal = if (open) 8.dp else 6.dp).fillMaxWidth().height(if (open) 64.dp else 54.dp).drawBehind { drawRoundRect(Tomo.Bar, cornerRadius = CornerRadius((if (open) 28 else 22).dp.toPx())) }.padding(horizontal = if (open) 8.dp else 4.dp),
        Arrangement.spacedBy(gap), Alignment.CenterVertically,
    ) {
        val tall = if (open) 56.dp else 50.dp
        PlayButton(page, LocalLessMotion.current, Modifier.size(if (open) 80.dp else 58.dp, tall))
        RecordLive(page, if (plan.layout == Layout.COVER) Modifier.weight(1.75f).height(tall) else Modifier.width(if (open) 190.dp else 156.dp).height(tall))
        if (plan.layout != Layout.COVER) LettersRow(page, Modifier.weight(1f))
        val each = if (plan.layout == Layout.COVER) Modifier.weight(1f).height(tall) else Modifier.width(if (open) 104.dp else 82.dp).height(tall)
        Plain("All out", page.model.live::allOut, each)
        Plain("All in", page.model.live::allIn, each)
    }
    Spacer(Modifier.height(if (open) 6.dp else 3.dp))
}

@Composable
private fun Plain(word: String, onClick: () -> Unit, modifier: Modifier) = Soft(onClick, modifier, word, mix(Tomo.Line, Tomo.Bar, .45f)) { Line(word, 15.sp, 700, Modifier.padding(horizontal = 6.dp)) }

@Composable
private fun Soft(onClick: () -> Unit, modifier: Modifier, spoken: String, fill: Color, content: @Composable () -> Unit) {
    val air: Dp = LocalSizes.current.air
    Pressable(onClick, modifier.drawBehind { drawPath(lozenge(0f, air.toPx(), size.width, size.height - 2 * air.toPx()), fill) }, spoken) { content() }
}

/** Everything he hears from now on as one recording, as from the mixer. Red only while it runs. */
@Composable
private fun RecordLive(page: TapePage, modifier: Modifier) {
    val performances = page.model.performances
    if (!performances.possible) return
    val running = performances.state.collectAsState().value.running
    if (running == null) Soft(page.model::performLive, modifier, "Record your song live", mix(Tomo.Line, Tomo.Bar, .45f)) {
        Row(Modifier.padding(horizontal = 8.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            Spacer(Modifier.size(14.dp).drawBehind { disc(Tomo.Record, size.width / 2, size.height / 2, size.width / 2) })
            Line("Record it live", 15.sp, 700, Modifier.weight(1f, fill = false))
        }
    } else Soft(performances::stop, modifier, "End the recording", Tomo.Record) { Line("Recording ${running / 60}:${"%02d".format(running % 60)}", 15.sp, 800, Modifier.padding(horizontal = 8.dp), Tomo.Ink) }
}

/** One finger that pulls down, beginning beside the shapes. */
private fun Modifier.pullsBack(onPull: (Float) -> Unit, onLetGo: (speed: Float) -> Unit): Modifier = composed {
    val pull by rememberUpdatedState(onPull)
    val letGo by rememberUpdatedState(onLetGo)
    pointerInput(Unit) {
        val slop = viewConfiguration.touchSlop
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            var pulls = false
            var ended = false
            val speed = VelocityTracker()
            try {
                while (true) {
                    val one = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                    speed.addPosition(one.uptimeMillis, one.position)
                    val by = one.position.y - down.position.y
                    if (!pulls) {
                        if (!one.pressed) return@awaitEachGesture
                        pulls = by > slop
                    }
                    if (!pulls) continue
                    one.consume()
                    if (!one.pressed) break
                    pull((by - slop).coerceAtLeast(0f))
                }
                ended = true
            } finally {
                if (pulls) letGo(if (ended) speed.calculateVelocity().y else 0f)
            }
        }
    }
}
