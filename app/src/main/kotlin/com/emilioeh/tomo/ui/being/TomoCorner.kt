package com.emilioeh.tomo.ui.being

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.IntSize
import com.emilioeh.tomo.ui.theme.LocalGrain
import com.emilioeh.tomo.ui.theme.LocalLessMotion
import com.emilioeh.tomo.ui.theme.Tomo
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

/** Where Tomo is on the screen, in dp: its middle, and how big the box is that his brief is drawn in. */
data class Spot(val x: Float, val y: Float, val big: Float)

/** What goes on in the app, as far as Tomo cares. */
class Around(
    val together: Boolean,
    val recording: Boolean,
    /** Where the song is when he hears it, in beats, and below zero while no beat runs or it counts in. */
    val beat: () -> Double,
    val bpm: () -> Double,
    /** Seconds until another letter takes over, or null. */
    val swapIn: () -> Double?,
    /** Hears the music up to this moment. */
    val listen: (Dance) -> Unit = { },
)

/**
 * There is one Tomo. It lies over every page at [spot], glides when that changes, and never takes a touch from anything
 * else. [opening] is the app's first moment: it unfolds in the [middle] and then goes home. When [filling], it grows until
 * it fills the screen at [stage] and night falls over the pages. There every touch is Tomo's, but for [controls].
 */
@Composable
fun TomoOnTop(
    being: Being,
    dance: Dance,
    spot: Spot,
    middle: Spot,
    around: Around,
    opening: Boolean,
    onOpened: () -> Unit,
    modifier: Modifier = Modifier,
    filling: Boolean = false,
    stage: Spot = middle,
    onTap: () -> Unit = {},
    tapWord: String = "Fill the screen with Tomo",
    /** While his finger moves something that Tomo goes along with, this says where Tomo is. */
    carried: () -> Spot? = { null },
    /** Nothing of the pages can be seen any more, or some of it again. */
    onCovered: (Boolean) -> Unit = {},
    controls: @Composable BoxScope.() -> Unit = {},
) {
    val less = LocalLessMotion.current
    val density = LocalDensity.current.density
    val grain = LocalGrain.current
    val now by rememberUpdatedState(around)
    val target = if (filling) stage else if (opening && !less) middle else spot
    val goal by rememberUpdatedState(target)
    val carry by rememberUpdatedState(carried)
    val dark = filling || opening && !less
    val isDark by rememberUpdatedState(dark)
    var at by remember { mutableStateOf(target) }
    var veil by remember { mutableFloatStateOf(if (dark) 1f else 0f) }
    val glide = remember { FloatArray(3) }
    val picture = remember { BeingPicture() }
    // Seen from close by, its outline needs finer steps.
    val bigPicture = remember { BeingPicture(84) }
    val driver = remember { Driver(being, dance) }

    being.parted = !around.together
    being.listening = around.recording
    LaunchedEffect(opening, less) {
        if (!opening) return@LaunchedEffect
        if (!less) {
            being.unfold()
            delay(UNFOLD_MS)
        }
        onOpened()
    }
    LaunchedEffect(around.together) { if (around.together) driver.joined(less) else driver.left() }
    LaunchedEffect(filling) { driver.wake() }

    val frame = rememberFrames(slow = { driver.quiet && !opening && !filling }) { seconds ->
        driver.follow(seconds, now)
        val hand = if (isDark) null else carry()
        val to = hand ?: goal
        // On his finger it keeps up, and by itself it takes its time.
        val pull = if (hand != null) 300f else 62f
        val brake = if (hand != null) 30f else 13.5f
        if (abs(to.x - at.x) + abs(to.y - at.y) + abs(to.big - at.big) > .3f || abs(glide[0]) + abs(glide[1]) + abs(glide[2]) > 1f) {
            var x = at.x
            var y = at.y
            var big = at.big
            repeat((seconds / .008f).toInt().coerceIn(1, 12)) {
                val dt = seconds.coerceAtMost(.1f) / (seconds / .008f).toInt().coerceIn(1, 12)
                glide[0] += ((to.x - x) * pull - glide[0] * brake) * dt
                glide[1] += ((to.y - y) * pull - glide[1] * brake) * dt
                glide[2] += ((to.big - big) * pull - glide[2] * brake) * dt
                x += glide[0] * dt
                y += glide[1] * dt
                big += glide[2] * dt
            }
            at = Spot(x, y, big)
        } else if (at != to) {
            at = to
        }
        if (isDark && veil < 1) veil = (veil + seconds * 3.2f).coerceAtMost(1f)
        else if (!isDark && veil > 0) veil = (veil - seconds * 2.2f).coerceAtLeast(0f)
    }
    // Without movement it still stands as things are.
    if (less) {
        at = target
        veil = if (filling) 1f else 0f
    }
    val stands = if (less) remember(around.together) { being.rest(); around.together } else null
    val covered by remember { derivedStateOf { veil >= 1f } }
    val tellCovered by rememberUpdatedState(onCovered)
    LaunchedEffect(covered) { tellCovered(covered) }

    Box(modifier.fillMaxSize()) {
        if (veil > 0) {
            Spacer(Modifier.fillMaxSize().drawBehind { drawRect(Tomo.Night, alpha = veil.coerceIn(0f, 1f)) })
        }
        // Only a little more than Tomo itself is drawn again with every frame, never the page under it.
        Box(
            Modifier.layout { measurable, room ->
                val side = (at.big * density * ROOM).roundToInt().coerceAtLeast(1)
                val placeable = measurable.measure(Constraints.fixed(side, side))
                // It may be wider than the screen, so it says it is as big as that and only lies where it belongs.
                layout(room.maxWidth, room.maxHeight) { placeable.placeWithLayer((at.x * density).roundToInt() - side / 2, (at.y * density).roundToInt() - side / 2) }
            },
            Alignment.Center,
        ) {
            Spacer(
                Modifier.fillMaxSize().drawBehind {
                    frame.value
                    (if (at.big > CLOSE_BY) bigPicture else picture).draw(this, being, size.width / 2, size.height / 2, size.height / ROOM, grain, still = stands != null)
                },
            )
            if (!filling) {
                // On its way through the page it would be over his pads, so there it feels nothing.
                val home by remember { derivedStateOf { hypot(goal.x - at.x, goal.y - at.y) < goal.big / 4 && abs(goal.big - at.big) < goal.big / 2 } }
                val box = with(LocalDensity.current) { (at.big * density * .92f).toDp() }.coerceAtLeast(48.dp) // a finger finds the small one, too
                Spacer(
                    Modifier.size(box)
                        .then(if (opening || !home) Modifier else Modifier.feels(being, driver, less, onTap) { Spot(it.width / 2f, it.height / 2f, at.big * density) })
                        .semantics {
                            role = Role.Image
                            contentDescription = "Tomo"
                            stateDescription = around.inWords()
                            onClick(tapWord) { onTap(); true }
                        },
                )
            }
        }
        if (filling) {
            Spacer(
                Modifier.fillMaxSize()
                    .feels(being, driver, less, { if (!less) being.bounce() }) { Spot(at.x * density, at.y * density, at.big * density) }
                    .semantics {
                        role = Role.Image
                        contentDescription = "Tomo, all over the screen"
                        stateDescription = around.inWords()
                        onClick("Bounce") { if (!less) being.bounce(); true }
                    },
            )
            Box(Modifier.fillMaxSize().graphicsLayer { alpha = veil }) { controls() }
        }
    }
}

