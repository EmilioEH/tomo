package com.emilioeh.tomo.groove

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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.emilioeh.tomo.audio.groove.soundSlot
import com.emilioeh.tomo.audio.groove.timing
import com.emilioeh.tomo.audio.tape.LoopSnapshot
import com.emilioeh.tomo.audio.tape.LoopState
import com.emilioeh.tomo.contracts.GroovePart
import com.emilioeh.tomo.play.Key
import com.emilioeh.tomo.tape.TapePage
import com.emilioeh.tomo.tape.beatsIn
import com.emilioeh.tomo.tape.progressOf
import com.emilioeh.tomo.tape.stripesOf
import com.emilioeh.tomo.tape.under
import com.emilioeh.tomo.tape.word
import com.emilioeh.tomo.ui.parts.Pressable
import com.emilioeh.tomo.ui.theme.Glyph
import com.emilioeh.tomo.ui.theme.GlyphIcon
import com.emilioeh.tomo.ui.theme.Line
import com.emilioeh.tomo.ui.theme.LocalGrain
import com.emilioeh.tomo.ui.theme.Tomo
import com.emilioeh.tomo.ui.theme.bar
import com.emilioeh.tomo.ui.theme.drawWord
import com.emilioeh.tomo.ui.theme.glyph
import com.emilioeh.tomo.ui.theme.lozenge
import com.emilioeh.tomo.ui.theme.mix
import com.emilioeh.tomo.ui.theme.oneLine
import com.emilioeh.tomo.ui.theme.pebble
import com.emilioeh.tomo.ui.theme.print
import com.emilioeh.tomo.ui.theme.words
import kotlin.math.max
import kotlin.math.min

/** What a part is doing, in one state for both kinds of it. */
fun stateOf(loop: LoopSnapshot, part: PartNow): LoopState = when {
    loop.state != LoopState.EMPTY || !part.hasNotes -> loop.state
    loop.muted -> LoopState.MUTED
    else -> LoopState.PLAYING
}

/** In one or two words. A jam that stands still plays nothing. */
fun wordOf(state: LoopState, loop: LoopSnapshot, running: Boolean): String = when (state) {
    LoopState.EMPTY -> "Tap to start"
    LoopState.PLAYING -> if (running) "Playing" else "Ready"
    else -> loop.word()
}

/** One of the four parts: a living pebble to tap, and its name in words under it. Holding either opens the part's options. */
@Composable
fun BigPart(part: GroovePart, page: TapePage, forms: PartForms, frame: State<Long>, onTap: () -> Unit, onName: () -> Unit, onOptions: () -> Unit, onSteps: () -> Unit, modifier: Modifier = Modifier) {
    val loop = page.tape.now.loops[part.ordinal]
    val now = page.groove.shown(part)
    val onFm1 = page.groove.isOnFm1(part) && loop.bars == 0
    val chosen = part == page.part
    val takes = chosen && page.groove.recording
    val state = if (takes) LoopState.RECORDING else stateOf(loop, now)
    val word = if (takes) "Recording" else if (state != LoopState.MUTED && page.tape.now.isQuiet(part.ordinal) && page.has(part)) "Left out" else wordOf(state, loop, page.tape.now.playing)
    val under by remember(loop) { derivedStateOf { if (loop.state == LoopState.WAITING || loop.state == LoopState.RECORDING) loop.under("", page.time.beats.doubleValue) else "" } }
    val said = if (loop.state == LoopState.RECORDING && under.isNotEmpty()) under else word
    val options = "Options for ${part.word}"
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Pressable(
            onTap, Modifier.weight(1f).fillMaxWidth(), spoken = "${if (!page.has(part)) "Start" else if (loop.muted) "Unmute" else "Mute"} ${part.word}", state = listOf(word, under).filter { it.isNotEmpty() }.joinToString(", "),
            onHold = onOptions, holdWord = options,
        ) {
            Shape(part, page, forms, frame, page.has(part) || takes || loop.state == LoopState.WAITING || loop.state == LoopState.RECORDING, Modifier.matchParentSize())
        }
        val grain = LocalGrain.current
        val fill = if (chosen) part.color else Tomo.Control
        val ink = if (chosen) Tomo.Ink else Tomo.Text
        val quiet = if (chosen) Tomo.Ink else Tomo.QuietText
        Row(
            Modifier.padding(horizontal = 4.dp).widthIn(max = 232.dp).fillMaxWidth().height(52.dp).drawWithCache {
                val shape = lozenge(0f, 0f, size.width, size.height)
                onDrawBehind { print(shape, fill, grain.takeIf { chosen }) }
            },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Pressable(onName, Modifier.weight(1f).fillMaxHeight().semantics { selected = chosen }, spoken = if (chosen) options else "Pick ${part.word}", onHold = onOptions, holdWord = options) {
                Row(Modifier.fillMaxWidth().padding(start = 18.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Line(part.word, 17.sp, 800, color = ink)
                        Line(said, 14.sp, 600, color = quiet)
                    }
                    if (onFm1) Fm1Tag()
                }
            }
            Pressable(onSteps, Modifier.width(56.dp).fillMaxHeight(), spoken = "${part.word} steps") {
                Spacer(Modifier.size(44.dp, 36.dp).drawBehind { drawRoundRect(if (chosen) Tomo.Ink.copy(alpha = .16f) else Tomo.Line, cornerRadius = CornerRadius(14.dp.toPx())) })
                GlyphIcon(Glyph.GROOVE, 20.dp, ink, fill)
            }
        }
    }
}

