package com.emilioeh.tomo.kidlock

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.emilioeh.tomo.contracts.Chord
import com.emilioeh.tomo.contracts.ChordQuality
import com.emilioeh.tomo.play.PlayModel
import com.emilioeh.tomo.play.PlayState
import com.emilioeh.tomo.play.name
import com.emilioeh.tomo.play.spoken
import com.emilioeh.tomo.ui.Notice
import com.emilioeh.tomo.ui.parts.Harp
import com.emilioeh.tomo.ui.parts.KID_HARP
import com.emilioeh.tomo.ui.parts.PRETEND_TAP_MS
import com.emilioeh.tomo.ui.parts.SoftButton
import com.emilioeh.tomo.ui.parts.fingers
import com.emilioeh.tomo.ui.parts.pretendFinger
import com.emilioeh.tomo.ui.parts.squeeze
import com.emilioeh.tomo.ui.theme.Glyph
import com.emilioeh.tomo.ui.theme.LocalGrain
import com.emilioeh.tomo.ui.theme.LocalLessMotion
import com.emilioeh.tomo.ui.theme.PairOutline
import com.emilioeh.tomo.ui.theme.Tomo
import com.emilioeh.tomo.ui.theme.drawWord
import com.emilioeh.tomo.ui.theme.glyph
import com.emilioeh.tomo.ui.theme.iconPair
import com.emilioeh.tomo.ui.theme.mix
import com.emilioeh.tomo.ui.theme.oneLine
import com.emilioeh.tomo.ui.theme.print
import com.emilioeh.tomo.ui.theme.toPaths
import com.emilioeh.tomo.ui.theme.turned
import com.emilioeh.tomo.ui.theme.words
import kotlin.math.sin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Two chords that share notes, and the one in the middle that is both. */
class KidPair(val left: Chord, val middle: Chord, val right: Chord, val colors: List<Color>, val moment: Float)

val KID_PAIRS = listOf(
    kidPair(0, 9, 0xFFF26A63, 0xFFFFD15C, 0xFF36D3A3, 1f), // C, Am7, Am
    kidPair(5, 2, 0xFFF2A33C, 0xFFFF86B4, 0xFF5C8DF6, 5.3f), // F, Dm7, Dm
    kidPair(7, 4, 0xFFC264F0, 0xFFF4F07A, 0xFF3FD6E6, 12f), // G, Em7, Em
)

/** Transposes the three Kid Lock chord pairs into the jam's key so nothing clashes with Groove. */
fun kidPairsFor(key: com.emilioeh.tomo.play.Key): List<KidPair> {
    val up = if (key.scale == com.emilioeh.tomo.play.Scale.MINOR) key.root + 3 else key.root
    return KID_PAIRS.map { pair ->
        KidPair(
            left = pair.left.copy(root = (pair.left.root + up) % 12),
            middle = pair.middle.copy(root = (pair.middle.root + up) % 12),
            right = pair.right.copy(root = (pair.right.root + up) % 12),
            colors = pair.colors,
            moment = pair.moment,
        )
    }
}

private fun kidPair(major: Int, minor: Int, left: Long, both: Long, right: Long, moment: Float) = KidPair(
    Chord(major, ChordQuality.MAJOR),
    Chord(minor, ChordQuality.MINOR_SEVENTH),
    Chord(minor, ChordQuality.MINOR),
    listOf(Color(left), Color(both), Color(right)),
    moment,
)

/** Which chord is under a finger. A finger just beside the shapes still gets the nearest one. */
fun KidPair.chordAt(shapes: PairOutline, x: Float, y: Float): Chord {
    val inLeft = shapes.left.contains(x, y)
    val inRight = shapes.right.contains(x, y)
    val split = (shapes.right.left + shapes.left.left + shapes.left.width) / 2
    return when {
        inLeft && inRight -> middle
        inLeft -> left
        inRight -> right
        else -> if (x < split) left else right
    }
}

private val STRING_COLORS = listOf(0xFFF26A63, 0xFFF2A33C, 0xFFFFD15C, 0xFF36D3A3, 0xFF3FD6E6, 0xFF5C8DF6, 0xFF9B90F5, 0xFFC264F0, 0xFFFF86B4).map { Color(it) }
private val SIX_STRINGS = listOf(0, 1, 2, 3, 4, 7).map(STRING_COLORS::get)

