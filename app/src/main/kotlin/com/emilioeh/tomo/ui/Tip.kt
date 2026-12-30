package com.emilioeh.tomo.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.emilioeh.tomo.ui.parts.Pressable
import com.emilioeh.tomo.ui.parts.SoftButton
import com.emilioeh.tomo.ui.theme.Glyph
import com.emilioeh.tomo.ui.theme.GlyphIcon
import com.emilioeh.tomo.ui.theme.Tomo

/** One plain sentence above a page, with at most one thing to do about it. */
@Composable
fun Tip(text: String, modifier: Modifier = Modifier, action: String? = null, onAction: () -> Unit = {}, onClose: (() -> Unit)? = null) = Row(
    modifier.fillMaxWidth().background(Tomo.Control, RoundedCornerShape(26.dp)).padding(start = 18.dp, end = 6.dp, top = 4.dp, bottom = 4.dp).semantics { liveRegion = LiveRegionMode.Polite },
    Arrangement.spacedBy(8.dp),
    Alignment.CenterVertically,
) {
    Column(Modifier.weight(1f).padding(vertical = 6.dp)) { Notice(text) }
    if (action != null) SoftButton(action, onAction, fill = Tomo.Coral, textSize = 15.sp)
    if (onClose != null) Pressable(onClose, spoken = "Close") { GlyphIcon(Glyph.CLOSE, 16.dp, Tomo.QuietText, Tomo.Control) }
}