/** Mint always means the FM-1. */
@Composable
fun Fm1Tag(modifier: Modifier = Modifier) = Line(
    "FM-1", 14.sp, 800,
    modifier.drawBehind { drawPath(lozenge(0f, 0f, size.width, size.height), Tomo.Mint) }.padding(horizontal = 9.dp, vertical = 4.dp),
    Tomo.Ink,
)

/** From left to right and top to bottom, in parts of the shape's own box. */
private class Seen(val beat: Double, val until: Double, val x: Float, val y: Float, val w: Float, val word: String = "", var set: TextLayoutResult? = null)

@Composable
private fun Shape(part: GroovePart, page: TapePage, forms: PartForms, frame: State<Long>, full: Boolean, modifier: Modifier) {
    val grain = LocalGrain.current
    val measurer = rememberTextMeasurer()
    val picture = remember { FormPicture(34) }
    val tape = page.tape.now
    val loop = tape.loops[part.ordinal]
    val quiet = tape.isQuiet(part.ordinal)
    val notes = page.groove.shown(part)
    val key = page.groove.key
    val stripes = remember(loop.peaks, loop.state) { loop.peaks?.let(::stripesOf) }
    val seen = remember(notes, key) { seenIn(part, notes, key) }
    Spacer(
        modifier.drawWithCache {
            // As big as fits, and never far above its name.
            val z = minOf(size.height / .96f, size.width / .96f)
            val cx = size.width / 2
            val cy = maxOf(size.height / 2, size.height - z * .5f)
            val empty = pebble(part.side, part.ordinal * 3f + 1, cx, cy, z * .6f, z * .74f)
            val dots = Stroke(maxOf(2.2.dp.toPx(), z * .011f), cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(1f, maxOf(6.5.dp.toPx(), z * .034f))))
            val w = z * .5f
            val h = z * .3f
            val tile = if (part == GroovePart.RHYTHM) minOf(z * .19f, w * 1.16f / seen.count { it.word.isNotEmpty() }.coerceAtLeast(3) - 3.dp.toPx()) else 0f
            val style = words((tile * .46f / density / fontScale).sp, 800, Color.White)
            for (one in seen) if (one.word.isNotEmpty() && tile > 0) one.set = measurer.oneLine(one.word, style, tile * .88f)
            val base = if (quiet) mix(part.color, Tomo.Night, .55f) else part.color
            val bright = mix(part.color, Color.White, .2f)
            onDrawBehind {
                if (!full) {
                    drawPath(empty, mix(part.color, Tomo.Night, .25f), style = dots)
                    glyph(Glyph.PLUS, cx, cy, z * .17f, Tomo.Text, Tomo.Night)
                    return@onDrawBehind
                }
                frame.value
                val one = forms[part]
                picture.draw(this, one.form, cx, cy, z * .92f * one.size, z * .88f * one.size, if (quiet) base else mix(base, bright, one.glow.coerceIn(0f, 1f)), grain)
                if (quiet) return@onDrawBehind
                val beats = page.time.tape.doubleValue
                if (stripes != null && loop.state != LoopState.EMPTY && loop.state != LoopState.WAITING) {
                    val past = tape.progressOf(loop, beats)
                    for (i in stripes.indices) {
                        val at = i / (stripes.size - 1f)
                        val gone = tape.playing && at <= past
                        if (loop.state == LoopState.RECORDING && !loop.overdub && !gone) continue
                        val wide = w / stripes.size * .56f
                        val tall = maxOf(wide, z * (.05f + .28f * stripes[i]))
                        bar(if (gone || !tape.playing) Tomo.Ink else Tomo.Ink.copy(alpha = .4f), cx - w / 2 + at * w - wide / 2, cy - tall / 2, wide, tall, wide / 2)
                    }
                    return@onDrawBehind
                }
                val since = tape.beatsIn(beats)
                val at = if (since == null || since < 0) -1.0 else since.mod(notes.beats.toDouble())
                var place = 0
                val names = if (tile > 0) seen.count { it.word.isNotEmpty() } else 0
                for (mark in seen) {
                    val on = at >= mark.beat && at < mark.until
                    val ink = if (on || at < 0) Tomo.Ink else Tomo.Ink.copy(alpha = .6f)
                    if (mark.word.isNotEmpty()) {
                        val step = tile + 3.dp.toPx()
                        val x = cx + (place++ - (names - 1) / 2f) * step
                        bar(ink, x - tile / 2, cy - tile * .58f, tile, tile * 1.16f, tile * .28f)
                        mark.set?.let { drawWord(it, x, cy, if (on) Tomo.Gold else Color.White) }
                    } else {
                        val r = z * .0145f * if (on) 1.6f else 1f
                        val x = cx - w / 2 + mark.x * w
                        val y = cy + h / 2 - mark.y * h
                        bar(ink, x, y - r, maxOf(r * 2, mark.w * w), r * 2, r)
                    }
                }
            }
        },
    )
}

/** What of a part is drawn on its shape: dots for drums, bars for notes, and up to four chords by name. */
private fun seenIn(part: GroovePart, notes: PartNow, key: com.emilioeh.tomo.play.Key): List<Seen> {
    val heard = notes.timing.notes
    val beats = notes.beats
    if (heard.isEmpty()) return emptyList()
    if (part == GroovePart.RHYTHM) {
        val spans = chordSpans(heard, beats, key).take(4)
        if (spans.isNotEmpty()) return spans.map { Seen(it.from, it.until, 0f, 0f, 0f, it.name) }
    }
    val drums = part == GroovePart.DRUMS
    val height = heard.map { one -> if (drums) one.note.drum?.ordinal ?: (4 + (one.note.place?.soundSlot ?: 0)) else one.note.place?.let(key.jam::note) ?: 0 }
    val low = height.min()
    val span = maxOf(height.max() - low, if (drums) 3 else 7).toFloat()
    val long = heard.soundingBeats(part, beats)
    return heard.mapIndexed { i, one ->
        val lasts = long[one.at] ?: .0
        Seen(one.beat, one.beat + maxOf(.3, lasts), (one.beat / beats).toFloat(), (height[i] - low) / span, (lasts / beats * .86).toFloat())
    }
}
