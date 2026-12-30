package com.emilioeh.tomo.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp

/** The approved colors (docs/design). Never white text on coral, mint, gold or violet: use [Ink]. */
object Tomo {
    val Coral = Color(0xFFF26A63) // you and the phone
    val Mint = Color(0xFF36D3A3) // the FM-1
    val Gold = Color(0xFFFFD15C) // both together
    val Violet = Color(0xFF9B90F5) // tools
    val DimViolet = Color(0xFF3E3768)
    val Night = Color(0xFF161324)
    val Panel = Color(0xFF211C35)
    val Control = Color(0xFF2D2747)
    val Line = Color(0xFF443C66)
    val Text = Color(0xFFF6F2FB)
    val QuietText = Color(0xFFB9B1D0)
    val Ink = Color(0xFF1B1020)

    /** No FM-1, no gold. */
    fun hot(fm1: Boolean) = if (fm1) Gold else Coral
}

fun mix(from: Color, to: Color, amount: Float): Color = lerp(from, to, amount.coerceIn(0f, 1f))

/** The same color, a few degrees further around the wheel. */
fun Color.turned(degrees: Float): Color {
    val max = maxOf(red, green, blue)
    val min = minOf(red, green, blue)
    val d = max - min
    if (d == 0f) return this
    val hue = 60 * when (max) {
        red -> ((green - blue) / d).mod(6f)
        green -> (blue - red) / d + 2
        else -> (red - green) / d + 4
    }
    return Color.hsv((hue + degrees).mod(360f), d / max, max)
}
