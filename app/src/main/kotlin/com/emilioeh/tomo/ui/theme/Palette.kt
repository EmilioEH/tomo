package com.emilioeh.tomo.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp

/**
 * The approved colors (docs/design). Each one means one thing on every page, and a word is always there too. Never
 * white text on a bright one: use [Ink]. Only Tomo itself has colors that wander.
 */
object Tomo {
    // The four parts of the jam.
    val Drums = Color(0xFFFF9A45)
    val Bass = Color(0xFF3C8BFF)
    val Rhythm = Color(0xFFC6A8FF)
    val Lead = Color(0xFFFF7DB4)

    /** Sounds he recorded himself. */
    val Sounds = Color(0xFF8FE6F2)

    /** The FM-1. */
    val Mint = Color(0xFF36D3A3)

    /** The whole jam: play, the beat, A to D, effects. */
    val Gold = Color(0xFFFFD15C)
    val DimGold = Color(0xFF4A3F45)

    /** Only for recording. */
    val Record = Color(0xFFFF4D4D)

    val Night = Color(0xFF161324)
    val Panel = Color(0xFF211C35)
    val Bar = Color(0xFF2A2442)
    val Control = Color(0xFF2D2747)
    val Line = Color(0xFF443C66)
    val Text = Color(0xFFF6F2FB)
    val QuietText = Color(0xFFB9B1D0)
    val Ink = Color(0xFF1B1020)

    /** A setting that he chose. */
    val Chosen = Text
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

/** What a button lies on when it is not chosen. On a sheet that is lighter, because the sheet itself is, too. */
val LocalControl = staticCompositionLocalOf { Tomo.Control }

/** Everything in [content] lies on a sheet. */
@Composable
fun OnASheet(content: @Composable () -> Unit) = CompositionLocalProvider(LocalControl provides mix(Tomo.Line, Tomo.Bar, .45f), content = content)
