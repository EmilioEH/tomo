package com.emilioeh.tomo.ui.parts

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.emilioeh.tomo.ui.theme.Glyph
import com.emilioeh.tomo.ui.theme.GlyphIcon
import com.emilioeh.tomo.ui.theme.Line
import com.emilioeh.tomo.ui.theme.LocalGrain
import com.emilioeh.tomo.ui.theme.LocalLessMotion
import com.emilioeh.tomo.ui.theme.Tomo
import com.emilioeh.tomo.ui.theme.lozenge
import com.emilioeh.tomo.ui.theme.print

/** Something to press that gives a little under the finger. */
@Composable
fun Pressable(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    spoken: String? = null,
    state: String? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val size by animateFloatAsState(if (pressed && !LocalLessMotion.current) .94f else 1f, spring(dampingRatio = .4f, stiffness = 900f), label = "press")
    Box(
        modifier
            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
            .clickable(source, indication = null, role = Role.Button, onClick = onClick)
            .semantics(mergeDescendants = true) {
                if (spoken != null) contentDescription = spoken
                if (state != null) stateDescription = state
            }
            .graphicsLayer {
                scaleX = size
                scaleY = size
            },
        contentAlignment = Alignment.Center,
        content = content,
    )
}

/** A long soft button. [on] fills it with violet: a chosen setting. */
@Composable
fun SoftButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    on: Boolean? = null,
    fill: Color = if (on == true) Tomo.Violet else Tomo.Control,
    glyph: Glyph? = null,
    textSize: TextUnit = 17.sp,
    glyphSize: Dp = 20.dp,
    spoken: String? = null,
) {
    val colored = fill != Tomo.Control && fill != Tomo.Panel
    val ink = if (colored) Tomo.Ink else Tomo.Text
    val grain = LocalGrain.current
    Pressable(onClick, modifier.heightIn(min = 52.dp), spoken, if (on == null) null else if (on) "On" else "Off") {
        Row(
            Modifier
                .matchParentSize()
                .drawWithCache {
                    val shape = lozenge(0f, 0f, size.width, size.height)
                    onDrawBehind { print(shape, fill, grain.takeIf { colored }) }
                },
        ) {}
        Row(
            Modifier.padding(horizontal = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (glyph != null) GlyphIcon(glyph, glyphSize, ink, fill)
            Line(label, textSize, 700, Modifier.weight(1f, fill = false), ink)
        }
    }
}

/** Buttons that share a row evenly. */
@Composable
fun ButtonRow(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) =
    Row(modifier.heightIn(min = 52.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically, content)
