package com.emilioeh.tomo.ui

import com.emilioeh.tomo.ui.theme.Sizes
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.emilioeh.tomo.Catches
import com.emilioeh.tomo.Sheet
import com.emilioeh.tomo.audio.tape.LoopState
import com.emilioeh.tomo.contracts.GroovePart
import com.emilioeh.tomo.groove.FormPicture
import com.emilioeh.tomo.groove.PartForms
import com.emilioeh.tomo.groove.color
import com.emilioeh.tomo.groove.side
import com.emilioeh.tomo.tape.BarStrip
import com.emilioeh.tomo.tape.TapePage
import com.emilioeh.tomo.tape.TapeStopButton
import com.emilioeh.tomo.tape.dim
import com.emilioeh.tomo.tape.dragsTape
import com.emilioeh.tomo.ui.parts.Pressable
import com.emilioeh.tomo.ui.parts.rememberTaffy
import com.emilioeh.tomo.ui.parts.squeeze
import com.emilioeh.tomo.ui.parts.taffyPath
import com.emilioeh.tomo.ui.parts.touchedAt
import com.emilioeh.tomo.ui.theme.Glyph
import com.emilioeh.tomo.ui.theme.GlyphIcon
import com.emilioeh.tomo.ui.theme.Line
import com.emilioeh.tomo.ui.theme.LocalGrain
import com.emilioeh.tomo.ui.theme.LocalLessMotion
import com.emilioeh.tomo.ui.theme.LocalSizes
import com.emilioeh.tomo.ui.theme.Side
import com.emilioeh.tomo.ui.theme.Tomo
import com.emilioeh.tomo.ui.theme.bar
import com.emilioeh.tomo.ui.theme.disc
import com.emilioeh.tomo.ui.theme.drawWord
import com.emilioeh.tomo.ui.theme.fitsHeight
import com.emilioeh.tomo.ui.theme.glyph
import com.emilioeh.tomo.ui.theme.mix
import com.emilioeh.tomo.ui.theme.oneLine
import com.emilioeh.tomo.ui.theme.pebble
import com.emilioeh.tomo.ui.theme.print
import com.emilioeh.tomo.ui.theme.words
import kotlin.math.ceil

/** What goes on, in a few words, as the bar says it. */
fun TapePage.inWords(countingIn: Boolean, moving: Boolean = false, performing: Int? = null): String {
    val now = tape.now
    val loop = now.loops[part.ordinal]
    val letter = groove.queuedLetter?.let { "ABCD"[it] }
    return when {
        groove.waiting || loop.state == LoopState.WAITING && loop.firstSeconds != null -> "Play when you're ready"
        recording && countingIn -> "Get ready: $name"
        loop.state == LoopState.WAITING -> "Get ready: $name"
        loop.overdub -> "Adding to $name"
        recording -> "Recording $name"
        moving -> "Keeping slider moves"
        performing != null -> "Performing ${performing / 60}:${"%02d".format(performing % 60)}"
        now.pulled -> "Moving the tape"
        now.braking -> "Slowing down"
        letter != null -> "$letter is next"
        now.playing && groove.songOn && groove.song.isNotEmpty() -> groove.songAt?.let { "Song, ${it + 1} of ${groove.song.size}" } ?: "Song starts at bar 1"
        now.playing -> "Playing"
        canPlay -> "Paused"
        else -> "New jam"
    }
}

/**
 * Play, slow down, record, all tracks, the mixer and the way out: the same on every page. Folded, the tracks have a row to themselves, so that
 * all eight of them can be seen and hit without sliding.
 */
