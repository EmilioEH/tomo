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
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.emilioeh.tomo.contracts.GroovePart
import com.emilioeh.tomo.tape.TapePage
import com.emilioeh.tomo.tape.dim
import com.emilioeh.tomo.ui.Layout
import com.emilioeh.tomo.ui.parts.Pressable
import com.emilioeh.tomo.ui.theme.Line
import com.emilioeh.tomo.ui.theme.LocalGrain
import com.emilioeh.tomo.ui.theme.LocalSizes
import com.emilioeh.tomo.ui.theme.Tomo
import com.emilioeh.tomo.ui.theme.lozenge
import com.emilioeh.tomo.ui.theme.mix
import com.emilioeh.tomo.ui.theme.print

private val PATTERN_LETTERS = listOf("A", "B", "C", "D")

/** All tracks of the jam, or the squares of the chosen one. On the open screen this lies beside the pads. */
@Composable
fun ArrangeScreen(page: TapePage, forms: PartForms, frame: State<Long>, layout: Layout, modifier: Modifier = Modifier) {
    if (page.groove.steps) return StepsScreen(page, layout, modifier)
    val beside = layout == Layout.UNFOLDED
    Column(modifier.fillMaxSize().padding(horizontal = 4.dp)) {
        // Folded, this stands beside Tomo.
        if (layout != Layout.COVER) Row(Modifier.fillMaxWidth().padding(start = if (layout == Layout.COVER_SIDEWAYS) 16.dp else 0.dp, top = 4.dp, bottom = 4.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            if (beside) Line("Arrange", 21.sp, 800, Modifier.semantics { heading() })
            LettersRow(page, Modifier.weight(1f))
        }
        SongRow(page, Modifier.padding(start = if (layout == Layout.COVER_SIDEWAYS) 16.dp else 0.dp))
        val tracks: List<GroovePart?> = page.groove.tracks + if (page.groove.canAdd) listOf(null) else emptyList()
        val one: @Composable (GroovePart?, Modifier) -> Unit = { part, m ->
            if (part == null) AddPart(page.model::openAdd, m) else BigPart(
                part, page, forms, frame,
                // An empty one is there to be played.
                onTap = { if (!page.parts.tapPart(part)) { page.parts.choose(part); page.model.showArrange(false) } },
                onName = { page.model.tapPart(part) },
                onOptions = { page.model.openTrack(part) },
                onSteps = { page.model.openSteps(part) },
                modifier = m, small = true,
            )
        }
        if (layout == Layout.COVER_SIDEWAYS) return@Column Row(Modifier.fillMaxWidth().weight(1f).horizontalScroll(rememberScrollState())) {
            for (part in tracks) key(part) { one(part, Modifier.width(140.dp).fillMaxHeight()) }
        }
        val rows = tracks.chunked(3)
        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f)) {
            // Two rows fill the screen. With a third one that would get too small, all of them slide.
            val tall = maxOf(maxHeight / rows.size, 138.dp)
            Column(Modifier.fillMaxSize().then(if (tall * rows.size > maxHeight + 1.dp) Modifier.verticalScroll(rememberScrollState()) else Modifier)) {
                for (row in rows) Row(Modifier.fillMaxWidth().height(tall)) {
                    for (part in row) key(part) { one(part, Modifier.weight(1f).fillMaxHeight().padding(bottom = 5.dp)) }
                    repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

/**
 * The four letters. A tap goes to one, which swaps in at the next Bar 1 while it plays. With Song on, a tap puts it at the end of
 * the song.
 */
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
        PATTERN_LETTERS.forEachIndexed { index, letter ->
            val on = index == groove.letter
            val waiting = index == groove.queuedLetter
            val blank = groove.songOn && index !in groove.opened
            Pressable(
                onClick = {
                    if (!groove.songOn) page.parts.chooseLetter(index)
                    else if (!page.parts.addToSong(index)) page.model.tell(if (blank) "$letter is still empty. Turn Song off and open it first." else "A song has $MOST_PLACES places at most.")
                },
                modifier = Modifier.weight(1f).height(48.dp).dim(blank).semantics {
                    selected = on
                    if (waiting) stateDescription = "Next at Bar 1" else if (blank) stateDescription = "Still empty"
                },
                spoken = if (groove.songOn) "Add $letter to the song" else "Pattern $letter",
            ) {
                Spacer(
                    Modifier.matchParentSize().drawWithCache {
                        val inset = 3.dp.toPx()
                        val top = inset + air.toPx()
                        val shape = lozenge(inset, top, size.width - 2 * inset, size.height - 2 * top)
                        val ring = Stroke(2.dp.toPx())
                        onDrawBehind {
                            when {
                                groove.songOn -> Unit // where the music is, the song says
                                on -> print(shape, Tomo.Gold, grain)
                                waiting -> {
                                    drawPath(shape, mix(Tomo.Gold, Tomo.Control, .55f))
                                    drawPath(shape, Tomo.Gold, style = ring)
                                }
                            }
                        }
                    },
                )
                Line(if (groove.songOn) "+$letter" else letter, 17.sp, 800, color = if (on && !groove.songOn) Tomo.Ink else Tomo.Text)
            }
        }
    }
}

/** The switch that makes a song of the letters, and the song itself: its letters one after the other. A tap takes one out. */
@Composable
private fun SongRow(page: TapePage, modifier: Modifier) = Row(modifier.fillMaxWidth().height(48.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
    val groove = page.groove
    val grain = LocalGrain.current
    val air = LocalSizes.current.air
    Pressable({ page.parts.setSongOn(!groove.songOn) }, Modifier.height(48.dp).semantics { toggleableState = ToggleableState(groove.songOn) }, spoken = "Song") {
        Spacer(Modifier.matchParentSize().drawWithCache {
            val shape = lozenge(0f, air.toPx(), size.width, size.height - 2 * air.toPx())
            onDrawBehind { drawPath(shape, if (groove.songOn) Tomo.Chosen else Tomo.Control) }
        })
        Line("Song", 16.sp, 700, Modifier.padding(horizontal = 14.dp), if (groove.songOn) Tomo.Ink else Tomo.Text)
    }
    if (!groove.songOn || groove.song.isEmpty()) {
        Line(if (groove.songOn) "Tap letters above, in order" else if (groove.song.isEmpty()) "Puts your letters in a row" else groove.song.joinToString(" ") { PATTERN_LETTERS[it] }, 14.sp, 500, Modifier.weight(1f), Tomo.QuietText)
        return@Row
    }
    val scroll = rememberScrollState()
    val wide = with(LocalDensity.current) { PLACE.toPx() }
    // What he hears or has just added is always there to see.
    LaunchedEffect(groove.songAt, groove.song.size, scroll.maxValue) {
        scroll.animateScrollTo((groove.songAt?.let { (wide * (it - 2.5f)).toInt() } ?: scroll.maxValue).coerceIn(0, scroll.maxValue))
    }
    Row(Modifier.weight(1f).horizontalScroll(scroll), verticalAlignment = Alignment.CenterVertically) {
        groove.song.forEachIndexed { place, letter ->
            val on = place == groove.songAt
            Pressable(
                { page.parts.takeOutOfSong(place) }, Modifier.size(PLACE, 48.dp).semantics { selected = on },
                spoken = "Take out ${PATTERN_LETTERS[letter]}, place ${place + 1} of ${groove.song.size}",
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
}

private val PLACE = 48.dp
