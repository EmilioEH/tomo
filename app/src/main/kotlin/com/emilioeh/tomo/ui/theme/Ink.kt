package com.emilioeh.tomo.ui.theme

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/** The light print grain on colored shapes. Null leaves it off. */
val LocalGrain = staticCompositionLocalOf<Brush?> { null }

const val GRAIN = 0.17f

/** The icon's own grain, laid out so that it looks the same size on every screen. */
internal fun grainBrush(density: Float): Brush {
    val size = 256
    var seed = 4219L
    val pixels = IntArray(size * size) {
        seed = seed * 16807 % 2147483647
        val n = (seed - 1) / 2147483646.0 * 255
        val v = (if (n > 128) 128 + (n - 128) * .72 else 128 - (128 - n) * .68).roundToInt()
        (0xFF shl 24) or (v shl 16) or (v shl 8) or v
    }
    val fine = imageOf(pixels, size, size)
    val side = (size * .62f * density).roundToInt().coerceAtLeast(16)
    val tile = ImageBitmap(side, side)
    Canvas(tile).drawImageRect(
        fine, IntOffset.Zero, IntSize(size, size), IntOffset.Zero, IntSize(side, side),
        Paint().apply { filterQuality = FilterQuality.Low },
    )
    return ShaderBrush(ImageShader(tile, TileMode.Repeated, TileMode.Repeated))
}

/** Prints [path] in [color], with grain on top if there is any. */
fun DrawScope.print(path: Path, color: Color, grain: Brush? = null, alpha: Float = 1f, much: Float = GRAIN) {
    drawPath(path, color, alpha)
    if (grain != null) drawPath(path, grain, much * alpha, blendMode = BlendMode.Overlay)
}

/** Joins the points with soft curves. */
fun Outline.toPath(into: Path = Path()): Path = into.apply {
    reset()
    val n = x.size
    moveTo(x[0], y[0])
    for (i in 0 until n) {
        val a = (i + n - 1) % n
        val c = (i + 1) % n
        val d = (i + 2) % n
        cubicTo(
            x[i] + (x[c] - x[a]) / 6, y[i] + (y[c] - y[a]) / 6,
            x[c] - (x[d] - x[i]) / 6, y[c] - (y[d] - y[i]) / 6,
            x[c], y[c],
        )
    }
    close()
}

fun pebble(side: Side, moment: Float, cx: Float, cy: Float, w: Float, h: Float): Path = iconOutline(side, moment).into(cx, cy, w, h).toPath()

/** A pebble lying on its side, for something much wider than high. */
fun widePebble(side: Side, cx: Float, cy: Float, w: Float, h: Float): Path =
    iconOutline(side, STILL).moved { x, y -> -y to x }.into(cx, cy, w, h).toPath()

/** Two shapes and the part they share. */
class PairPaths(val left: Path, val right: Path, val both: Path)

fun PairOutline.toPaths(): PairPaths {
    val left = left.toPath()
    val right = right.toPath()
    return PairPaths(left, right, Path.combine(PathOperation.Intersect, left, right))
}

fun DrawScope.print(pair: PairPaths, left: Color, right: Color, both: Color, grain: Brush? = null, alpha: Float = 1f) {
    print(pair.left, left, grain, alpha)
    print(pair.right, right, grain, alpha)
    print(pair.both, both, grain, alpha)
}

/** The icon's small rounded triangle, pointing up before [degrees] turns it. */
fun pick(cx: Float, cy: Float, r: Float, degrees: Float = 0f, into: Path = Path()): Path {
    val a = degrees * PI.toFloat() / 180
    fun px(x: Float, y: Float) = cx + (x * cos(a) - y * sin(a)) * r
    fun py(x: Float, y: Float) = cy + (x * sin(a) + y * cos(a)) * r
    return into.apply {
        reset()
        moveTo(px(0f, -1.08f), py(0f, -1.08f))
        for ((x1, y1, x2, y2, x, y) in PICK) cubicTo(px(x1, y1), py(x1, y1), px(x2, y2), py(x2, y2), px(x, y), py(x, y))
        close()
    }
}

private data class Curve(val x1: Float, val y1: Float, val x2: Float, val y2: Float, val x: Float, val y: Float)

private val PICK = listOf(
    Curve(.34f, -1.08f, 1.04f, .18f, .96f, .52f),
    Curve(.88f, .86f, .36f, .84f, 0f, .84f),
    Curve(-.42f, .84f, -.92f, .84f, -.98f, .46f),
    Curve(-1.04f, .08f, -.34f, -1.08f, 0f, -1.08f),
)

/** A long soft button with uneven ends, so it stays kin to the pebbles. */
fun lozenge(x: Float, y: Float, w: Float, h: Float): Path = Path().apply {
    val r = h / 2
    moveTo(x + r * .95f, y + h * .02f)
    cubicTo(x + w * .4f, y - h * .015f, x + w * .7f, y + h * .02f, x + w - r, y)
    cubicTo(x + w - r * .3f, y, x + w, y + h * .2f, x + w, y + h * .46f)
    cubicTo(x + w, y + h * .82f, x + w - r * .42f, y + h, x + w - r * 1.08f, y + h * .985f)
    cubicTo(x + w * .6f, y + h * 1.01f, x + w * .35f, y + h * .98f, x + r, y + h)
    cubicTo(x + r * .36f, y + h, x, y + h * .82f, x, y + h * .55f)
    cubicTo(x, y + h * .2f, x + r * .3f, y + h * .02f, x + r * .95f, y + h * .02f)
    close()
}

/**
 * A string: thin at the top, fat at the foot, and [bend] to one side when it is plucked.
 * [thin] and [fat] are widths.
 */
fun string(x: Float, top: Float, foot: Float, thin: Float, fat: Float, bend: Float, into: Path = Path(), at: Float = .55f): Path = into.apply {
    reset()
    val big = fat / 2
    val small = thin / 2
    val from = top + small
    val to = foot - big
    fun middle(p: Float): Float {
        if (bend == 0f) return x
        val q = if (p < at) p / at else (1 - p) / (1 - at)
        return x + bend * sin(q.coerceAtLeast(0f) * PI.toFloat() / 2).pow(1.6f)
    }
    fun half(p: Float) = small + (big - small) * (p * p * (3 - 2 * p)).pow(.85f)
    val steps = 24
    moveTo(middle(0f) - half(0f), from)
    for (i in 1..steps) { val p = i.toFloat() / steps; lineTo(middle(p) - half(p), from + (to - from) * p) }
    arcTo(Rect(middle(1f) - big, to - big, middle(1f) + big, to + big), 180f, -180f, false)
    for (i in steps - 1 downTo 0) { val p = i.toFloat() / steps; lineTo(middle(p) + half(p), from + (to - from) * p) }
    arcTo(Rect(middle(0f) - small, from - small, middle(0f) + small, from + small), 0f, -180f, false)
    close()
}

internal fun DrawScope.disc(color: Color, x: Float, y: Float, r: Float) = drawCircle(color, r, Offset(x, y))
internal fun DrawScope.bar(color: Color, x: Float, y: Float, w: Float, h: Float, r: Float) =
    drawRoundRect(color, Offset(x, y), Size(w, h), androidx.compose.ui.geometry.CornerRadius(r, r))
