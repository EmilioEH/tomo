package com.emilioeh.tomo.ui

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
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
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
import com.emilioeh.tomo.audio.tape.LoopState
import com.emilioeh.tomo.contracts.GroovePart
import com.emilioeh.tomo.groove.FormPicture
import com.emilioeh.tomo.groove.PartForms
import com.emilioeh.tomo.groove.color
import com.emilioeh.tomo.groove.side
import com.emilioeh.tomo.groove.word
import com.emilioeh.tomo.tape.BarStrip
import com.emilioeh.tomo.tape.TapePage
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
import com.emilioeh.tomo.ui.theme.Side
import com.emilioeh.tomo.ui.theme.Tomo
import com.emilioeh.tomo.ui.theme.bar
import com.emilioeh.tomo.ui.theme.disc
import com.emilioeh.tomo.ui.theme.drawWord
import com.emilioeh.tomo.ui.theme.mix
import com.emilioeh.tomo.ui.theme.oneLine
import com.emilioeh.tomo.ui.theme.pebble
import com.emilioeh.tomo.ui.theme.print
import com.emilioeh.tomo.ui.theme.words
import kotlin.math.ceil

/** What goes on, in a few words, as the bar says it. */
fun TapePage.inWords(countingIn: Boolean): String {
    val now = tape.now
    val loop = now.loops[part.ordinal]
    val letter = groove.queuedLetter?.let { "ABCD"[it] }
    return when {
        groove.waiting || loop.state == LoopState.WAITING && loop.firstSeconds != null -> "Play when you're ready"
        recording && countingIn -> "Get ready: ${part.word}"
        loop.state == LoopState.WAITING -> "Get ready: ${part.word}"
        loop.overdub -> "Adding to ${part.word}"
        recording -> "Recording ${part.word}"
        now.pulled -> "Moving the tape"
        now.braking -> "Slowing down"
        letter != null -> "$letter is next"
        now.playing -> "Playing"
        canPlay -> "Paused"
        else -> "New jam"
    }
}

