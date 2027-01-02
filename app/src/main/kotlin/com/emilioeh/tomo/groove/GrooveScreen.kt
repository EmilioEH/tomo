package com.emilioeh.tomo.groove

import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.emilioeh.tomo.contracts.GroovePart
import com.emilioeh.tomo.tape.TapePage
import com.emilioeh.tomo.ui.Layout
import com.emilioeh.tomo.ui.Page
import com.emilioeh.tomo.ui.parts.Pressable
import com.emilioeh.tomo.ui.parts.SoftButton
import com.emilioeh.tomo.ui.theme.Glyph
import com.emilioeh.tomo.ui.theme.Line
import com.emilioeh.tomo.ui.theme.LocalGrain
import com.emilioeh.tomo.ui.theme.LocalSizes
import com.emilioeh.tomo.ui.theme.Tomo
import com.emilioeh.tomo.ui.theme.fitsHeight
import com.emilioeh.tomo.ui.theme.lozenge
import com.emilioeh.tomo.ui.theme.mix
import com.emilioeh.tomo.ui.theme.print

val PATTERN_LETTERS = listOf("A", "B", "C", "D")

/** What he calls one of the four versions of the jam, that a song puts in a row. */
fun partName(letter: Int) = "Part ${PATTERN_LETTERS[letter]}"

/** What goes over the squares: the parts of the song, and the way to put them in an order. */
@Composable
fun ArrangeHead(page: TapePage, layout: Layout, modifier: Modifier = Modifier) = Row(modifier, Arrangement.spacedBy(if (layout == Layout.UNFOLDED) 14.dp else 6.dp), Alignment.CenterVertically) {
    LettersRow(page, Modifier.weight(1f))
    if (layout == Layout.UNFOLDED) OrderRow(page, Modifier.weight(1f))
    // The order itself has a row of its own as soon as there is one.
    else if (page.groove.song.isEmpty()) AddToOrder(page, "Order", Modifier.width(84.dp))
}

/** The squares of the picked track, under the order of the parts. */
@Composable
fun ArrangeScreen(page: TapePage, layout: Layout, modifier: Modifier = Modifier) {
    val order = page.groove.song.isNotEmpty()
    // On its side there is no height for both, so the order slides away over the squares.
    if (layout == Layout.COVER_SIDEWAYS && order) BoxWithConstraints(modifier.fillMaxSize()) {
        val all = maxHeight
        Column(Modifier.verticalScroll(rememberScrollState())) {
            OrderRow(page, Modifier.fillMaxWidth().padding(horizontal = 4.dp))
            StepsScreen(page, layout, Modifier.height(all))
        }
    } else Column(modifier.fillMaxSize()) {
        if (layout == Layout.COVER && order) OrderRow(page, Modifier.fillMaxWidth().padding(horizontal = 4.dp))
        StepsScreen(page, layout, Modifier.weight(1f))
    }
}

/** The same beside the pads of the open screen. */
@Composable
fun ArrangeBeside(page: TapePage) = Column(Modifier.fillMaxSize()) {
    LettersRow(page, Modifier.fillMaxWidth())
    StepsScreen(page, Layout.COVER, Modifier.weight(1f), beside = true)
}

