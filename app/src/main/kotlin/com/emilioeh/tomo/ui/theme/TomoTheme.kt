package com.emilioeh.tomo.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle

/** Android's "remove animations". Shapes then hold still and colors stay steady. */
val LocalLessMotion = staticCompositionLocalOf { false }

/** The approved look (docs/design): colors, type and print grain. Tomo is always dark. */
@Composable
fun TomoTheme(lessMotion: Boolean = false, content: @Composable () -> Unit) {
    val density = LocalDensity.current.density
    val grain = remember(density) { grainBrush(density) }
    CompositionLocalProvider(LocalGrain provides grain, LocalLessMotion provides lessMotion) {
        MaterialTheme(colorScheme = Colors, typography = Type, content = content)
    }
}

private val Colors = darkColorScheme(
    primary = Tomo.Gold,
    onPrimary = Tomo.Ink,
    secondary = Tomo.Mint,
    onSecondary = Tomo.Ink,
    tertiary = Tomo.Sounds,
    onTertiary = Tomo.Ink,
    background = Tomo.Night,
    onBackground = Tomo.Text,
    surface = Tomo.Night,
    onSurface = Tomo.Text,
    onSurfaceVariant = Tomo.QuietText,
    surfaceContainer = Tomo.Panel,
    surfaceContainerHigh = Tomo.Control,
    outline = Tomo.QuietText,
    outlineVariant = Tomo.Line,
)

private val Type = Typography().run {
    fun TextStyle.ours() = copy(fontFamily = Gabarito)
    copy(
        headlineMedium = headlineMedium.ours(),
        titleLarge = titleLarge.ours(),
        bodyLarge = bodyLarge.ours(),
        bodyMedium = bodyMedium.ours(),
        labelLarge = labelLarge.ours(),
    )
}
