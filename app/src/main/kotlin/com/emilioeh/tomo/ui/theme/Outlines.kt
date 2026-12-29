package com.emilioeh.tomo.ui.theme

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

enum class Side { LEFT, RIGHT }

/** A closed outline as points, in whatever space it was made. */
class Outline(val x: FloatArray, val y: FloatArray) {
    val left = x.min()
    val top = y.min()
    val width = x.max() - left
    val height = y.max() - top

    fun moved(change: (Float, Float) -> Pair<Float, Float>): Outline {
        val nx = FloatArray(x.size)
        val ny = FloatArray(y.size)
        for (i in x.indices) change(x[i], y[i]).let { (a, b) -> nx[i] = a; ny[i] = b }
        return Outline(nx, ny)
    }

    /** Stretched to exactly [w] by [h] around ([cx], [cy]). */
    fun into(cx: Float, cy: Float, w: Float, h: Float): Outline = moved { px, py ->
        cx + ((px - left) / width - 0.5f) * w to cy + ((py - top) / height - 0.5f) * h
    }

    fun contains(px: Float, py: Float): Boolean {
        var inside = false
        var j = x.lastIndex
        for (i in x.indices) {
            if ((y[i] > py) != (y[j] > py) && px < (x[j] - x[i]) * (py - y[i]) / (y[j] - y[i]) + x[i]) inside = !inside
            j = i
        }
        return inside
    }
}

/**
 * The two shapes of Tomo's icon, caught at a moment of their slow drift, in the icon's own 256 x 256 space.
 * This is `contour()` from docs/design/source/lib.js. Each moment is worked out once and kept.
 */
fun iconOutline(side: Side, moment: Float): Outline = synchronized(kept) {
    kept.getOrPut(side to moment) { trace(side, moment) }
}

private val kept = HashMap<Pair<Side, Float>, Outline>()

private class Blob(val x: Double, val y: Double, val r: Double, val ax: Double, val ay: Double, val fx: Double, val fy: Double, val p: Double, val runs: Boolean = false)

private val blobs = mapOf(
    Side.LEFT to listOf(
        Blob(96.0, 72.0, 31.0, 5.0, 8.5, .55, .42, .2),
        Blob(112.0, 108.0, 32.0, 5.5, 7.0, .48, .56, 1.3),
        Blob(116.0, 142.0, 33.0, 6.0, 7.5, .42, .49, 2.5),
        Blob(86.0, 176.0, 37.0, 5.5, 7.0, .38, .45, 3.9),
        Blob(98.0, 136.0, 18.0, 11.0, 42.0, .32, .38, 5.0, runs = true),
    ),
    Side.RIGHT to listOf(
        Blob(172.0, 80.0, 37.0, 5.5, 7.5, .4, .44, .9),
        Blob(146.0, 110.0, 32.0, 5.5, 7.0, .5, .52, 2.0),
        Blob(140.0, 144.0, 33.0, 6.0, 7.5, .44, .48, 3.2),
        Blob(158.0, 180.0, 31.0, 5.0, 8.5, .54, .41, 4.6),
        Blob(158.0, 126.0, 18.0, 11.0, 42.0, .34, .36, 1.9, runs = true),
    ),
)

private const val POINTS = 96

private fun trace(side: Side, moment: Float): Outline {
    val still = moment.isNaN()
    val t = if (still) 0.0 else moment.toDouble()
    val much = if (still) 0.0 else 1.0
    val lean = if (side == Side.RIGHT) -1.0 else 1.0
    val source = blobs.getValue(side)
    val bx = DoubleArray(source.size)
    val by = DoubleArray(source.size)
    source.forEachIndexed { i, b ->
        if (b.runs) {
            val rise = sin(t * b.fy + b.p + if (side == Side.RIGHT) 1.8 else 0.0)
            bx[i] = b.x + (cos(t * b.fx + b.p * 1.3) * b.ax + lean * rise * 7) * much
            by[i] = b.y + rise * b.ay * much
        } else {
            bx[i] = b.x + sin(t * b.fx + b.p) * b.ax * much
            by[i] = b.y + cos(t * b.fy + b.p * .8) * b.ay * much
        }
    }
    val cx = (0..3).sumOf { bx[it] } / 4
    val cy = (0..3).sumOf { by[it] } / 4
    fun inside(x: Double, y: Double): Boolean {
        var sum = 0.0
        for (i in source.indices) {
            val r = source[i].r
            sum += r * r * 1.15 / ((x - bx[i]) * (x - bx[i]) + (y - by[i]) * (y - by[i]) + 18)
        }
        return sum >= 1
    }
    val xs = FloatArray(POINTS)
    val ys = FloatArray(POINTS)
    for (i in 0 until POINTS) {
        val ux = cos(i * 2 * PI / POINTS)
        val uy = sin(i * 2 * PI / POINTS)
        var r = 200.0
        while (r > 4 && !inside(cx + ux * r, cy + uy * r)) r -= 1
        var low = r
        var high = r + 1
        repeat(12) {
            val middle = (low + high) / 2
            if (inside(cx + ux * middle, cy + uy * middle)) low = middle else high = middle
        }
        xs[i] = (cx + ux * low).toFloat()
        ys[i] = (cy + uy * low).toFloat()
    }
    return Outline(xs, ys)
}

/** The icon itself, not caught in any drift. */
const val STILL = Float.NaN

/** Both shapes of the icon together. [gap] 0 is the icon, 1 is well apart. */
class PairOutline(val left: Outline, val right: Outline) {
    fun into(cx: Float, cy: Float, w: Float, h: Float): PairOutline {
        val x0 = min(left.left, right.left)
        val y0 = min(left.top, right.top)
        val x1 = max(left.left + left.width, right.left + right.width)
        val y1 = max(left.top + left.height, right.top + right.height)
        val change = { x: Float, y: Float -> cx + ((x - x0) / (x1 - x0) - 0.5f) * w to cy + ((y - y0) / (y1 - y0) - 0.5f) * h }
        return PairOutline(left.moved(change), right.moved(change))
    }
}

fun iconPair(moment: Float = STILL, gap: Float = 0f): PairOutline = PairOutline(
    iconOutline(Side.LEFT, moment).moved { x, y -> x - gap * 62 to y },
    iconOutline(Side.RIGHT, moment).moved { x, y -> x + gap * 62 to y },
)
