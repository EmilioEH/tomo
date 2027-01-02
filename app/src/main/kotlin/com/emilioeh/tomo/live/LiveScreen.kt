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
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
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
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.emilioeh.tomo.audio.fx.levelOf
import com.emilioeh.tomo.contracts.GroovePart
import com.emilioeh.tomo.groove.LettersRow
import com.emilioeh.tomo.groove.PartForms
import com.emilioeh.tomo.groove.color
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
import com.emilioeh.tomo.ui.theme.Sizes
import com.emilioeh.tomo.ui.theme.Tomo
import com.emilioeh.tomo.ui.theme.bar
import com.emilioeh.tomo.ui.theme.disc
import com.emilioeh.tomo.ui.theme.drawWord
import com.emilioeh.tomo.ui.theme.glyph
import com.emilioeh.tomo.ui.theme.lozenge
import com.emilioeh.tomo.ui.theme.mix
import com.emilioeh.tomo.ui.theme.oneLine
import com.emilioeh.tomo.ui.theme.print
import com.emilioeh.tomo.ui.theme.words
import java.util.Locale
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.launch

// Live: his tracks as big pads around the one Tomo, as full as they are loud. A tap on Tomo opens it, and a pull down or a tap on the corner Tomo came from goes back.

/** How far up it is, from 0 to 1. The pads and Tomo go by it, so they move as one, also under his finger. */
class LiveRoom(open: Boolean) {
    internal val way = Animatable(if (open) 1f else 0f)
    val up: Float get() = way.value.coerceIn(0f, 1f)

    /** Something of it can be seen. */
    val there by derivedStateOf { way.value > 0f }

    /** Nothing of the page can be seen any more. */
    val full by derivedStateOf { way.value >= .999f }

    /** The row of tracks on the screen, where the pads come from. */
    var row by mutableStateOf<Rect?>(null)

    suspend fun settle(open: Boolean, less: Boolean) { if (less) way.snapTo(if (open) 1f else 0f) else way.animateTo(if (open) 1f else 0f, spring(dampingRatio = .9f, stiffness = 260f)) }
    suspend fun to(up: Float) = way.snapTo(up.coerceIn(0f, 1f))
}

/** Slower than this it was no swipe, in dp a second. */
const val LIVE_FLING = 420f

/** He pulls it down and lets go when it is [up] so far, and so fast upwards, in dp a second. */
fun staysUp(up: Float, speed: Float): Boolean = if (abs(speed) > LIVE_FLING) speed > 0 else up > .72f

/** What one pad looks like right now. */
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