/** Play, record, the four parts and the mixer: the same on every page. [wide] is the open screen, which also has the key and the tempo. */
@Composable
fun JamBar(page: TapePage, forms: PartForms, frame: State<Long>, wide: Boolean, onMixer: () -> Unit, modifier: Modifier = Modifier, more: @Composable () -> Unit = {}) {
    val less = LocalLessMotion.current
    val now = page.tape.now
    val countingIn by remember(page) { derivedStateOf { page.tape.now.playing && page.time.beats.doubleValue < page.tape.now.zeroBeat } }
    Row(
        modifier.fillMaxWidth().height((80 * LocalDensity.current.fontScale.coerceIn(1f, 1.2f)).dp).drawBehind { drawRoundRect(Tomo.Bar, cornerRadius = CornerRadius(30.dp.toPx())) }.padding(horizontal = if (wide) 8.dp else 5.dp),
        Arrangement.spacedBy(if (wide) 10.dp else 5.dp),
        Alignment.CenterVertically,
    ) {
        val each = if (wide) 80.dp else 56.dp
        PlayButton(page, less, Modifier.size(each, 66.dp))
        RecordButton(page, countingIn, less, Modifier.size(each, 66.dp))
        Column(Modifier.weight(1f).padding(start = 2.dp)) {
            Row(Modifier.fillMaxWidth().height(25.dp).padding(start = 6.dp, end = 4.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                Line(page.inWords(countingIn), 14.sp, 700, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, if (page.recording) mix(Tomo.Record, Color.White, .35f) else Tomo.QuietText)
                if (page.canPlay || now.playing) BarStrip(now, page.time, Tomo.Gold, Modifier.weight(1f).fillMaxHeight().dragsTape(page, now.loopBars * 4).padding(vertical = if (now.pulled) 6.dp else 9.dp), 4.dp, Tomo.Line) else Spacer(Modifier.weight(1f))
            }
            Parts(page, forms, frame, less, Modifier.fillMaxWidth().weight(1f))
        }
        MixerButton(page, onMixer, Modifier.size(if (wide) 62.dp else 54.dp, 66.dp))
        if (wide) more()
    }
}

@Composable
private fun PlayButton(page: TapePage, less: Boolean, modifier: Modifier) {
    val grain = LocalGrain.current
    val playing = page.tape.now.playing
    val can = page.canPlay || playing
    val fill = if (can) Tomo.Gold else Tomo.Line
    Pressable(page.parts::playOrPause, modifier, spoken = if (playing) "Pause the jam" else "Play the jam", state = if (can) null else "Nothing to play yet") {
        Spacer(Modifier.matchParentSize().drawWithCache {
            val shape = pebble(Side.LEFT, 3f, size.width / 2, size.height / 2, size.width, size.height * .96f)
            onDrawBehind {
                val s = if (less || !playing) 0f else squeeze(page.time.beat.floatValue)
                scale(1 + .07f * s, 1 - .08f * s) { print(shape, fill, grain.takeIf { can }) }
            }
        })
        GlyphIcon(if (playing) Glyph.PAUSE else Glyph.PLAY, 26.dp, if (can) Tomo.Ink else Tomo.QuietText, fill)
    }
}

/** The only red thing in the app. */
@Composable
private fun RecordButton(page: TapePage, countingIn: Boolean, less: Boolean, modifier: Modifier) {
    val grain = LocalGrain.current
    val measurer = rememberTextMeasurer()
    val on = page.recording
    val part = page.part.word
    // He aims with the touch, and the click comes a moment after it.
    val touched = remember { longArrayOf(0) }
    Pressable({ page.parts.record(touched[0].takeIf { it != 0L } ?: page.model.phone.nanos); touched[0] = 0 }, modifier.touchedAt { touched[0] = it }, spoken = if (on) "Stop recording $part" else "Record $part") {
        Spacer(Modifier.matchParentSize().drawWithCache {
            val shape = pebble(Side.RIGHT, 5f, size.width / 2, size.height / 2, size.width, size.height * .96f)
            val count = (1..4).map { measurer.oneLine("$it", words((size.height * .5f / density / fontScale).sp, 900, Tomo.Ink), size.width) }
            val middle = Offset(size.width / 2, size.height / 2)
            val r = size.height * .15f
            onDrawBehind {
                val s = if (less || !on) 0f else squeeze(page.time.beat.floatValue)
                if (on) scale(1.13f + .05f * s, 1.11f + .05f * s) { drawPath(shape, mix(Tomo.Record, Tomo.Bar, .55f)) }
                print(shape, Tomo.Record, grain)
                val left = page.tape.now.zeroBeat - page.time.beats.doubleValue
                when {
                    on && countingIn && left > 0 -> drawWord(count[ceil(left).toInt().coerceIn(1, 4) - 1], middle.x, middle.y)
                    on -> bar(Tomo.Ink, middle.x - r, middle.y - r, 2 * r, 2 * r, r * .45f)
                    else -> disc(Tomo.Ink, middle.x, middle.y, r * 1.1f)
                }
            }
        })
    }
}

/** The four parts. A tap picks one, and every page is about it from then on. Holding one, or a tap on the picked one, opens its options. */
@Composable
private fun Parts(page: TapePage, forms: PartForms, frame: State<Long>, less: Boolean, modifier: Modifier) {
    val taffy = rememberTaffy(page.tape.chosen)
    val color = page.part.color
    val ring = page.recording
    val shape = remember { Path() }
    Row(
        modifier.drawBehind {
            val each = size.width / GroovePart.entries.size
            taffyPath(each * (taffy.lead.value + .5f), each * (taffy.tail.value + .5f), 0f, each - 4.dp.toPx(), size.height - 3.dp.toPx(), 18.dp.toPx(), shape)
            if (ring) drawPath(shape, Tomo.Record, style = Stroke(5.dp.toPx()))
            drawPath(shape, color)
        },
    ) {
        for (part in GroovePart.entries) {
            val on = part == page.part
            val full = page.has(part)
            val quiet = page.tape.now.isQuiet(part.ordinal)
            val onFm1 = page.groove.isOnFm1(part)
            val state = listOfNotNull(if (!full) "Empty" else if (quiet) "Muted" else null, if (onFm1) "Played by the FM-1" else null).joinToString(", ").ifEmpty { null }
            Pressable(
                { page.model.tapPart(part) }, Modifier.weight(1f).fillMaxHeight().semantics { selected = on }, spoken = if (on) "${part.word}, options" else part.word, state = state,
                onHold = { page.model.openTrack(part) }, holdWord = "Options for ${part.word}",
            ) {
                if (on) GlyphIcon(Glyph.MORE, 13.dp, Tomo.Ink, color, Modifier.align(Alignment.TopEnd).padding(top = 5.dp, end = 7.dp))
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    MiniForm(forms, part, frame, full || (on && ring), if (on) Tomo.Ink else if (full) part.color else Tomo.QuietText, if (quiet) (if (on) color else Tomo.Bar) else null, if (onFm1) (if (on) Tomo.Ink else Tomo.Mint) else null)
                    Line(part.word, 14.sp, 700, Modifier.padding(horizontal = 7.dp), if (on) Tomo.Ink else if (full) Tomo.Text else Tomo.QuietText)
                }
            }
        }
    }
}

@Composable
private fun MiniForm(forms: PartForms, part: GroovePart, frame: State<Long>, full: Boolean, color: Color, fadeTo: Color?, dot: Color?) {
    val picture = remember { FormPicture(16) }
    Spacer(Modifier.size(44.dp, 29.dp).drawWithCache {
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
private fun MixerButton(page: TapePage, onMixer: () -> Unit, modifier: Modifier) {
    val on = page.ui.mixer
    val ink = if (on) Tomo.Ink else Tomo.Text
    Pressable(onMixer, modifier.semantics { selected = on }, spoken = if (on) "Close the mixer" else "Open the mixer") {
        if (on) Spacer(Modifier.matchParentSize().drawBehind { drawRoundRect(Tomo.Chosen, cornerRadius = CornerRadius(22.dp.toPx())) })
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            GlyphIcon(Glyph.SLIDERS, 24.dp, ink, if (on) Tomo.Chosen else Tomo.Bar)
            Line("Mixer", 14.sp, 700, color = ink)
        }
    }
}
