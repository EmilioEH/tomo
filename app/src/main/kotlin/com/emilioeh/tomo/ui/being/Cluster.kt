package com.emilioeh.tomo.ui.being

import com.emilioeh.tomo.ui.theme.Side
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh

/** One ball of wax. Five of them melt into one form. All of it lies in the icon's own 256 x 256 space. */
class Ball(
    val homeX: Float, val homeY: Float, val homeR: Float, val role: Role,
    val farX: Float, val farY: Float, val paceX: Float, val paceY: Float, val phase: Float,
    val stiff: Float, val damp: Float,
) {
    var x = homeX
    var y = homeY
    var r = homeR
    var vx = 0f
    var vy = 0f

    /** The speed, a little late. It stretches the ball the way it flies. */
    var sx = 0f
    var sy = 0f

    /** The dance on top of all that: how far it is thrown, on a spring that is quick enough for the beat. */
    val jump = Jump(when (role) { Role.TOP -> 170f; Role.UPPER -> 215f; Role.CENTER -> 235f; Role.BELLY -> 200f; Role.RUNNER -> 130f })

    /** How much bigger the bass makes it. */
    var swell = 0f

    /** Where it is seen, and how big. */
    val seenX get() = x + jump.x
    val seenY get() = y + jump.y
    val seenR get() = r * (1 + swell)

    fun rest(x: Float = homeX, y: Float = homeY) {
        this.x = x
        this.y = y
        r = homeR
        vx = 0f
        vy = 0f
        sx = 0f
        sy = 0f
        jump.rest()
        swell = 0f
    }

    /** One small step on the spring towards ([tx], [ty]). [swirl] stirs it round the middle. */
    fun pull(dt: Float, tx: Float, ty: Float, k: Float, d: Float, swirl: Float) {
        val ox = x - 128
        val oy = y - 128
        vx += ((tx - x) * k - vx * d - oy * swirl) * dt
        vy += ((ty - y) * k - vy * d + ox * swirl) * dt
        x += vx * dt
        y += vy * dt
        val v = min(1f, dt * 11.5f)
        sx += (vx - sx) * v
        sy += (vy - sy) * v
    }
}

/** Something that is thrown and comes back, past the middle once or twice and never far. */
class Jump(private val stiff: Float, private val damp: Float = 2 * .34f * sqrt(stiff), private val far: Float = 44f) {
    private var ox = 0f
    private var oy = 0f
    var vx = 0f
        private set
    var vy = 0f
        private set

    /** However hard it is thrown, it slows down softly before it is [far] away. */
    val x get() = far * tanh(ox / far)
    val y get() = far * tanh(oy / far)

    /** Pushes add up only so far, so fast drums don't throw it out. */
    fun push(dx: Float, dy: Float) {
        vx = (vx + dx).coerceIn(-FASTEST, FASTEST)
        vy = (vy + dy).coerceIn(-FASTEST, FASTEST)
    }

    fun step(dt: Float, tx: Float, ty: Float) {
        vx += ((tx - ox) * stiff - vx * damp) * dt
        vy += ((ty - oy) * stiff - vy * damp) * dt
        ox += vx * dt
        oy += vy * dt
    }

    fun rest() {
        ox = 0f
        oy = 0f
        vx = 0f
        vy = 0f
    }

    private companion object {
        const val FASTEST = 900f
    }
}

/** [late] is how far the lower ones trail the top one. */
enum class Role(val late: Float) { TOP(0f), UPPER(.14f), CENTER(.26f), BELLY(.42f), RUNNER(.42f) }

/** What a form that is not Tomo itself does right now. */
class Mood(val lively: Float = .8f, val stiff: Float = 1f, val puddle: Float = 0f, val tall: Float = 0f, val swirl: Float = 0f, val sway: Float = 0f, val swell: Float = 0f)

/** One form made of five balls, from his own motion lab. */
class Cluster(val side: Side, phase: Float = 0f) {
    private val right = side == Side.RIGHT
    val balls: List<Ball> = (if (right) RIGHT else LEFT).map { d ->
        Ball(d[0], d[1], d[2], Role.entries[d[3].toInt()], d[4], d[5], d[6], d[7], d[8] + phase, d[9], d[10])
    }

    fun rest(puddle: Float = 0f) = balls.forEach { it.rest(it.homeX + (it.homeX - 128) * .14f * puddle, it.homeY + (160 + (it.homeY - 128) * .36f - it.homeY) * puddle) }

    fun kick(vx: Float, vy: Float) = balls.forEach {
        val much = if (it.role == Role.TOP) 1.15f else .8f
        it.vx += vx * much
        it.vy += vy * much
    }

