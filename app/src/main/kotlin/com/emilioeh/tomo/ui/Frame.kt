package com.emilioeh.tomo.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.emilioeh.tomo.contracts.GroovePart
import com.emilioeh.tomo.contracts.LinkState
import com.emilioeh.tomo.groove.FormPicture
import com.emilioeh.tomo.groove.PartForms
import com.emilioeh.tomo.groove.color
import com.emilioeh.tomo.groove.side
import com.emilioeh.tomo.tape.TapePage
import com.emilioeh.tomo.ui.parts.Pressable
import com.emilioeh.tomo.ui.parts.SoftButton
import com.emilioeh.tomo.ui.parts.rememberTaffy
import com.emilioeh.tomo.ui.parts.taffyPath
import com.emilioeh.tomo.ui.theme.Glyph
import com.emilioeh.tomo.ui.theme.GlyphIcon
import com.emilioeh.tomo.ui.theme.Line
import com.emilioeh.tomo.ui.theme.LocalGrain
import com.emilioeh.tomo.ui.theme.LocalSizes
import com.emilioeh.tomo.ui.theme.Sizes
import com.emilioeh.tomo.ui.theme.Tomo
import com.emilioeh.tomo.ui.theme.disc
import com.emilioeh.tomo.ui.theme.drawWord
import com.emilioeh.tomo.ui.theme.fitsHeight
import com.emilioeh.tomo.ui.theme.lozenge
import com.emilioeh.tomo.ui.theme.mix
import com.emilioeh.tomo.ui.theme.oneLine
import com.emilioeh.tomo.ui.theme.pebble
import com.emilioeh.tomo.ui.theme.print
import com.emilioeh.tomo.ui.theme.words

// What stands at the top of every page. His tracks are in [TracksRow], and what counts for the whole song in [JamBar].

/** Where he is, and one tap to anywhere else. The one he is on closes what lies over it. */
@Composable
fun Tabs(page: TapePage, color: Color, wide: Boolean, modifier: Modifier) {
    // What the song is belongs to none of them.
    val now = page.ui.page.takeIf { !page.ui.setsSong }
    val taffy = rememberTaffy(page.ui.page.ordinal)
    val shape = remember { Path() }
    val grain = LocalGrain.current
    val air = LocalSizes.current.air
    val link = page.ui.link
    // The FM-1 is there, or it needs him.
    val dot = when (link) { is LinkState.Ready -> Tomo.Mint; is LinkState.AskWhichFirmware, is LinkState.Failed -> Tomo.Gold; else -> null }
    val (name, below) = link.inWords(narrow = true)
    Row(
        modifier.height(48.dp).drawWithCache {
            val back = lozenge(0f, air.toPx(), size.width, size.height - 2 * air.toPx())
            val each = size.width / Page.entries.size
            val edge = 3.dp.toPx()
            onDrawBehind {
                drawPath(back, Tomo.Control)
                val top = air.toPx() + edge
                if (now != null) print(taffyPath(each * (taffy.lead.value + .5f), each * (taffy.tail.value + .5f), top, each - 2 * edge, size.height - 2 * top, 17.dp.toPx(), shape), color, grain)
            }
        },
    ) {
        for (tab in Page.entries) {
            val on = tab == now
            val ink = if (on) Tomo.Ink else Tomo.QuietText
            val fm1 = tab == Page.FM1
            Pressable({ page.model.openPage(tab) }, Modifier.weight(1f).fillMaxHeight().semantics { selected = on }, spoken = tab.word, state = if (fm1) "$name. $below" else null) {
                Row(Modifier.padding(horizontal = 4.dp), Arrangement.spacedBy(7.dp), Alignment.CenterVertically) {
                    if (wide) GlyphIcon(tab.glyph, 17.dp, ink, if (on) color else Tomo.Control)
                    Line(tab.word, 15.sp, 700, color = ink)
                }
                if (fm1 && dot != null) Spacer(Modifier.align(Alignment.TopEnd).padding(top = air + 5.dp, end = 7.dp).size(7.dp).drawBehind { disc(if (on) Tomo.Ink else dot, size.width / 2, size.height / 2, size.width / 2) })
            }
        }
    }
}

/** Shows on every page that the FM-1's keys play his sounds now. One tap ends it. */
@Composable
fun KeysBadge(onOff: () -> Unit) = SoftButton(
    "", onOff, Modifier.size(48.dp), fill = Tomo.Mint, glyph = Glyph.KEYS, glyphSize = 19.dp, spoken = "The FM-1's keys play your sound. Stop that",
)