/** Big shapes, big strings, and nothing else to press. The way out is a 2-second hold on the lock. */
@Composable
fun KidLockScreen(
    model: PlayModel,
    state: PlayState,
    beat: State<Float>,
    pairs: Int,
    strings: Int,
    onPin: (() -> Unit)?,
    onLeave: () -> Unit,
    bars: PaddingValues = PaddingValues(0.dp),
) {
    val lock = remember { HoldToLeave() }
    var progress by remember { mutableFloatStateOf(0f) }
    var lockArea by remember { mutableStateOf(Rect.Zero) }
    var holding by remember { mutableStateOf(false) }
    val touching = remember { mutableMapOf<Long, Boolean>() }
    val leave by rememberUpdatedState(onLeave)
    LaunchedEffect(holding) {
        while (holding) withFrameNanos { frame ->
            if (lock.frame(frame)) leave()
            progress = lock.progress
        }
        progress = 0f
    }

    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        // Seen before anything else gets the touch, so every finger counts.
                        for (change in awaitPointerEvent(PointerEventPass.Initial).changes) {
                            if (change.pressed) touching[change.id.value] = lockArea.contains(change.position) else touching -= change.id.value
                        }
                        lock.fingers(touching)
                        holding = lock.holding
                    }
                }
            }
            .padding(bars),
    ) {
        val across = maxWidth > maxHeight
        Column(Modifier.fillMaxSize()) {
            val shown = remember(state.key, pairs) { kidPairsFor(state.key).take(pairs) }
            val shapes = Modifier.fillMaxWidth().weight(if (across) 474f else 540f)
            if (across) {
                Row(shapes) {
                    shown.forEachIndexed { i, pair ->
                        androidx.compose.runtime.key(pair.left, pair.right) {
                            KidPads(pair, i, model, state, beat, Modifier.weight(1f).fillMaxHeight())
                        }
                    }
                }
            } else {
                Column(shapes) {
                    shown.forEachIndexed { i, pair ->
                        androidx.compose.runtime.key(pair.left, pair.right) {
                            KidPads(pair, i, model, state, beat, Modifier.weight(1f).fillMaxWidth())
                        }
                    }
                }
            }
            Harp(
                colors = if (strings == 9) STRING_COLORS else SIX_STRINGS,
                hot = null,
                onPluck = model::strum,
                onUp = model::stringUp,
                modifier = Modifier.fillMaxWidth().weight(if (across) 242f else 236f).padding(start = 14.dp, end = 14.dp, bottom = 16.dp),
                look = KID_HARP,
            )
        }
        // The corner above the short strings.
        val stringsHigh = maxHeight * if (across) 242f / 716 else 236f / 776
        LockRing(
            { progress },
            onLeave,
            Modifier.align(Alignment.BottomEnd).padding(bottom = stringsHigh - 52.dp, end = 4.dp).size(68.dp).onGloballyPositioned { lockArea = it.boundsInRoot() },
        )
        PinOffer(onPin, Modifier.align(Alignment.TopCenter).padding(12.dp))
    }
}