    /** Swells outwards, for a chord or a finger. ([dx], [dy]) from -.5 to .5 is where the finger is. */
    fun swell(much: Float, dx: Float = 0f, dy: Float = 0f) = balls.forEach {
        it.vx += dx * -260 + (it.homeX - 128 + if (right) -28 else 28) * 1.6f * much
        it.vy += dy * -260 + (it.homeY - 128) * 1.3f * much
    }

    /** Small and close together, about to open up again. */
    fun bud() = balls.forEachIndexed { i, b ->
        b.x += (b.homeX - b.x) * .2f + (if (right) -1 else 1) * (12 - i * 5)
        b.y += (128 - b.y) * .55f
        b.r *= .72f
    }

    fun step(dt: Float, t: Float, mood: Mood) {
        val swirl = mood.swirl * 1.35f
        val much = max(mood.puddle, mood.tall)
        for (b in balls) {
            var tx = b.homeX
            var ty = b.homeY
            if (b.role == Role.RUNNER) {
                val rise = sin(t * b.paceY + b.phase + if (right) 1.8f else 0f)
                tx += (cos(t * b.paceX + b.phase * 1.3f) * b.farX + (if (right) -rise else rise) * 7) * mood.lively
                ty += rise * b.farY * mood.lively
                b.r += (b.homeR * (.94f + cos(t * b.paceY * 2 + b.phase) * .2f) - b.r) * min(1f, dt * 4.2f)
            } else {
                tx += sin(t * b.paceX + b.phase) * b.farX * mood.lively
                ty += cos(t * b.paceY + b.phase * .8f) * b.farY * mood.lively
                b.r += (b.homeR * (.98f + sin(t * .82f + b.phase) * .055f) * (1 + mood.swell) - b.r) * min(1f, dt * 14)
            }
            if (much > .004f) {
                val up = mood.tall > mood.puddle
                tx += (if (up) tallX(b, t) else lowX(b)).minus(b.homeX) * much
                ty += (if (up) tallY(b) else lowY(b)).minus(b.homeY) * much
            }
            if (mood.sway != 0f) {
                val a = sin(mood.sway - b.role.late) * .184f
                val rx = tx - 128
                val ry = ty - 128
                tx = 128 + rx * cos(a) - ry * sin(a)
                ty = 128 + rx * sin(a) + ry * cos(a)
            }
            b.pull(dt, tx, ty, b.stiff * mood.stiff, b.damp * sqrt(mood.stiff), swirl)
        }
    }

    /** True where the wax is. */
    fun contains(x: Float, y: Float): Boolean {
        var sum = 0f
        for (b in balls) sum += b.seenR * b.seenR * 1.15f / ((x - b.seenX) * (x - b.seenX) + (y - b.seenY) * (y - b.seenY) + 18)
        return sum >= 1
    }

    companion object {
        // x, y, r, role, how far it wanders, how fast, where it begins, its spring: docs/design/motion-lab
        private val LEFT = listOf(
            floatArrayOf(96f, 72f, 31f, 0f, 5f, 8.5f, .55f, .42f, .2f, 13f, 4.9f),
            floatArrayOf(112f, 108f, 32f, 1f, 5.5f, 7f, .48f, .56f, 1.3f, 16f, 5.4f),
            floatArrayOf(116f, 142f, 33f, 2f, 6f, 7.5f, .42f, .49f, 2.5f, 17f, 5.6f),
            floatArrayOf(86f, 176f, 37f, 3f, 5.5f, 7f, .38f, .45f, 3.9f, 12f, 4.6f),
            floatArrayOf(98f, 136f, 18f, 4f, 11f, 42f, .32f, .38f, 5f, 8.5f, 3.6f),
        )
        private val RIGHT = listOf(
            floatArrayOf(172f, 80f, 37f, 0f, 5.5f, 7.5f, .4f, .44f, .9f, 12f, 4.6f),
            floatArrayOf(146f, 110f, 32f, 1f, 5.5f, 7f, .5f, .52f, 2f, 16f, 5.4f),
            floatArrayOf(140f, 144f, 33f, 2f, 6f, 7.5f, .44f, .48f, 3.2f, 17f, 5.6f),
            floatArrayOf(158f, 180f, 31f, 3f, 5f, 8.5f, .54f, .41f, 4.6f, 13f, 4.9f),
            floatArrayOf(158f, 126f, 18f, 4f, 11f, 42f, .34f, .36f, 1.9f, 8.5f, 3.6f),
        )

        internal fun lowX(b: Ball) = b.homeX + (b.homeX - 128) * .14f
        internal fun lowY(b: Ball) = 160 + (b.homeY - 128) * .36f
        internal fun tallX(b: Ball, t: Float) = b.homeX + if (b.role == Role.TOP) sin(t * 1.4f) * 8.5f else 0f
        internal fun tallY(b: Ball) = b.homeY - 13 + (b.homeY - 128) * .28f - if (b.role == Role.TOP) 11 else 0
    }
}

