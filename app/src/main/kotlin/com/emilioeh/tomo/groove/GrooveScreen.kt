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

/** All tracks of the jam, or the squares of the chosen one. On the open screen this lies beside the pads. */
@Composable
fun ArrangeScreen(page: TapePage, forms: PartForms, frame: State<Long>, layout: Layout, modifier: Modifier = Modifier) {
    val beside = layout == Layout.UNFOLDED
    // Open, the squares lie beside the tracks on Arrange, and in their place beside the pads.
    if (page.groove.steps && !(beside && page.ui.page == Page.ARRANGE)) return StepsScreen(page, layout, modifier)
    Column(modifier.fillMaxSize().padding(horizontal = 4.dp)) {
        // Folded, this stands beside Tomo.
        if (beside && page.ui.page == Page.PLAY) LettersRow(page, Modifier.fillMaxWidth().padding(bottom = 6.dp))
        if (page.ui.page == Page.ARRANGE) OrderRow(page, Modifier.fillMaxWidth().padding(start = if (beside) 0.dp else 4.dp, bottom = 4.dp))
        val tracks: List<GroovePart?> = page.groove.tracks + if (page.groove.canAdd) listOf(null) else emptyList()
        val one: @Composable (GroovePart?, Modifier) -> Unit = { part, m ->
            if (part == null) AddPart(page.model::openAdd, m) else BigPart(
                part, page, forms, frame,
                // An empty one is there to be played.
                onTap = { if (!page.parts.tapPart(part)) { page.parts.choose(part); if (page.ui.page == Page.PLAY || !beside) page.model.openPage(Page.PLAY) } },
                onName = { page.model.tapPart(part) },
                onOptions = { page.model.openTrack(part) },
                onSteps = { if (beside) page.parts.openSteps(part) else page.model.openSteps(part) },
                modifier = m, small = true,
            )
        }
        if (layout == Layout.COVER_SIDEWAYS) return@Column Row(Modifier.fillMaxWidth().weight(1f).horizontalScroll(rememberScrollState())) {
            for (part in tracks) key(part) { one(part, Modifier.width(140.dp).fillMaxHeight()) }
        }
        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f)) {
            val across = if (tracks.size > 6 && maxWidth > 440.dp) 4 else 3
            val rows = tracks.chunked(across)
            // Two rows fill the screen. With a third one that would get too small, all of them slide.
            val tall = maxOf(maxHeight / rows.size, 138.dp)
            Column(Modifier.fillMaxSize().then(if (tall * rows.size > maxHeight + 1.dp) Modifier.verticalScroll(rememberScrollState()) else Modifier)) {
                for (row in rows) Row(Modifier.fillMaxWidth().height(tall)) {
                    for (part in row) key(part) { one(part, Modifier.weight(1f).fillMaxHeight().padding(bottom = 5.dp)) }
                    repeat(across - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

/** The four parts of a song. A new one begins as a copy of the one he comes from. A tap goes to one, which swaps in at the next Bar 1 while it plays. It also ends a song that plays. */
@Composable
fun LettersRow(page: TapePage, modifier: Modifier = Modifier) {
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
    SoftButton(
        if (any) PATTERN_LETTERS[groove.letter] else "Add ${partName(groove.letter)} to the order",
        { if (!page.parts.addToSong(groove.letter)) page.model.tell("$MOST_PLACES places is the most.") },
        (if (any) Modifier else Modifier.weight(1f)).height(48.dp), glyph = Glyph.PLUS, glyphSize = 14.dp, textSize = 15.sp, spoken = "Add ${partName(groove.letter)} to the order",
    )
}

private val PLACE = 48.dp