/** What a finger does to a pad: how loud it makes it, or what it does to it while it stays. */
private sealed interface Touch {
    data object Down : Touch
    data object Slides : Touch
    class Holds(val kind: LiveModel.Hold, val now: HeldNow) : Touch
}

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
    // The sound answers a moment later, so a pad goes with the finger until then.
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
        onLetGo = { speed -> if (staysUp(room.up, -speed / density)) scope.launch { room.settle(true, less) } else model.closeOver() },
    )
    Box(
        Modifier.fillMaxSize().drawBehind {
            val dark = (room.up * 1.7f).coerceAtMost(1f)
            val top = corner.y + plan.top * density - 2 * density
            drawRect(night, Offset(0f, top), Size(size.width, size.height - top), alpha = dark)
            if (plan.handleBeside) drawRect(night, Offset(corner.x + plan.toolsFrom * density - 5 * density, 0f), Size(size.width, top), alpha = dark)
        }.then(modifier).onGloballyPositioned { corner = it.positionInRoot() },
    ) {
        // All that is under the tabs feels a pull, so that he needn't aim. The pads lie over it.
        Box(Modifier.fillMaxSize().padding(top = plan.top.dp).then(pulling))
        Handle(page, plan, room, pulling, back)
        Picture(page, room, plan, forms, beat, frame, shapes, touches, corner)
        tracks.forEachIndexed { i, part -> key(part) { PadTouch(page, part, plan, plan.place(i), room, touches, fingers) } }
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

/** All pads in one picture. Each flies from its place in the row to its place on the stage. */
@Composable
private fun BoxScope.Picture(page: TapePage, room: LiveRoom, plan: LivePlan, forms: PartForms, beat: State<Long>, frame: State<Long>, shapes: List<LiveShape>, touches: Map<GroovePart, Touch>, corner: Offset) {
    val groove = page.groove
    val tracks = groove.tracks
    val adds = groove.canAdd
    val measurer = rememberTextMeasurer()
    val grain = LocalGrain.current
    val sizes = LocalSizes.current
    val less = LocalLessMotion.current
    val pen = remember { Path() }
    val edge = remember { Path() }
    val around = remember { Path() }
    val measure = remember { PathMeasure() }
    Spacer(Modifier.matchParentSize().drawWithCache {
        val wide = plan.padWide.dp.toPx()
        val high = plan.padHigh.dp.toPx()
        val inset = 13.dp.toPx()
        val names = tracks.map { measurer.oneLine(groove.name(it), words(sizes.words(21.sp), 800), wide - 2 * inset) }
        fun small(text: String, ink: Color = Tomo.Text) = measurer.oneLine(text, words(sizes.words(16.sp), 600, ink), wide - 2 * inset)
        val muted = small("Muted", Tomo.Text.copy(alpha = .8f))
        val empty = small("Empty", Tomo.QuietText)
        val add = small("Add", Tomo.QuietText)
        val goesOut = small("Muted next bar", Tomo.Gold)
        val comesIn = small("Back next bar", Tomo.Gold)
        val line = Stroke(2.dp.toPx(), cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(.7.dp.toPx(), 6.dp.toPx())))
        val ring = Stroke(3.dp.toPx(), cap = StrokeCap.Round)
        val round = 22.dp.toPx()
        val chipWide = 40.dp.toPx()
        val chipHigh = 30.dp.toPx()
        onDrawBehind {
            val time = frame.value
            beat.value
            val up = room.up
            if (up <= 0f) return@onDrawBehind
            turnRing(page, plan)
            val row = room.row
            val count = tracks.size + if (adds) 1 else 0
            val ready = ((up - .55f) / .45f).coerceIn(0f, 1f)
            tracks.forEachIndexed { i, part ->
                val to = plan.place(i)
                val goal = Offset(to.x.dp.toPx(), to.y.dp.toPx())
                val from = if (row == null) goal else Offset(row.left - corner.x + row.width / count * (i + .5f), row.top - corner.y + row.height * .38f)
                // They leave one after the other, and all land together.
                val go = ((up - .03f * i) / (1 - .03f * i)).coerceIn(0f, 1f)
                val w = chipWide + (wide - chipWide) * go
                val h = chipHigh + (high - chipHigh) * go
                val box = Rect(Offset(from.x + (goal.x - from.x) * go - w / 2, from.y + (goal.y - from.y) * go - h / 2), Size(w, h))
                val shape = shapes[part.ordinal]
                val color = groove.color(part)
                val touch = touches[part]
                val full = page.has(part)
                val out = if (full) shape.out else 1f
                val corners = CornerRadius(round * (.45f + .55f * go))
                pen.rewind()
                pen.addRoundRect(RoundRect(box, corners))
                // Its own color, dark. On it lies as much of the bright one as it is loud.
                drawPath(pen, mix(mix(color, Tomo.Night, .7f), mix(color, Tomo.Night, .84f), out))
                // While the track sounds, its top moves like water, and with each of its notes a little more.
                val loud = if (full) shape.loud.coerceIn(0f, 1f) else 0f
                val name = names[i]
                val at = Offset(box.left + inset, box.top + inset * .72f)
                // As loud as it goes, it is full up to its name.
                val level = box.bottom - h * EMPTY - (h * (1 - EMPTY) - inset * .72f - name.size.height - 5.dp.toPx()) * loud
                val waiting = page.tape.now.loops[part.ordinal].waiting
                // Words lie over the bright part now, so it is darker for as long.
                val dims = if (touch is Touch.Holds) .55f else if (waiting != null) .45f * ready else 0f
                val moved = if (less) 0f else (2.5f + 16f * abs(forms[part].size - 1).coerceAtMost(.3f)) * density * (1 - out)
                val seconds = time / 1e9f
                if (full) {
                    edge.rewind()
                    edge.moveTo(box.left, box.bottom)
                    for (k in 0..WAVES) {
                        val far = k / WAVES.toFloat()
                        edge.lineTo(box.left + w * far, level + moved * (sin(far * 5.1f + seconds * 1.7f + i * 2.1f) + .5f * sin(far * 8.7f - seconds * 1.1f + i)))
                    }
                    edge.lineTo(box.right, box.bottom)
                    edge.close()
                    clipPath(pen) { print(edge, mix(mix(color, Tomo.Night, dims), mix(color, Tomo.Night, .62f), out), grain.takeIf { out < .5f }) }
                }
                if (ready <= 0) return@forEachIndexed
                val solo = page.tape.now.only == part.ordinal
                if (waiting != null) {
                    // The gold line closes around it until its bar is there.
                    drawPath(pen, mix(Tomo.Gold, Tomo.Night, .65f), ready, ring)
                    page.closeTo(waiting.beat)?.let { much ->
                        measure.setPath(pen, false)
                        around.rewind()
                        measure.getSegment(0f, measure.length * much, around, true)
                        drawPath(around, Tomo.Gold, ready, ring)
                    }
                } else if (touch is Touch.Holds) drawPath(pen, Tomo.Text, ready, ring)
                else if (solo) drawPath(pen, Tomo.Gold, ready, ring)
                fun word(text: TextLayoutResult, place: Offset, color: Color = text.layoutInput.style.color, strength: Float = ready) = drawText(text, color, place, alpha = strength)
                word(name, at, Tomo.Text, ready * (1 - .25f * out))
                val under = Offset(at.x, at.y + name.size.height - 1.dp.toPx())
                when {
                    touch is Touch.Holds -> held(measurer, touch, box, under, inset, sizes, color, ::word)
                    !full -> word(empty, under)
                    waiting != null -> word(if (waiting.muted) goesOut else comesIn, under)
                    page.tape.now.loops[part.ordinal].muted -> word(muted, under)
                }
                if (touch == Touch.Slides) {
                    val number = measurer.oneLine("${(loud * 100).roundToInt()}", words(sizes.words(32.sp), 800), w * .5f)
                    word(number, Offset(box.right - inset - number.size.width, box.top + inset * .3f), Tomo.Text)
                }
            }
            if (adds) plan.place(tracks.size).let {
                val goal = Offset(it.x.dp.toPx(), it.y.dp.toPx())
                if (ready > 0) {
                    drawCircle(mix(Tomo.QuietText, Tomo.Night, .4f), 27.dp.toPx(), goal, alpha = ready, style = line)
                    drawWord(add, goal.x, goal.y + 41.dp.toPx(), Tomo.QuietText.copy(alpha = ready))
                    glyph(Glyph.PLUS, goal.x, goal.y, 15.dp.toPx(), mix(Tomo.Night, Tomo.QuietText, ready), Tomo.Night)
                }
            }
        }
    })
}