/** Takes the outline of melting balls. [moveTo] begins a form, [curveTo] goes on, [close] ends it. */
interface Pen {
    fun moveTo(x: Float, y: Float)
    fun curveTo(x1: Float, y1: Float, x: Float, y: Float)
    fun close()
}

/**
 * Finds where the balls melt into each other: one field for all of them, and its outline on a small grid. It keeps its
 * arrays, so that a moving form makes no garbage. Main thread only.
 */
class Melter(private val across: Int, private val left: Float = -22f, private val top: Float = -22f, private val right: Float = 278f, private val bottom: Float = 278f) {
    private val step = (right - left) / across
    private val wide = across + 1
    private val high = ceil((bottom - top) / step).toInt() + 1
    private val field = FloatArray(wide * high)

    // An outline crosses an edge of the grid once: edge 2n goes right from point n, edge 2n + 1 goes down.
    private val next = IntArray(wide * high * 2) { NONE }
    private val crossings = IntArray(wide * high * 2)
    private var count = 0
    private val loopX = FloatArray(wide * high)
    private val loopY = FloatArray(wide * high)

    /** Draws every form there is with [pen]. [extra] melts in too, if it is there. */
    fun trace(balls: List<Ball>, extra: Ball?, pen: Pen) {
        fill(balls, extra)
        count = 0
        for (j in 0 until high - 1) for (i in 0 until wide - 1) {
            val n = j * wide + i
            var k = 0
            if (field[n] >= 1) k += 8
            if (field[n + 1] >= 1) k += 4
            if (field[n + wide + 1] >= 1) k += 2
            if (field[n + wide] >= 1) k += 1
            if (k == 0 || k == 15) continue
            val up = 2 * n
            val low = 2 * (n + wide)
            val west = 2 * n + 1
            val east = 2 * (n + 1) + 1
            when (k) {
                8 -> join(west, up)
                4 -> join(up, east)
                2 -> join(east, low)
                1 -> join(low, west)
                12 -> join(west, east)
                6 -> join(up, low)
                3 -> join(east, west)
                9 -> join(low, up)
                14 -> join(west, low)
                13 -> join(low, east)
                11 -> join(east, up)
                7 -> join(up, west)
                10 -> { join(west, up); join(east, low) }
                5 -> { join(up, east); join(low, west) }
            }
        }
        for (c in 0 until count) {
            var edge = crossings[c]
            if (next[edge] == NONE) continue
            var n = 0
            while (next[edge] != NONE) {
                if (n < loopX.size) {
                    place(edge, n)
                    n++
                }
                val on = next[edge]
                next[edge] = NONE
                edge = on
            }
            if (n > 4) draw(n, pen)
        }
    }

    private fun fill(balls: List<Ball>, extra: Ball?) {
        field.fill(0f)
        for (b in balls) add(b)
        if (extra != null) add(extra)
    }

    private fun add(b: Ball) {
        val vx = b.sx + b.jump.vx * .45f
        val vy = b.sy + b.jump.vy * .45f
        val fast = hypot(vx, vy)
        val long = 1 + min(.42f, fast * .0024f)
        val a = if (fast > 1) atan2(vy, vx) else 0f
        val c = cos(a)
        val s = sin(a)
        val along = 1 / (long * long)
        val aside = long * long
        val much = b.seenR * b.seenR * 1.15f
        val x = b.seenX
        val y = b.seenY
        // The edge of the grid stays empty, so that every form closes.
        for (j in 1 until high - 1) {
            val dy = top + j * step - y
            val row = j * wide
            for (i in 1 until wide - 1) {
                val dx = left + i * step - x
                val u = dx * c + dy * s
                val v = dy * c - dx * s
                field[row + i] += much / (u * u * along + v * v * aside + 18)
            }
        }
    }

    private fun join(from: Int, to: Int) {
        next[from] = to
        crossings[count++] = from
    }

    private fun place(edge: Int, at: Int) {
        val n = edge / 2
        val a = field[n]
        val b = field[if (edge % 2 == 0) n + 1 else n + wide]
        val q = ((1 - a) / (b - a)).coerceIn(0f, 1f)
        loopX[at] = left + (n % wide + if (edge % 2 == 0) q else 0f) * step
        loopY[at] = top + (n / wide + if (edge % 2 == 0) 0f else q) * step
    }

    private fun draw(n: Int, pen: Pen) {
        pen.moveTo((loopX[0] + loopX[n - 1]) / 2, (loopY[0] + loopY[n - 1]) / 2)
        for (i in 0 until n) {
            val j = if (i == n - 1) 0 else i + 1
            pen.curveTo(loopX[i], loopY[i], (loopX[i] + loopX[j]) / 2, (loopY[i] + loopY[j]) / 2)
        }
        pen.close()
    }

    private companion object {
        const val NONE = -1
    }
}