@Composable
private fun KidPads(pair: KidPair, index: Int, model: PlayModel, state: PlayState, beat: State<Float>, modifier: Modifier) {
    val chords = listOf(pair.left, pair.middle, pair.right)
    val press = remember { List(3) { Animatable(0f) } }
    val less = LocalLessMotion.current
    chords.forEachIndexed { i, chord ->
        val down = state.chord == chord
        LaunchedEffect(down) {
            if (less) press[i].snapTo(if (down) 1f else 0f)
            else if (down) press[i].animateTo(1f, spring(dampingRatio = .3f, stiffness = 500f))
            else { delay(80); press[i].animateTo(0f, spring(dampingRatio = .3f, stiffness = 260f)) }
        }
    }
    // Each shape keeps its own color family and only wanders a little inside it.
    var time by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(less) {
        if (less) return@LaunchedEffect
        val start = withFrameNanos { it }
        while (true) withFrameNanos { time = (it - start) / 1e9f }
    }
    val density = LocalDensity.current
    fun outlineIn(width: Float, height: Float) = with(density) {
        iconPair(pair.moment, gap = .26f).into(width / 2, height / 2, width - 14.dp.toPx(), height - 26.dp.toPx())
    }
    val outline = remember { arrayOfNulls<PairOutline>(1) }
    val on = remember { mutableMapOf<Long, Chord>() }
    val scope = rememberCoroutineScope()
    val grain = LocalGrain.current
    val measurer = rememberTextMeasurer()

    Box(
        modifier
            .onSizeChanged { outline[0] = outlineIn(it.width.toFloat(), it.height.toFloat()) }
            .fingers(
                onTouch = { finger, at, _ ->
                    val chord = outline[0]?.let { pair.chordAt(it, at.x, at.y) } ?: return@fingers
                    if (on.put(finger, chord) != chord) model.chordDown(finger, chord)
                },
                onUp = { finger ->
                    on -= finger
                    model.chordUp(finger)
                },
            )
            .drawWithCache {
                val w = size.width - 14.dp.toPx()
                val shapes = outlineIn(size.width, size.height)
                val paths = shapes.toPaths()
                val style = words(40.sp, 900, Tomo.Ink)
                val left = measurer.oneLine(pair.left.name, style, w * .26f)
                val right = measurer.oneLine(pair.right.name, style, w * .28f)
                onDrawBehind {
                    fun color(i: Int): Color {
                        val away = if (less) 0f else sin(time * (.21f + .05f * i) + index * 2.1f + i * 1.7f)
                        return mix(pair.colors[i].turned(9f * away), Color.White, .22f * press[i].value)
                    }
                    val beatNow = if (less) 0f else squeeze(beat.value) * .035f
                    val breath = if (less) 0f else sin(time * .8f + index * 2f) * .008f
                    val kick = press.maxOf { it.value }
                    val middle = Offset(size.width / 2, size.height / 2)
                    scale(1 + beatNow + breath + .03f * kick, 1 - beatNow - breath + .035f * kick, middle) {
                        val pushLeft = 1 + .05f * press[0].value
                        val pushRight = 1 + .05f * press[2].value
                        scale(pushLeft, pushLeft, Offset(size.width, size.height / 2)) { print(paths.left, color(0), grain) }
                        scale(pushRight, pushRight, Offset(0f, size.height / 2)) { print(paths.right, color(2), grain) }
                        val m = 1 + .12f * press[1].value
                        scale(m, 1 + .04f * press[1].value, middle) { print(paths.both, color(1), grain) }
                        drawWord(left, middle.x - w * .335f, middle.y)
                        drawWord(right, middle.x + w * .32f, middle.y)
                    }
                }
            },
    ) {
        Row(Modifier.fillMaxSize()) {
            chords.forEachIndexed { i, chord ->
                Box(
                    Modifier.weight(1f).fillMaxHeight().semantics {
                        role = Role.Button
                        contentDescription = chord.spoken
                        onClick {
                            val finger = pretendFinger(index * 3 + i)
                            model.chordDown(finger, chord)
                            scope.launch { delay(PRETEND_TAP_MS); model.chordUp(finger) }
                            true
                        }
                    },
                )
            }
        }
    }
}

@Composable
private fun LockRing(progress: () -> Float, onLeave: () -> Unit, modifier: Modifier) = Box(
    modifier
        // Eats the touch, so holding the lock never plays the string behind it.
        .fingers(onTouch = { _, _, _ -> }, onUp = {})
        .semantics {
            role = Role.Button
            contentDescription = "Leave Kid Lock. Hold for 2 seconds."
            onClick { onLeave(); true } // a screen reader's double tap is already on purpose
        }
        .drawBehind {
            val r = 18.dp.toPx()
            val p = progress()
            val grown = r * (1 + .25f * p)
            drawCircle(Tomo.Night, grown, center)
            drawCircle(Tomo.Line, grown, center, style = Stroke(4.dp.toPx()))
            if (p > 0) drawArc(Tomo.Text, -90f, 360 * p, false, Offset(center.x - grown, center.y - grown), Size(2 * grown, 2 * grown), style = Stroke(5.dp.toPx(), cap = StrokeCap.Round))
            glyph(Glyph.LOCK, center.x, center.y, 15.dp.toPx(), mix(Tomo.QuietText, Tomo.Text, p), Tomo.Night)
        },
)

/** For the grown-up, in the first seconds only. */
@Composable
private fun PinOffer(onPin: (() -> Unit)?, modifier: Modifier) {
    var shown by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) { delay(8_000); shown = false }
    if (!shown) return
    Row(
        modifier.widthIn(max = 440.dp).drawWithCache {
            onDrawBehind { drawRoundRect(Tomo.Panel, cornerRadius = androidx.compose.ui.geometry.CornerRadius(30.dp.toPx())) }
        }.padding(start = 20.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Notice(
            if (onPin == null) "To leave, hold the little lock for 2 seconds." else "To leave, hold the little lock for 2 seconds. Android's Home still works, unless you pin Tomo.",
            Modifier.weight(1f, fill = false),
        )
        if (onPin != null) SoftButton("Pin", { shown = false; onPin() }, Modifier.padding(start = 10.dp), fill = Tomo.Violet)
    }
}