@Composable
fun JamBar(page: TapePage, forms: PartForms, frame: State<Long>, layout: Layout, onMixer: () -> Unit, modifier: Modifier = Modifier) {
    val moves by page.model.sound.moves.state.collectAsState()
    val performing = page.model.performances.state.collectAsState().value.running
    val catches = page.ui.catches(beside = layout == Layout.UNFOLDED)
    val less = LocalLessMotion.current
    val countingIn by remember(page) { derivedStateOf { page.tape.now.playing && page.time.beats.doubleValue < page.tape.now.zeroBeat } }
    val sizes = LocalSizes.current
    // Room for bigger words, once they are bigger than these are small.
    val big = (LocalDensity.current.fontScale * (if (sizes.air > 0.dp) .86f else 1f)).coerceIn(1f, 1.2f)
    val wide = layout == Layout.UNFOLDED
    val back = modifier.fillMaxWidth().drawBehind { drawRoundRect(mix(Tomo.Bar, page.color, .2f * page.time.pulse.floatValue), cornerRadius = CornerRadius((if (wide) 30 else 26).dp.toPx())) }.padding(horizontal = if (wide) 8.dp else 5.dp)
    if (layout == Layout.COVER) Column(back.height((98 * big).dp).padding(vertical = 1.dp)) {
        Row(Modifier.fillMaxWidth().height(48.dp), Arrangement.spacedBy(4.dp), Alignment.CenterVertically) {
            val each = Modifier.size(54.dp, 48.dp)
            PlayButton(page, less, each)
            TapeStopButton(page, Modifier.size(62.dp, 48.dp), small = true)
            RecordButton(page, catches, moves.recording, countingIn, less, each)
            Column(Modifier.weight(1f).padding(start = 4.dp, end = 2.dp)) {
                WhatGoesOn(page, countingIn, moves.recording, performing, Modifier.height(18.dp))
                Bars(page, Modifier.fillMaxWidth().height(24.dp))
            }
            MixerButton(page, onMixer, Modifier.size(52.dp, 48.dp), small = true)
            ShareButton(page, performing != null, Modifier.size(52.dp, 48.dp), small = true)
        }
        Parts(page, forms, frame, less, Modifier.fillMaxWidth().weight(1f))
    } else Row(back.height(((if (wide) 80 else 68) * big).dp), Arrangement.spacedBy(if (wide) 8.dp else 5.dp), Alignment.CenterVertically) {
        val each = Modifier.size(if (wide) 74.dp else 54.dp, if (wide) 66.dp else 56.dp)
        PlayButton(page, less, each)
        TapeStopButton(page, Modifier.size(if (wide) 72.dp else 64.dp, if (wide) 66.dp else 56.dp), small = !wide)
        RecordButton(page, catches, moves.recording, countingIn, less, each)
        Column(Modifier.weight(1f).padding(start = 2.dp)) {
            Row(Modifier.fillMaxWidth().height(if (wide) 25.dp else 19.dp).padding(start = 6.dp, end = 4.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                WhatGoesOn(page, countingIn, moves.recording, performing, Modifier)
                Bars(page, Modifier.weight(1f).fillMaxHeight())
            }
            Parts(page, forms, frame, less, Modifier.fillMaxWidth().weight(1f))
        }
        MixerButton(page, onMixer, Modifier.size(if (wide) 58.dp else 54.dp, if (wide) 66.dp else 56.dp), small = !wide)
        ShareButton(page, performing != null, Modifier.size(if (wide) 58.dp else 54.dp, if (wide) 66.dp else 56.dp), small = !wide)
    }
}

@Composable
private fun WhatGoesOn(page: TapePage, countingIn: Boolean, moving: Boolean, performing: Int?, modifier: Modifier) =
    Line(page.inWords(countingIn, moving, performing), 14.sp, 700, modifier.semantics { if (performing == null) liveRegion = LiveRegionMode.Polite }, if (page.recording || moving || performing != null) mix(Tomo.Record, Color.White, .35f) else Tomo.QuietText)

/** Where the music is, to see and to drag like tape. */
@Composable
private fun Bars(page: TapePage, modifier: Modifier) {
    val now = page.tape.now
    if (page.canPlay || now.playing) BarStrip(now, page.time, Tomo.Gold, modifier.dragsTape(page, now.loopBars * 4).padding(vertical = if (now.pulled) 6.dp else 9.dp), 4.dp, Tomo.Line) else Spacer(modifier)
}

@Composable
private fun PlayButton(page: TapePage, less: Boolean, modifier: Modifier) {
    val grain = LocalGrain.current
    val playing = page.tape.now.playing
    val can = page.canPlay || playing
    val fill = if (can) Tomo.Gold else Tomo.Line
    val air = LocalSizes.current.air
    Pressable(page.parts::playOrPause, modifier, spoken = if (playing) "Pause the jam" else "Play the jam", state = if (can) null else "Nothing to play yet") {
        Spacer(Modifier.matchParentSize().drawWithCache {
            val shape = pebble(Side.LEFT, 3f, size.width / 2, size.height / 2, size.width, size.height * .96f - 2 * air.toPx())
            onDrawBehind {
                val s = if (less || !playing) 0f else squeeze(page.time.beat.floatValue)
                scale(1 + .07f * s, 1 - .08f * s) { print(shape, fill, grain.takeIf { can }) }
            }
        })
        GlyphIcon(if (playing) Glyph.PAUSE else Glyph.PLAY, LocalSizes.current.glyph(26.dp), if (can) Tomo.Ink else Tomo.QuietText, fill)
    }
}

/** The only red thing in the app. It keeps what is on the screen, and its picture says what that is: a dot for notes, sliders for moves. */
@Composable
private fun RecordButton(page: TapePage, catches: Catches, moving: Boolean, countingIn: Boolean, less: Boolean, modifier: Modifier) {
    val grain = LocalGrain.current
    val measurer = rememberTextMeasurer()
    val takes = page.recording
    val on = takes || moving
    val sliders = catches == Catches.MOVES
    // In a song the letter would change under his fingers.
    val locked = page.groove.songOn && catches == Catches.NOTES
    val idle = !on && (locked || sliders && !page.canPlay && !page.tape.now.playing)
    val what = if (takes || !moving && !sliders) page.name else "slider moves"
    val air = LocalSizes.current.air
    // He aims with the touch, and the click comes a moment after it.
    val touched = remember { longArrayOf(0) }
    Pressable(
        { page.model.record(catches, touched[0].takeIf { it != 0L } ?: page.model.phone.nanos); touched[0] = 0 }, modifier.dim(idle).touchedAt { touched[0] = it },
        spoken = if (on) "Stop recording $what" else "Record $what", state = if (!idle) null else if (locked) "Off while Song is on" else "Nothing to go with yet",
    ) {
        Spacer(Modifier.matchParentSize().drawWithCache {
            val shape = pebble(Side.RIGHT, 5f, size.width / 2, size.height / 2, size.width, size.height * .96f - 2 * air.toPx())
            val count = (1..4).map { measurer.oneLine("$it", words((size.height * .5f / density / fontScale).sp, 900, Tomo.Ink), size.width) }
            val middle = Offset(size.width / 2, size.height / 2)
            val r = size.height * .15f
            onDrawBehind {
                val s = if (less || !on) 0f else squeeze(page.time.beat.floatValue)
                if (on) scale(1.13f + .05f * s, 1.11f + .05f * s) { drawPath(shape, mix(Tomo.Record, Tomo.Bar, .55f)) }
                print(shape, Tomo.Record, grain)
                val left = page.tape.now.zeroBeat - page.time.beats.doubleValue
                when {
                    takes && countingIn && left > 0 -> drawWord(count[ceil(left).toInt().coerceIn(1, 4) - 1], middle.x, middle.y)
                    on -> bar(Tomo.Ink, middle.x - r, middle.y - r, 2 * r, 2 * r, r * .45f)
                    sliders -> glyph(Glyph.SLIDERS, middle.x, middle.y, r * 3.1f, Tomo.Ink, Tomo.Record)
                    else -> disc(Tomo.Ink, middle.x, middle.y, r * 1.1f)
                }
            }
        })
    }
}

/** All tracks, and a place to add one. A tap picks one, and every page is about it from then on. Holding one, or a tap on the picked one, opens its options. */
@Composable
private fun Parts(page: TapePage, forms: PartForms, frame: State<Long>, less: Boolean, modifier: Modifier) = BoxWithConstraints(modifier) {
    val groove = page.groove
    val tracks = groove.tracks
    val places = tracks.size + if (groove.canAdd) 1 else 0
    val taffy = rememberTaffy(tracks.indexOf(page.part).coerceAtLeast(0))
    val color = page.color
    val words = if (places > 6) 12.sp else 14.sp
    val ring = page.recording
    val shape = remember { Path() }
    // On its side, more than a few are too narrow for a finger, and then they slide.
    val slides = maxWidth / places < Sizes.TOUCH
    val scroll = rememberScrollState()
    val wide = with(LocalDensity.current) { NARROWEST.toPx() }
    if (slides) LaunchedEffect(page.part, scroll.maxValue) { scroll.scrollTo((wide * (tracks.indexOf(page.part) - 1.5f)).toInt().coerceIn(0, scroll.maxValue)) }
    Row(
        (if (slides) Modifier.fillMaxHeight().horizontalScroll(scroll).width(NARROWEST * places) else Modifier.fillMaxSize()).drawBehind {
            val each = size.width / places
            taffyPath(each * (taffy.lead.value + .5f), each * (taffy.tail.value + .5f), 0f, each - 4.dp.toPx(), size.height - 3.dp.toPx(), 18.dp.toPx(), shape)
            if (ring) drawPath(shape, Tomo.Record, style = Stroke(5.dp.toPx()))
            drawPath(shape, color)
        },
    ) {
        for (part in tracks) key(part) {
            val name = groove.name(part)
            val own = groove.color(part)
            val on = part == page.part
            val full = page.has(part)
            val quiet = page.tape.now.isQuiet(part.ordinal)
            val onFm1 = page.groove.isOnFm1(part)
            val state = listOfNotNull(if (!full) "Empty" else if (quiet) "Muted" else null, if (onFm1) "Played by the FM-1" else null).joinToString(", ").ifEmpty { null }
            Pressable(
                { page.model.tapPart(part) }, Modifier.weight(1f).fillMaxHeight().semantics { selected = on }, spoken = if (on) "$name, options" else name, state = state,
                onHold = { page.model.openTrack(part) }, holdWord = "Options for $name",
            ) {
                if (on) GlyphIcon(Glyph.MORE, 13.dp, Tomo.Ink, color, Modifier.align(Alignment.TopEnd).padding(top = 5.dp, end = 7.dp))
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    MiniForm(forms, part, frame, full || (on && ring), if (on) Tomo.Ink else if (full) own else Tomo.QuietText, if (quiet) (if (on) color else Tomo.Bar) else null, if (onFm1) (if (on) Tomo.Ink else Tomo.Mint) else null)
                    Line(name, words, 700, Modifier.padding(horizontal = if (places > 6) 2.dp else 5.dp), if (on) Tomo.Ink else if (full) Tomo.Text else Tomo.QuietText)
                }
            }
        }
        if (groove.canAdd) Pressable(page.model::openAdd, Modifier.weight(1f).fillMaxHeight(), spoken = "Add a track") {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                GlyphIcon(Glyph.PLUS, LocalSizes.current.glyph(20.dp), Tomo.QuietText, Tomo.Bar, Modifier.padding(vertical = 4.dp))
                Line("Add", words, 700, color = Tomo.QuietText)
            }
        }
    }
}

