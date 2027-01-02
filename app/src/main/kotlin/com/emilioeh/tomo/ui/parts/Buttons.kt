package com.emilioeh.tomo.ui.parts

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.emilioeh.tomo.ui.theme.Glyph
import com.emilioeh.tomo.ui.theme.GlyphIcon
import com.emilioeh.tomo.ui.theme.Line
import com.emilioeh.tomo.ui.theme.LocalControl
import com.emilioeh.tomo.ui.theme.LocalGrain
import com.emilioeh.tomo.ui.theme.LocalLessMotion
import com.emilioeh.tomo.ui.theme.LocalSizes
import com.emilioeh.tomo.ui.theme.Tomo
import com.emilioeh.tomo.ui.theme.fitsHeight
import com.emilioeh.tomo.ui.theme.lozenge
import com.emilioeh.tomo.ui.theme.print
import kotlinx.coroutines.delay

/**
 * Something to press that gives a little under the finger. With [onHold] a longer press does something else, and a ring
 * that closes around it shows how far it is.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Pressable(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    spoken: String? = null,
    state: String? = null,
    onHold: (() -> Unit)? = null,
    holdWord: String? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val size by animateFloatAsState(if (pressed && !LocalLessMotion.current) .94f else 1f, spring(dampingRatio = .4f, stiffness = 900f), label = "press")
    val ring = remember { Animatable(0f) }
    val long = LocalViewConfiguration.current.longPressTimeoutMillis.toInt()
    if (onHold != null) LaunchedEffect(pressed) {
        ring.snapTo(0f)
        if (!pressed) return@LaunchedEffect
        delay(RING_AFTER_MS) // a tap shows none of it
        ring.animateTo(1f, tween((long - RING_AFTER_MS.toInt()).coerceAtLeast(1), easing = LinearEasing))
    }
    val presses = if (onHold == null) Modifier.clickable(source, indication = null, role = Role.Button, onClick = onClick)
    else Modifier.combinedClickable(source, indication = null, role = Role.Button, onLongClickLabel = holdWord, onLongClick = onHold, onClick = onClick)
    Box(
        modifier
            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
            .then(presses)
            .semantics(mergeDescendants = true) {
                if (spoken != null) contentDescription = spoken
                if (state != null) stateDescription = state
            }
            .graphicsLayer {
                scaleX = size
                scaleY = size
            }
            .then(if (onHold == null) Modifier else Modifier.closesARing { ring.value }),
        contentAlignment = Alignment.Center,
        content = content,
    )
}

/** Runs around the edge, from the top to the top. */
private fun Modifier.closesARing(full: () -> Float) = drawWithCache {
    val line = 3.dp.toPx()
    val edge = Path().apply { addRoundRect(RoundRect(line / 2, line / 2, size.width - line / 2, size.height - line / 2, CornerRadius(minOf(size.height / 2, 20.dp.toPx())))) }
    val measure = PathMeasure().apply { setPath(edge, false) }
    val some = Path()
    onDrawWithContent {
        drawContent()
        val now = full()
        if (now <= 0f) return@onDrawWithContent
        some.rewind()
        measure.getSegment(0f, measure.length * now, some, true)
        drawPath(some, Tomo.Text, style = Stroke(line, cap = StrokeCap.Round))
    }
}

private const val RING_AFTER_MS = 130L

/** A long soft button. [on] fills it with white: a chosen setting. */
@Composable
fun SoftButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    on: Boolean? = null,
    fill: Color = if (on == true) Tomo.Chosen else Tomo.Control,
    glyph: Glyph? = null,
    textSize: TextUnit = 17.sp,
    glyphSize: Dp = 20.dp,
    spoken: String? = null,
    onHold: (() -> Unit)? = null,
    holdWord: String? = null,
    /** A second, smaller line: what the first one means here. */
    under: String? = null,
) {
    val colored = fill != Tomo.Control && fill != Tomo.Panel
    val ink = if (colored) Tomo.Ink else Tomo.Text
    val back = if (fill == Tomo.Control) LocalControl.current else fill
    val grain = LocalGrain.current
    val sizes = LocalSizes.current
    Pressable(onClick, modifier.heightIn(min = sizes.tall(52.dp)), spoken, if (on == null) null else if (on) "On" else "Off", onHold = onHold, holdWord = holdWord) {
        Row(
            Modifier
                .matchParentSize()
                .drawWithCache {
                    val air = sizes.air.toPx()
                    val shape = lozenge(0f, air, size.width, size.height - 2 * air)
                    onDrawBehind { print(shape, back, grain.takeIf { colored }) }
                },
        ) {}
        Row(
            Modifier.padding(horizontal = if (sizes.air > 0.dp) 8.dp else 14.dp),
            horizontalArrangement = Arrangement.spacedBy(if (sizes.air > 0.dp) 6.dp else 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (glyph != null) GlyphIcon(glyph, sizes.glyph(glyphSize), ink, back)
            // A picture alone stands in the middle, with no room kept for words that aren't there.
            if (label.isEmpty()) return@Row
            if (under == null) Line(label, textSize, 700, Modifier.weight(1f, fill = false), ink)
            else Column(Modifier.weight(1f, fill = false).fitsHeight(sizes.air + 2.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Line(label, textSize, 700, color = ink)
                Line(under, 12.sp, 600, color = if (colored) Tomo.Ink else Tomo.QuietText)
            }
        }
    }
}

/** Buttons that share a row evenly. */
@Composable
fun ButtonRow(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) =
    Row(modifier.heightIn(min = LocalSizes.current.tall(52.dp)), Arrangement.spacedBy(8.dp), Alignment.CenterVertically, content)