/** The four parts of a song. A new one begins as a copy of the one he comes from. A tap goes to one, which swaps in at the next Bar 1 while it plays. It also ends a song that plays. */
@Composable
fun LettersRow(page: TapePage, modifier: Modifier = Modifier, /** Also those that he hasn't begun yet. */ blanks: Boolean = true) {
    val groove = page.groove
    val grain = LocalGrain.current
    val air = LocalSizes.current.air
    Row(
        modifier.height(48.dp).drawWithCache {
            val shape = lozenge(0f, air.toPx(), size.width, size.height - 2 * air.toPx())
            onDrawBehind { drawPath(shape, Tomo.Control) }
        },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        for (index in PATTERN_LETTERS.indices) {
            if (!blanks && index !in groove.opened) continue
            val on = index == groove.letter
            val waiting = index == groove.queuedLetter
            val blank = index !in groove.opened
            Pressable(
                onClick = { page.parts.setSongOn(false); page.parts.chooseLetter(index) },
                modifier = Modifier.weight(1f).height(48.dp).semantics {
                    selected = on
                    if (waiting) stateDescription = "Next at Bar 1"
                },
                spoken = partName(index) + if (blank) ", starts as a copy of ${partName(groove.letter)}" else "",
            ) {
                Spacer(
                    Modifier.matchParentSize().drawWithCache {
                        val inset = 3.dp.toPx()
                        val top = inset + air.toPx()
                        val shape = lozenge(inset, top, size.width - 2 * inset, size.height - 2 * top)
                        val ring = Stroke(2.dp.toPx())
                        onDrawBehind {
                            when {
                                on -> print(shape, Tomo.Gold, grain)
                                waiting -> {
                                    drawPath(shape, mix(Tomo.Gold, Tomo.Control, .55f))
                                    drawPath(shape, Tomo.Gold, style = ring)
                                }
                            }
                        }
                    },
                )
                Column(Modifier.fitsHeight(air + 2.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Line(partName(index), 15.sp, 800, color = if (on) Tomo.Ink else if (blank) Tomo.QuietText else Tomo.Text)
                    if (blank) Line("copies ${PATTERN_LETTERS[groove.letter]}", 12.sp, 500, color = Tomo.QuietText)
                }
            }
        }
    }
}

/** His parts in the order they play. The plus puts the part he is in at the end, a tap on a place takes it out. */
@Composable
fun OrderRow(page: TapePage, modifier: Modifier = Modifier) = Row(modifier.height(48.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
    val groove = page.groove
    val grain = LocalGrain.current
    val air = LocalSizes.current.air
    val any = groove.song.isNotEmpty()
    if (any) SoftButton("In order", { page.parts.setSongOn(!groove.songOn) }, Modifier.height(48.dp), on = groove.songOn, textSize = 14.sp, spoken = "Play in order")
    val scroll = rememberScrollState()
    val wide = with(LocalDensity.current) { PLACE.toPx() }
    // What he hears or has just added is always there to see.
    LaunchedEffect(groove.songAt, groove.song.size, scroll.maxValue) {
        scroll.animateScrollTo((groove.songAt?.let { (wide * (it - 1.5f)).toInt() } ?: scroll.maxValue).coerceIn(0, scroll.maxValue))
    }
    if (any) Row(Modifier.weight(1f).horizontalScroll(scroll)) {
        groove.song.forEachIndexed { place, letter ->
            val on = place == groove.songAt
            Pressable(
                { page.parts.takeOutOfSong(place) }, Modifier.size(PLACE, 48.dp).semantics { selected = on },
                spoken = "Take out ${partName(letter)}, place ${place + 1} of ${groove.song.size}",
            ) {
                Spacer(Modifier.matchParentSize().drawWithCache {
                    val top = 3.dp.toPx() + air.toPx()
                    val shape = lozenge(2.dp.toPx(), top, size.width - 4.dp.toPx(), size.height - 2 * top)
                    onDrawBehind { print(shape, if (on) Tomo.Gold else Tomo.Control, grain.takeIf { on }) }
                })
                Line(PATTERN_LETTERS[letter], 17.sp, 800, color = if (on) Tomo.Ink else Tomo.Text)
            }
        }
    }
    if (any) AddToOrder(page, PATTERN_LETTERS[groove.letter], Modifier) else AddToOrder(page, "Add ${partName(groove.letter)} to the order", Modifier.weight(1f))
}

@Composable
private fun AddToOrder(page: TapePage, word: String, modifier: Modifier) = page.groove.letter.let { letter ->
    SoftButton(
        word, { if (!page.parts.addToSong(letter)) page.model.tell("$MOST_PLACES places is the most.") }, modifier.height(48.dp),
        glyph = Glyph.PLUS, glyphSize = 14.dp, textSize = 15.sp, spoken = "Add ${partName(letter)} to the order",
    )
}

private val PLACE = 48.dp