/** One track, where all of them slide. */
private val NARROWEST = 52.dp

@Composable
private fun MiniForm(forms: PartForms, part: GroovePart, frame: State<Long>, full: Boolean, color: Color, fadeTo: Color?, dot: Color?) {
    val picture = remember { FormPicture(16) }
    val sizes = LocalSizes.current
    Spacer(Modifier.size(sizes.glyph(40.dp), sizes.glyph(29.dp)).drawWithCache {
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

@Composable
private fun MixerButton(page: TapePage, onMixer: () -> Unit, modifier: Modifier, small: Boolean = false) {
    val on = page.ui.mixer
    val ink = if (on) Tomo.Ink else Tomo.Text
    Pressable(onMixer, modifier.semantics { selected = on }, spoken = if (on) "Close the mixer" else "Open the mixer") {
        if (on) Spacer(Modifier.matchParentSize().padding(vertical = LocalSizes.current.air).drawBehind { drawRoundRect(Tomo.Chosen, cornerRadius = CornerRadius(18.dp.toPx())) })
        Column(Modifier.fitsHeight(4.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(if (small) 1.dp else 6.dp)) {
            GlyphIcon(Glyph.SLIDERS, if (small) 17.dp else 24.dp, ink, if (on) Tomo.Chosen else Tomo.Bar)
            Line("Mixer", 14.sp, 700, color = ink)
        }
    }
}

/** The last step of a jam, one tap away from everywhere. While he performs it ends that. */
@Composable
private fun ShareButton(page: TapePage, performing: Boolean, modifier: Modifier, small: Boolean) = Pressable(
    { if (performing) page.model.performances.stop() else page.model.open(Sheet.SHARE) }, modifier, spoken = if (performing) "End the performance" else "Share or save",
) {
    if (performing) {
        Spacer(Modifier.matchParentSize().padding(vertical = LocalSizes.current.air).drawBehind { drawRoundRect(Tomo.Record, cornerRadius = CornerRadius(18.dp.toPx())) })
        Column(Modifier.fitsHeight(4.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(if (small) 1.dp else 6.dp)) {
            GlyphIcon(Glyph.STOP, if (small) 17.dp else 24.dp, Tomo.Ink, Tomo.Record)
            Line("End", 14.sp, 700, color = Tomo.Ink)
        }
    } else Column(Modifier.fitsHeight(4.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(if (small) 1.dp else 6.dp)) {
        GlyphIcon(Glyph.SHARE, if (small) 17.dp else 24.dp, Tomo.Text, Tomo.Bar)
        Line("Share", 14.sp, 700)
    }
}
