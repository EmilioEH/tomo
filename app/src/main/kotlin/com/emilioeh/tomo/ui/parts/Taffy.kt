package com.emilioeh.tomo.ui.parts

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Path
import com.emilioeh.tomo.ui.theme.LocalLessMotion
import kotlin.math.max
import kotlin.math.min

/** Two ends that follow each other, with something stretchy between them. Both count in places, like 2.5 of 4. */
class Taffy(val lead: State<Float>, val tail: State<Float>)

/** Goes to [place], quickly with its front and lazily with its back. */
@Composable
fun rememberTaffy(place: Int): Taffy {
    val less = LocalLessMotion.current
    val lead = remember { Animatable(place.toFloat()) }
    val tail = remember { Animatable(place.toFloat()) }
    LaunchedEffect(place, less) { if (less) lead.snapTo(place.toFloat()) else lead.animateTo(place.toFloat(), spring(dampingRatio = .63f, stiffness = 420f)) }
    LaunchedEffect(place, less) { if (less) tail.snapTo(place.toFloat()) else tail.animateTo(place.toFloat(), spring(dampingRatio = .78f, stiffness = 150f)) }
    return remember { Taffy(lead.asState(), tail.asState()) }
}

/** The shape between two ends that are [w] by [h] each, from [a] to [b] along x. Together they are one soft box. */
fun taffyPath(a: Float, b: Float, y: Float, w: Float, h: Float, r: Float, into: Path): Path = into.apply {
    rewind()
    val left = min(a, b)
    val right = max(a, b)
    val far = (right - left) / w
    val hh = h * (1 - min(.18f, far * .12f))
    val top = y + (h - hh) / 2
    if (far < .06f) {
        addRoundRect(RoundRect(Rect(b - w / 2, y, b + w / 2, y + h), CornerRadius(r)))
        return@apply
    }
    val neck = max(.16f, .72f - far * .38f) * hh
    val m = (left + right) / 2
    val cy = y + h / 2
    val x0 = left - w / 2
    val x1 = right + w / 2
    val foot = top + hh
    moveTo(x0 + r, top)
    lineTo(left + w * .18f, top)
    cubicTo(left + w * .42f, top, m - w * .1f, cy - neck / 2, m, cy - neck / 2)
    cubicTo(m + w * .1f, cy - neck / 2, right - w * .42f, top, right - w * .18f, top)
    lineTo(x1 - r, top)
    quadraticTo(x1, top, x1, top + r)
    lineTo(x1, foot - r)
    quadraticTo(x1, foot, x1 - r, foot)
    lineTo(right - w * .18f, foot)
    cubicTo(right - w * .42f, foot, m + w * .1f, cy + neck / 2, m, cy + neck / 2)
    cubicTo(m - w * .1f, cy + neck / 2, left + w * .42f, foot, left + w * .18f, foot)
    lineTo(x0 + r, foot)
    quadraticTo(x0, foot, x0, foot - r)
    lineTo(x0, top + r)
    quadraticTo(x0, top, x0 + r, top)
    close()
}
