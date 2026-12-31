package com.emilioeh.tomo.ui.being

import androidx.compose.animation.core.withInfiniteAnimationFrameNanos
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import com.emilioeh.tomo.ui.theme.LocalLessMotion
import com.emilioeh.tomo.ui.theme.mix
import com.emilioeh.tomo.ui.theme.pick
import com.emilioeh.tomo.ui.theme.print
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.min
import kotlinx.coroutines.delay

/** Writes an outline into a path, moved and stretched to where it is drawn. */
class PathPen(val path: Path = Path()) : Pen {
    var ax = 1f
    var ay = 1f
    var ox = 0f
    var oy = 0f

    fun begin(ax: Float, ay: Float, ox: Float, oy: Float) {
        this.ax = ax
        this.ay = ay
        this.ox = ox
        this.oy = oy
        path.rewind()
    }

    override fun moveTo(x: Float, y: Float) = path.moveTo(ox + x * ax, oy + y * ay)
    override fun curveTo(x1: Float, y1: Float, x: Float, y: Float) = path.quadraticTo(ox + x1 * ax, oy + y1 * ay, ox + x * ax, oy + y * ay)
    override fun close() = path.close()
}

/** The paths of one Tomo on the screen, kept from frame to frame. */
class BeingPicture(fine: Int = 42) {
    private val melter = Melter(fine, -64f, -52f, 320f, 300f)
    private val left = PathPen()
    private val right = PathPen()
    private val whole = Path()
    private val spark = Path().also { pick(0f, 0f, 1f, 0f, it) }

    /** Draws [being] around ([cx], [cy]). [big] is the size of the 256 x 256 space that his brief is drawn in. */
    fun draw(on: DrawScope, being: Being, cx: Float, cy: Float, big: Float, grain: Brush? = null, wider: Float = 1f, higher: Float = 1f, alpha: Float = 1f, still: Boolean = false, colors: Colors = being.hues.colors(still), sparks: Boolean = true) = with(on) {
        val k = big / 256 * (1 - .23f * being.apart) // apart it is wider, so it is drawn a little smaller
        val ax = k * wider
        val ay = k * higher
        val ox = cx - 128 * ax
        val oy = cy - 128 * ay
        val b = being.bubble.takeIf { being.flying && !it.x.isNaN() }
        // The bubble belongs to who threw it, and halfway it becomes the other one's.
        val bubbleRight = b != null && (being.bubbleGoesLeft != being.flown > .5f)
        left.begin(ax, ay, ox, oy)
        right.begin(ax, ay, ox, oy)
        melter.trace(being.left.balls, b.takeIf { !bubbleRight }, left)
        melter.trace(being.right.balls, b.takeIf { bubbleRight }, right)
        val one = if (being.swapped) colors.right else colors.left
        val two = if (being.swapped) colors.left else colors.right
        drawPath(left.path, one, alpha)
        drawPath(right.path, two, alpha)
        if (b != null) {
            // Its color turns on the way, so that nothing changes at once.
            val p = being.flown
            val much = (if (p < .5f) (p - .2f) / .6f else (.8f - p) / .6f).coerceIn(0f, 1f)
            if (much > 0) clipPath(if (bubbleRight) right.path else left.path) {
                drawCircle(if (bubbleRight) one else two, (b.r + 3) * k * 1.35f, Offset(ox + b.x * ax, oy + b.y * ay), alpha * much)
            }
        }
        clipPath(left.path) { drawPath(right.path, if (being.glow > .03f) mix(colors.both, Color.White, being.glow * .4f) else colors.both, alpha) }
        if (grain != null) {
            whole.rewind()
            whole.addPath(left.path)
            whole.addPath(right.path)
            print(whole, Color.Transparent, grain, alpha)
        }
        if (sparks) for (s in being.sparks) {
            val vx = s.sx + s.swung.vx * .5f
            val vy = s.sy + s.swung.vy * .5f
            val fast = hypot(vx, vy)
            val long = 1 + min(.3f, fast * .0016f)
            val a = if (fast > 1) atan2(vy, vx) * DEGREES else 0f
            withTransform({
                translate(ox + (s.x + s.swung.x) * ax, oy + (s.y + s.swung.y) * ay)
                rotate(a, Offset.Zero)
                scale(long, 1 / long, Offset.Zero)
                rotate(s.turn + s.tip - a, Offset.Zero)
                scale(s.r * k, s.r * k, Offset.Zero)
            }) { drawPath(spark, colors.sparks, alpha) }
        }
        for (p in being.specks) {
            val left = 1 - p.age / p.lives
            drawCircle(if (p.color == 0) colors.both else if (p.color == 1) colors.sparks else colors.left, p.r * k * (.6f + left * .6f), Offset(ox + p.x * ax, oy + p.y * ay), alpha * left.coerceIn(0f, 1f) * .92f)
        }
    }

    private companion object {
        const val DEGREES = 57.29578f
    }
}

/**
 * Runs [each] for every picture on the screen, and gives a state to read where it is drawn, so that only the drawing
 * happens again. At most 60 times a second, and 30 when [slow] says so. In tests it stands still.
 */
@Composable
fun rememberFrames(running: Boolean = true, slow: () -> Boolean = { false }, each: (seconds: Float) -> Unit): State<Long> {
    val frame = remember { mutableLongStateOf(0L) }
    val less = LocalLessMotion.current
    // It runs on while the screen changes, so it always asks for what holds now.
    val isSlow by rememberUpdatedState(slow)
    val step by rememberUpdatedState(each)
    LaunchedEffect(running, less) {
        if (!running || less) return@LaunchedEffect
        var before = withInfiniteAnimationFrameNanos { it }
        while (true) {
            delay(if (isSlow()) 24 else 8)
            withInfiniteAnimationFrameNanos { now ->
                step((now - before) / 1e9f)
                before = now
                frame.longValue = now
            }
        }
    }
    return frame
}
