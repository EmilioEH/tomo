package com.emilioeh.tomo.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/** The approved colors (docs/design) on plain Material 3. Shapes, type and movement follow in C24. */
@Composable
fun TomoTheme(content: @Composable () -> Unit) = MaterialTheme(colorScheme = Night, content = content)

private val Ink = Color(0xFF1B1020)
private val Text = Color(0xFFF6F2FB)
private val QuietText = Color(0xFFB9B1D0)

private val Night = darkColorScheme(
    primary = Color(0xFFF26A63), // coral: you and the phone
    onPrimary = Ink,
    secondary = Color(0xFF36D3A3), // mint: the FM-1
    onSecondary = Ink,
    tertiary = Color(0xFFFFD15C), // gold: both together
    onTertiary = Ink,
    background = Color(0xFF161324),
    onBackground = Text,
    surface = Color(0xFF161324),
    onSurface = Text,
    onSurfaceVariant = QuietText,
    surfaceContainer = Color(0xFF211C35),
    surfaceContainerHigh = Color(0xFF2D2747),
    outline = QuietText,
    outlineVariant = Color(0xFF443C66),
)
