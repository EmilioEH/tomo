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

// What stands around every page: the tabs at the top, and the tracks at the left. The jam's own controls are in [JamBar].

/** Where he is, and one tap to anywhere else. The one he is on closes what lies over it. */
@Composable
fun Tabs(page: TapePage, color: Color, wide: Boolean, modifier: Modifier) {
    val now = page.ui.page
    val taffy = rememberTaffy(now.ordinal)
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
                print(taffyPath(each * (taffy.lead.value + .5f), each * (taffy.tail.value + .5f), top, each - 2 * edge, size.height - 2 * top, 17.dp.toPx(), shape), color, grain)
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

// ---- the tracks

/** How wide the tracks are, and what is left of them when he puts them away. */
fun tracksWide(layout: Layout): Dp = if (layout == Layout.UNFOLDED) 78.dp else 60.dp
val EDGE_WIDE = 28.dp

/**
 * All tracks one above the other, and a place to add one. A tap picks one, and every page is about it from then on. Holding
 * one, or a tap on the picked one, opens its options. At the foot is the way to put them away.
 */
@Composable
fun TracksBar(page: TapePage, forms: PartForms, frame: State<Long>, onHide: () -> Unit, modifier: Modifier) = BoxWithConstraints(
    modifier.drawBehind { drawRoundRect(Tomo.Bar, cornerRadius = CornerRadius(22.dp.toPx())) },
) {
    val groove = page.groove
    val places = groove.tracks.size + if (groove.canAdd) 1 else 0
    // On the open screen the two buttons under many tracks share a line, so he sees all eight and none has to slide.
    val tight = maxWidth > 70.dp && (maxHeight - 96.dp) / places < 46.dp
    val mutes = page.ui.tapMutes
    val tapMute = { page.model.letTapMute(!mutes) }
    Column(Modifier.fillMaxSize()) {
        TracksOf(page, forms, frame, places, Modifier.fillMaxWidth().weight(1f))
        // To bring tracks in and out while he plays.
        if (!tight) SoftButton("Mute", tapMute, Modifier.fillMaxWidth().padding(horizontal = 3.dp).height(48.dp), on = mutes, textSize = 14.sp, spoken = TAP_MUTES)
        Row(Modifier.fillMaxWidth().height(48.dp)) {
            if (tight) Pressable(tapMute, Modifier.weight(1f).fillMaxHeight().semantics { selected = mutes }, spoken = TAP_MUTES) {
                if (mutes) Spacer(Modifier.matchParentSize().padding(vertical = 5.dp).drawBehind { drawRoundRect(Tomo.Text, cornerRadius = CornerRadius(16.dp.toPx())) })
                GlyphIcon(Glyph.MUTE, 17.dp, if (mutes) Tomo.Ink else Tomo.Text, if (mutes) Tomo.Text else Tomo.Bar)
            }
            Pressable(onHide, Modifier.weight(1f).fillMaxHeight(), spoken = "Hide the tracks") { GlyphIcon(Glyph.BACK, 16.dp, Tomo.QuietText, Tomo.Bar) }
        }
    }
}

private const val TAP_MUTES = "Tap tracks to mute them"

/** So low can a track get before they slide, which happens only with the phone on its side. */
private val LOWEST = 38.dp

@Composable
private fun TracksOf(page: TapePage, forms: PartForms, frame: State<Long>, places: Int, modifier: Modifier) {
    val groove = page.groove
    val tracks = groove.tracks
    val taffy = rememberTaffy(tracks.indexOf(page.part).coerceAtLeast(0))
    val color = page.color
    val ring = page.recording
    val shape = remember { Path() }
    BoxWithConstraints(modifier) {
        val slides = maxHeight / places < LOWEST
        val each = if (slides) Sizes.TOUCH else minOf(maxHeight / places, 84.dp)
        val scroll = rememberScrollState()
        val tall = with(LocalDensity.current) { each.toPx() }
        if (slides) LaunchedEffect(page.part, scroll.maxValue) { scroll.scrollTo((tall * (tracks.indexOf(page.part) - 1.5f)).toInt().coerceIn(0, scroll.maxValue)) }
        Column(
            (if (slides) Modifier.verticalScroll(scroll) else Modifier).fillMaxWidth().height(each * places).drawBehind {
                // Drawn lying down and then stood up.
                rotate(90f, Offset.Zero) {
                    taffyPath(tall * (taffy.lead.value + .5f), tall * (taffy.tail.value + .5f), -size.width + 3.dp.toPx(), tall - 4.dp.toPx(), size.width - 6.dp.toPx(), 18.dp.toPx(), shape)
                    if (ring) drawPath(shape, Tomo.Record, style = Stroke(5.dp.toPx()))
                    drawPath(shape, color)
                }
            },
        ) {
            for (part in tracks) key(part) { Track(page, forms, part, frame, ring, each < 52.dp, Modifier.weight(1f).fillMaxWidth()) }
            if (groove.canAdd) Pressable(page.model::openAdd, Modifier.weight(1f).fillMaxWidth(), spoken = "Add a track") {
                Column(Modifier.fitsHeight(2.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    GlyphIcon(Glyph.PLUS, LocalSizes.current.glyph(20.dp), Tomo.QuietText, Tomo.Bar, Modifier.padding(vertical = 4.dp))
                    Line("Add", 14.sp, 700, color = Tomo.QuietText)
                }
            }
        }
    }
}

@Composable
private fun Track(page: TapePage, forms: PartForms, part: GroovePart, frame: State<Long>, ring: Boolean, low: Boolean, modifier: Modifier) {
    val groove = page.groove
    val name = groove.name(part)
    val own = groove.color(part)
    val on = part == page.part
    val full = page.has(part)
    val quiet = page.tape.now.isQuiet(part.ordinal)
    val onFm1 = groove.isOnFm1(part)
    val loop = page.tape.now.loops[part.ordinal]
    val mutes = page.ui.tapMutes
    val state = listOfNotNull(if (!full) "Empty" else if (quiet) "Muted" else null, if (onFm1) "Played by the FM-1" else null).joinToString(", ").ifEmpty { null }
    Pressable(
        { if (mutes && full) page.parts.setMuted(part, !loop.muted) else page.model.tapPart(part) }, modifier.semantics { selected = on },
        spoken = if (mutes && full) (if (loop.muted) "Unmute " else "Mute ") + name else if (on) "$name, options" else name, state = state,
        onHold = { page.model.openTrack(part) }, holdWord = "Options for $name",
    ) {
        if (mutes && full) GlyphIcon(if (loop.muted) Glyph.MUTE else Glyph.SOUND, 14.dp, if (on) Tomo.Ink else if (loop.muted) Tomo.QuietText else own, if (on) own else Tomo.Bar, Modifier.align(Alignment.TopEnd).padding(top = 4.dp, end = 5.dp))
        else if (on) GlyphIcon(Glyph.MORE, 12.dp, Tomo.Ink, own, Modifier.align(Alignment.TopEnd).padding(top = 5.dp, end = 8.dp))
        Column(Modifier.fitsHeight(if (low) 1.dp else 3.dp).padding(horizontal = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            MiniForm(forms, part, frame, low, full || (on && ring), if (on) Tomo.Ink else if (full) own else Tomo.QuietText, if (quiet) (if (on) own else Tomo.Bar) else null, if (onFm1) (if (on) Tomo.Ink else Tomo.Mint) else null)
            Line(name, 14.sp, 700, color = if (on) Tomo.Ink else if (full) Tomo.Text else Tomo.QuietText)
        }
    }
}

@Composable
private fun MiniForm(forms: PartForms, part: GroovePart, frame: State<Long>, low: Boolean, full: Boolean, color: Color, fadeTo: Color?, dot: Color?) {
    val picture = remember { FormPicture(16) }
    val sizes = LocalSizes.current
    Spacer(Modifier.size(sizes.glyph(40.dp), if (low) 21.dp else sizes.glyph(29.dp)).drawWithCache {
        val empty = pebble(part.side, part.ordinal * 3f + 1, size.width / 2, size.height / 2, size.height * .74f, size.height * .86f)
        val dots = Stroke(1.8.dp.toPx(), cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(.6.dp.toPx(), 4.dp.toPx())))
        val ink = if (fadeTo != null) mix(color, fadeTo, .5f) else color
        onDrawBehind {
            if (full) {
                frame.value
                val z = size.height * .94f * forms[part].size.coerceIn(.6f, 1.15f)
                picture.draw(this, forms[part].form, size.width / 2, size.height / 2, z, z, ink)
            } else {
                drawPath(empty, color, style = dots)
            }
            if (dot != null) disc(dot, size.width * .08f, size.height * .2f, 4.dp.toPx())
        }
    })
}

/** What stays of the tracks when he puts them away: the picked one's color and name. A tap anywhere on it brings them back. */
@Composable
fun TracksEdge(page: TapePage, onShow: () -> Unit, modifier: Modifier) {
    val grain = LocalGrain.current
    val color = page.color
    val ring = page.recording
    val measurer = rememberTextMeasurer()
    val style = words(14.sp, 800, Tomo.Ink)
    Pressable(onShow, modifier.width(EDGE_WIDE), spoken = "Show the tracks. ${page.name} is picked", onHold = { page.model.openTrack(page.part) }, holdWord = "Options for ${page.name}") {
        Spacer(Modifier.matchParentSize().padding(end = 4.dp).drawWithCache {
            val shape = Path().apply { addRoundRect(androidx.compose.ui.geometry.RoundRect(0f, 0f, size.width, size.height, CornerRadius(12.dp.toPx()))) }
            onDrawBehind {
                if (ring) drawPath(shape, Tomo.Record, style = Stroke(5.dp.toPx()))
                print(shape, color, grain)
            }
        })
        GlyphIcon(Glyph.NEXT, 12.dp, Tomo.Ink, color, Modifier.align(Alignment.BottomCenter).padding(bottom = 18.dp, end = 4.dp))
        // It stands on its side, to be read from the foot up.
        Spacer(Modifier.matchParentSize().padding(end = 4.dp).drawWithCache {
            val word = measurer.oneLine(page.name, style, size.height * .6f)
            onDrawBehind { rotate(-90f) { drawWord(word, size.width / 2, size.height / 2, Tomo.Ink) } }
        })
    }
}