private fun Around.inWords() = if (recording) "Listening to you" else if (together) "Together with the FM-1" else "Waiting for the FM-1"

/** Fingers stir it like a snow globe, and a tap is a tap. [where] says where Tomo is in here, in pixels. */
private fun Modifier.feels(being: Being, driver: Driver, less: Boolean, onTap: () -> Unit, where: (IntSize) -> Spot): Modifier = composed {
    val tap by rememberUpdatedState(onTap)
    pointerInput(less) {
        val from = HashMap<Long, Offset>()
        val moved = HashMap<Long, Float>()
        awaitPointerEventScope {
            while (true) {
                for (change in awaitPointerEvent().changes) {
                    val finger = change.id.value
                    val here = change.position
                    val last = from[finger]
                    if (change.pressed && last == null) {
                        // Only what began here is meant for Tomo.
                        if (!change.previousPressed) { from[finger] = here; moved[finger] = 0f }
                    } else if (change.pressed && last != null) {
                        val spot = where(size)
                        val k = 256 / spot.big // from the screen to his brief's own space
                        val dx = (here.x - last.x) * k
                        val dy = (here.y - last.y) * k
                        moved[finger] = moved.getValue(finger) + hypot(here.x - last.x, here.y - last.y)
                        if (!less && (dx != 0f || dy != 0f)) being.stir((here.x - spot.x) * k + 128, (here.y - spot.y) * k + 128, dx, dy)
                        from[finger] = here
                    } else if (!change.pressed && last != null) {
                        from -= finger
                        // A tap with several fingers is one tap.
                        if (moved.remove(finger)!! < 9 * density && from.isEmpty()) tap()
                    }
                    driver.wake()
                    change.consume()
                }
            }
        }
    }
}

/** Turns what happens in the app into his moves. */
internal class Driver(private val being: Being, private val dance: Dance) {
    private var spun = false
    private var still = 0f
    private var known = false

    /** Nothing happened for a minute. */
    val quiet get() = still > QUIET_AFTER

    fun wake() { still = 0f }

    fun joined(less: Boolean) {
        // Being there from the start is no news.
        if (known && !less) being.snap()
        known = true
        wake()
    }

    fun left() {
        known = true
        wake()
    }

    fun follow(seconds: Float, now: Around) {
        val beat = now.beat()
        val playing = beat >= 0
        val left = now.swapIn()
        if (left == null) {
            spun = false
        } else if (!spun && left <= Being.SPIN_HALF_SECONDS) {
            spun = true
            being.spin()
        }
        now.listen(dance)
        dance.step(seconds)
        still = if (playing || now.recording || being.busy || dance.hears) 0f else still + seconds
        being.advance(seconds, beat, now.bpm())
    }

    private companion object {
        const val QUIET_AFTER = 60f
    }
}

/** How much more room than its box the moves may take. */
private const val ROOM = 1.5f
private const val UNFOLD_MS = 1_250L

/** From this size on, in dp, it is drawn with finer steps. */
private const val CLOSE_BY = 420f
