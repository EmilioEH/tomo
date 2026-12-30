package com.emilioeh.tomo.ui.being

import androidx.compose.foundation.layout.Box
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Constraints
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
    val braking: Boolean,
    /** Beats since the jam began, below zero while it stands still or counts in. */
    val beat: () -> Double,
    /** Seconds until another letter takes over, or null. */
    val swapIn: () -> Double?,
)

/**
 * There is one Tomo. It lies over every page at [spot], glides when that changes, and never takes a touch from anything
 * else. [opening] is the app's first moment: it unfolds in the middle and then goes home.
 */
@Composable
fun TomoOnTop(being: Being, spot: Spot, middle: Spot, around: Around, opening: Boolean, onOpened: () -> Unit, modifier: Modifier = Modifier) {
    val less = LocalLessMotion.current
    val density = LocalDensity.current.density
    val grain = LocalGrain.current
    val now by rememberUpdatedState(around)
    val goal by rememberUpdatedState(if (opening && !less) middle else spot)
    var at by remember { mutableStateOf(if (opening && !less) middle else spot) }
    var veil by remember { mutableFloatStateOf(if (opening && !less) 1f else 0f) }
    val glide = remember { FloatArray(3) }
    val picture = remember { BeingPicture() }
    val driver = remember { Driver(being) }

    being.parted = !around.together
    being.listening = around.recording
    being.melting = around.braking
    LaunchedEffect(opening, less) {
        if (!opening) return@LaunchedEffect
        if (!less) {
            being.unfold()
            delay(UNFOLD_MS)
        }
        onOpened()
    }
    LaunchedEffect(around.together) { if (around.together) driver.joined(less) else driver.left() }

    val frame = rememberFrames(slow = { driver.quiet && !opening }) { seconds ->
        driver.follow(seconds, now)
        val to = goal
        if (abs(to.x - at.x) + abs(to.y - at.y) + abs(to.big - at.big) > .3f || abs(glide[0]) + abs(glide[1]) + abs(glide[2]) > 1f) {
            var x = at.x
            var y = at.y
            var big = at.big
            repeat((seconds / .008f).toInt().coerceIn(1, 12)) {
                val dt = seconds.coerceAtMost(.1f) / (seconds / .008f).toInt().coerceIn(1, 12)
                glide[0] += ((to.x - x) * 62 - glide[0] * 13.5f) * dt
                glide[1] += ((to.y - y) * 62 - glide[1] * 13.5f) * dt
                glide[2] += ((to.big - big) * 62 - glide[2] * 13.5f) * dt
                x += glide[0] * dt
                y += glide[1] * dt
                big += glide[2] * dt
            }
            at = Spot(x, y, big)
        } else if (at != to) {
            at = to
        }
        if (!opening && veil > 0) veil = (veil - seconds * 2.2f).coerceAtLeast(0f)
    }
    // Without movement it still stands as things are.
    if (less) at = goal
    val stands = if (less) remember(around.together) { being.rest(); around.together } else null

    Box(modifier.fillMaxSize()) {
        if (veil > 0) Spacer(Modifier.fillMaxSize().drawBehind { drawRect(Tomo.Night, alpha = veil.coerceIn(0f, 1f)) })
        // Only a little more than Tomo itself is drawn again with every frame, never the page under it.
        Box(
            Modifier.layout { measurable, _ ->
                val side = (at.big * density * ROOM).roundToInt().coerceAtLeast(1)
                val placeable = measurable.measure(Constraints.fixed(side, side))
                layout(side, side) { placeable.place((at.x * density).roundToInt() - side / 2, (at.y * density).roundToInt() - side / 2) }
            },
            Alignment.Center,
        ) {
            Spacer(
                Modifier.fillMaxSize().drawBehind {
                    frame.value
                    picture.draw(this, being, size.width / 2, size.height / 2, size.height / ROOM, grain, still = stands != null)
                },
            )
            // On its way through the page it would be over his pads, so there it feels nothing.
            val home by remember { derivedStateOf { hypot(goal.x - at.x, goal.y - at.y) < goal.big / 4 && abs(goal.big - at.big) < goal.big / 2 } }
            val box = with(LocalDensity.current) { (at.big * density * .92f).toDp() }
            Spacer(
                Modifier.size(box)
                    .then(if (less || opening || !home) Modifier else Modifier.pointerInput(Unit) {
                        awaitPointerEventScope {
                            var from: Offset? = null
                            var moved = 0f
                            while (true) {
                                val change = awaitPointerEvent().changes.firstOrNull() ?: continue
                                val here = change.position
                                val last = from
                                if (change.pressed && last == null) {
                                    from = here
                                    moved = 0f
                                } else if (change.pressed && last != null) {
                                    val k = .92f * 256 / size.width // from the screen to his brief's own space
                                    val dx = (here.x - last.x) * k
                                    val dy = (here.y - last.y) * k
                                    moved += hypot(here.x - last.x, here.y - last.y)
                                    if (dx != 0f || dy != 0f) being.stir((here.x - size.width / 2) * k + 128, (here.y - size.height / 2) * k + 128, dx, dy)
                                    from = here
                                } else if (!change.pressed && last != null) {
                                    from = null
                                    if (moved < 9 * density) being.bounce()
                                }
                                driver.wake()
                                change.consume()
                            }
                        }
                    })
                    .semantics {
                        role = Role.Image
                        contentDescription = "Tomo"
                        stateDescription = if (around.recording) "Listening to you" else if (around.together) "Together with the FM-1" else "Waiting for the FM-1"
                        onClick("Say hello") { being.bounce(); true }
                    },
            )
        }
    }
}

/** Turns what happens in the app into his moves. */
internal class Driver(private val being: Being) {
    private var wasPlaying = false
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
        if (playing && !wasPlaying && !now.recording) being.bounce()
        wasPlaying = playing
        val left = now.swapIn()
        if (left == null) {
            spun = false
        } else if (!spun && left <= Being.SPIN_HALF_SECONDS) {
            spun = true
            being.spin()
        }
        still = if (playing || now.recording || being.busy) 0f else still + seconds
        being.advance(seconds * if (now.braking) .5f else 1f, beat.toFloat())
    }

    private companion object {
        const val QUIET_AFTER = 60f
    }
}

/** How much more room than its box the moves may take. */
private const val ROOM = 1.5f
private const val UNFOLD_MS = 1_250L