/** How much of the pad is bright when it is silent. */
private const val EMPTY = .05f
private const val WAVES = 22

/** From 0 to 1 how close the song is to [bar], over the four beats before it. */
private fun TapePage.closeTo(bar: Double): Float? {
    val now = tape.now
    val at = (now.beatsIn(time.tape.doubleValue) ?: return null) + now.zeroBeat
    return (1 - (bar - at) / 4).toFloat().coerceIn(0f, 1f)
}

/** What a finger that stays on a pad does to it, with the real names and a small picture of each. */
private fun DrawScope.held(measurer: TextMeasurer, touch: Touch.Holds, box: Rect, at: Offset, inset: Float, sizes: Sizes, color: Color, word: (TextLayoutResult, Offset, Color, Float) -> Unit) {
    // On its side the screen is low, and there both stand beside each other.
    val beside = box.height < 124.dp.toPx() && box.width > 200.dp.toPx()
    val gap = 18.dp.toPx()
    val room = (box.width - 2 * inset).let { if (beside) (it - gap) / 2 else it }
    fun text(text: String, size: TextUnit, weight: Int) = measurer.oneLine(text, words(sizes.words(size), weight), room)
    /** Its name, and at the other end what it is now. Under them when there is no room for both. Says where that ends. */
    fun row(from: Offset, name: TextLayoutResult, value: TextLayoutResult): Float {
        word(name, from, Tomo.Text, 1f)
        val fits = name.size.width + value.size.width + 8.dp.toPx() < room
        val y = if (fits) from.y + name.size.height - value.size.height else from.y + name.size.height
        word(value, Offset(if (fits) from.x + room - value.size.width else from.x, y), Tomo.Text, 1f)
        return y + value.size.height
    }
    val now = touch.now
    if (touch.kind == LiveModel.Hold.NOTHING) return word(text("The FM-1 plays it", 15.sp, 600), at, Tomo.Text, 1f)
    val rolls = touch.kind == LiveModel.Hold.ROLL
    val value = if (rolls) now.roll?.word ?: "slide up" else if (now.bend == 0f) "0" else String.format(Locale.US, "%+.1f", now.bend)
    val top = row(at, text(if (rolls) "Roll" else "Pitch bend", 16.sp, 700), text(value, 16.sp, 800)) + 5.dp.toPx()
    val ink = Tomo.Text
    val quiet = mix(Tomo.Text, mix(color, Tomo.Night, .6f), .55f)
    if (rolls) {
        // As many hits as there are in half a bar.
        val hits = (2 / (now.roll?.beats ?: 1f)).toInt()
        val each = room / hits
        for (k in 0 until hits) bar(if (now.roll == null) quiet else ink, at.x + k * each, top, minOf(each * .55f, 7.dp.toPx()), 13.dp.toPx(), 2.dp.toPx())
    } else {
        // The wheel, lying down: its middle is the note as it is.
        val middle = at.x + room / 2
        bar(quiet, at.x, top + 5.dp.toPx(), room, 3.dp.toPx(), 1.5.dp.toPx())
        bar(quiet, middle - 1.dp.toPx(), top, 2.dp.toPx(), 13.dp.toPx(), 1.dp.toPx())
        disc(ink, middle + now.bend / HeldNow.MOST_BEND * (room / 2 - 6.dp.toPx()), top + 6.5.dp.toPx(), 6.5.dp.toPx())
    }
    // And the filter, drawn as what it lets through.
    val low = box.bottom - inset
    val name = text("Filter", 16.sp, 700)
    val says = text(if (now.filter < 0) "muffled" else if (now.filter > 0) "thin" else "clean", 15.sp, 600)
    val x = if (beside) at.x + room + gap else at.x
    val curve = if (beside) low - at.y - name.size.height - 5.dp.toPx() else 26.dp.toPx()
    val under = name.size.height + if (name.size.width + says.size.width + 8.dp.toPx() < room) 0 else says.size.height
    row(Offset(x, if (beside) at.y else low - curve - under - 3.dp.toPx()), name, says)
    val path = Path()
    val much = abs(now.filter)
    for (k in 0..30) {
        val far = k / 30f
        // What passes at this height of sound, from the lowest at the left to the highest at the right.
        val from = if (now.filter < 0) 1 - far else far
        val gone = if (much == 0f) 0f else ((much * .82f - from) / .16f).coerceIn(-1f, 1f).let { (it + 1) / 2 }
        val y = low - curve * (.72f * (1 - gone))
        if (k == 0) path.moveTo(x, y) else path.lineTo(x + room * far, y)
    }
    drawPath(path, ink, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
    path.lineTo(x + room, low)
    path.lineTo(x, low)
    path.close()
    drawPath(path, ink, alpha = .22f)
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

/** What he feels of one pad: a tap brings it in or takes it out, a slide is how loud, and a finger that stays plays with its sound. */
@Composable
private fun PadTouch(page: TapePage, part: GroovePart, plan: LivePlan, at: Place, room: LiveRoom, touches: MutableMap<GroovePart, Touch>, fingers: MutableMap<GroovePart, Float>) {
    val model = page.model
    val live = model.live
    val name = page.groove.name(part)
    val tape = page.tape.now
    val loop = tape.loops[part.ordinal]
    val full = page.has(part)
    val out = tape.isQuiet(part.ordinal)
    val haptics = LocalHapticFeedback.current
    val tap by rememberUpdatedState {
        // With nothing in it there is nothing to bring in, so he gets what he needs for that.
        if (!live.tap(part)) { model.groove.choose(part); model.openPage(Page.PLAY) }
    }
    val before = fingers[part]
    if (before != null && part !in touches && abs(before - loop.volume) < .01f) LaunchedEffect(loop.volume) { fingers -= part }
    val left = at.x - plan.padWide / 2
    val top = at.y - plan.padHigh / 2
    Box(
        Modifier.offset(left.dp, top.dp).size(plan.padWide.dp, plan.padHigh.dp)
            .semantics {
                role = Role.Button
                contentDescription = name
                stateDescription = when {
                    !full -> "Empty"
                    loop.waiting != null -> if (loop.waiting!!.muted) "Muted from the next bar on" else "Back with the next bar"
                    loop.muted -> "Muted"
                    out -> "Silent for now"
                    else -> "Volume ${(loop.volume * 100).roundToInt()} percent"
                }
                onClick(if (!full) "Play something on it" else if (loop.waiting != null) "Leave it as it is" else if (out) "Bring it in" else "Mute it") { tap(); true }
                if (full) customActions = listOf(
                    CustomAccessibilityAction("Louder") { live.slide(part)?.run { to(.1f); end() }; true },
                    CustomAccessibilityAction("Softer") { live.slide(part)?.run { to(-.1f); end() }; true },
                )
            }
            .pointerInput(part, plan) {
                val slop = viewConfiguration.touchSlop
                val whole = SLIDE.dp.toPx()
                awaitEachGesture {
                    val down = awaitFirstDown()
                    down.consume()
                    if (room.up < .6f) return@awaitEachGesture
                    touches[part] = Touch.Down
                    var slide: LiveModel.Slide? = null
                    var holds = false
                    var last = down
                    fun slides() { slide = live.slide(part)?.also { touches[part] = Touch.Slides } }
                    try {
                        // First, which of the three it is.
                        while (true) {
                            val rest = viewConfiguration.longPressTimeoutMillis - (last.uptimeMillis - down.uptimeMillis)
                            val event = try {
                                withTimeout(rest.coerceAtLeast(1)) { awaitPointerEvent() }
                            } catch (_: PointerEventTimeoutCancellationException) {
                                if (!page.has(part)) { while (last.pressed) last = awaitPointerEvent().changes.firstOrNull { it.id == down.id }?.also { it.consume() } ?: break; return@awaitEachGesture tap() }
                                // A finger that has been going up or down all the time is a slow slide and no hold.
                                if (abs(last.position.y - down.position.y) > slop / 2) { slides(); break }
                                holds = true
                                touches[part] = Touch.Holds(live.holdOf(part), HeldNow.REST)
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                break
                            }
                            last = event.changes.firstOrNull { it.id == down.id } ?: return@awaitEachGesture
                            last.consume()
                            if (!last.pressed) return@awaitEachGesture tap()
                            if (abs(last.position.y - down.position.y) > slop) { slides(); break }
                        }
                        val from = last.position
                        // Near the edge of the screen the way is shorter, so that he always gets all of it.
                        fun way(there: Float) = minOf(HeldNow.WAY, there - 10).coerceAtLeast(44f).dp.toPx()
                        val x = left + from.x.toDp().value
                        val y = top + from.y.toDp().value
                        while (last.pressed) {
                            last = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                            last.consume()
                            if (holds && last.pressed) {
                                val by = last.position - from
                                val across = by.x / way(if (by.x < 0) x else plan.across - x)
                                val up = -by.y / way(if (by.y < 0) y else plan.down - y)
                                touches[part] = Touch.Holds(live.holdOf(part), live.held(part, across.coerceIn(-1f, 1f), up.coerceIn(-1f, 1f)))
                            }
                            slide?.to((from.y - last.position.y) / whole)?.let { fingers[part] = it }
                        }
                    } finally {
                        // Also when Android takes the finger away.
                        slide?.end()
                        if (holds) live.letGo(part)
                        touches -= part
                    }
                }
            },
    ) {
        if (full && touches[part] !is Touch.Holds) Solo(page, part, room, Modifier.align(Alignment.BottomEnd))
    }
}

/** Only this track, by a tap, or for as long as he stays on it. */
@Composable
private fun Solo(page: TapePage, part: GroovePart, room: LiveRoom, modifier: Modifier) {
    val live = page.model.live
    val on = page.tape.now.only == part.ordinal
    val color = page.groove.color(part)
    val name = page.groove.name(part)
    Box(
        modifier.size(76.dp, 56.dp).graphicsLayer { alpha = (room.up * 2 - 1).coerceIn(0f, 1f) }
            .semantics {
                role = Role.Button
                contentDescription = "Solo $name"
                stateDescription = if (on) "On, only this one is heard" else "Off"
                selected = on
                onClick(null) { live.solo(part, !live.isSolo(part)); true }
            }
            .pointerInput(part) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    down.consume()
                    if (room.up < .6f) return@awaitEachGesture
                    val turnsOn = !live.isSolo(part)
                    live.solo(part, turnsOn)
                    var last = down
                    try { while (last.pressed) { last = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break; last.consume() } } finally {
                        if (turnsOn && last.uptimeMillis - down.uptimeMillis > viewConfiguration.longPressTimeoutMillis) live.solo(part, false)
                    }
                }
            }
            .padding(start = 4.dp, end = 9.dp, top = 9.dp, bottom = 9.dp)
            .drawBehind { drawRoundRect(if (on) Tomo.Gold else mix(color, Tomo.Night, .78f), cornerRadius = CornerRadius(14.dp.toPx())) },
        Alignment.Center,
    ) { Line("Solo", 16.sp, 800, Modifier.padding(horizontal = 4.dp), if (on) Tomo.Ink else Tomo.Text) }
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

/** One finger that pulls down, beginning beside the pads. */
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
