package com.emilioeh.tomo.groove

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.emilioeh.tomo.audio.tape.LoopSnapshot
import com.emilioeh.tomo.audio.tape.LoopState
import com.emilioeh.tomo.contracts.GroovePart
import com.emilioeh.tomo.play.Key
import com.emilioeh.tomo.tape.LoopShape
import com.emilioeh.tomo.tape.Maker
import com.emilioeh.tomo.tape.StateMark
import com.emilioeh.tomo.tape.TapeUi
import com.emilioeh.tomo.tape.beatsIn
import com.emilioeh.tomo.tape.under
import com.emilioeh.tomo.tape.word
import com.emilioeh.tomo.ui.parts.Pressable
import com.emilioeh.tomo.ui.parts.SongTime
import com.emilioeh.tomo.ui.parts.squeeze
import com.emilioeh.tomo.ui.theme.Glyph
import com.emilioeh.tomo.ui.theme.GlyphIcon
import com.emilioeh.tomo.ui.theme.Line
import com.emilioeh.tomo.ui.theme.LocalGrain
import com.emilioeh.tomo.ui.theme.LocalLessMotion
import com.emilioeh.tomo.ui.theme.Side
import com.emilioeh.tomo.ui.theme.Tomo
import com.emilioeh.tomo.ui.theme.bar
import com.emilioeh.tomo.ui.theme.drawWord
import com.emilioeh.tomo.ui.theme.lozenge
import com.emilioeh.tomo.ui.theme.mix
import com.emilioeh.tomo.ui.theme.oneLine
import com.emilioeh.tomo.ui.theme.pebble
import com.emilioeh.tomo.ui.theme.print
import com.emilioeh.tomo.ui.theme.words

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

/** One of the four parts: a shape to tap, and its name in words. A tap on the words opens it. */
@Composable
fun PartPad(
    part: GroovePart,
    groove: GrooveUi,
    tape: TapeUi,
    fm1Ready: Boolean,
    time: SongTime,
    onTap: () -> Unit,
    /** Null leaves the button out, for the small ones beside Play. */
    onOpen: (() -> Unit)?,
    modifier: Modifier = Modifier,
    chosen: Boolean = false,
    behind: Color = Tomo.Night,
    wordSize: TextUnit = 19.sp,
) {
    val track = part.ordinal
    val loop = tape.now.loops[track]
    val now = groove.of(part)
    val state = stateOf(loop, now)
    val word = wordOf(state, loop, tape.now.playing)
    val under by remember(loop) { derivedStateOf { if (loop.state == LoopState.WAITING || loop.state == LoopState.RECORDING) loop.under("", time.beats.doubleValue) else "" } }
    val said = if (loop.state == LoopState.RECORDING && under.isNotEmpty()) under else word
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Pressable(onTap, Modifier.weight(1f).fillMaxWidth(), spoken = part.word, state = listOf(word, under).filter { it.isNotEmpty() }.joinToString(", ")) {
            if (now.hasNotes && loop.state == LoopState.EMPTY) PartShape(part, now, groove.key, loop.muted, groove.isOnFm1(part), tape, time, behind, Modifier.matchParentSize())
            else LoopShape(track, loop, Maker.of(loop, tape.now.source, fm1Ready), tape, time, behind, Modifier.matchParentSize())
        }
        if (onOpen == null) {
            Row(Modifier.padding(horizontal = 4.dp), Arrangement.spacedBy(5.dp), Alignment.CenterVertically) {
                StateMark(state, (wordSize.value * .9f).dp, if (state == LoopState.EMPTY || state == LoopState.MUTED) Tomo.QuietText else Tomo.Text, behind)
                Line(part.word, wordSize, 700, Modifier.weight(1f, fill = false), if (state == LoopState.EMPTY || state == LoopState.MUTED) Tomo.QuietText else Tomo.Text)
            }
        } else {
            val grain = LocalGrain.current
            val fill = if (chosen) Tomo.Violet else Tomo.Control
            val ink = if (chosen) Tomo.Ink else Tomo.Text
            val quiet = if (chosen) Tomo.Ink else Tomo.QuietText
            Pressable(onOpen, Modifier.fillMaxWidth(.78f).height(54.dp), spoken = "Open ${part.word}") {
                Spacer(Modifier.matchParentSize().drawWithCache {
                    val shape = lozenge(0f, 0f, size.width, size.height)
                    onDrawBehind { print(shape, fill, grain.takeIf { chosen }) }
                })
                Row(Modifier.fillMaxWidth().padding(start = 22.dp, end = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Line(part.word, wordSize, 800, color = ink)
                        Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                            if (state == LoopState.EMPTY) GlyphIcon(Glyph.PLUS, 11.dp, quiet, fill) else StateMark(state, 12.dp, quiet, fill)
                            Line(said, 14.sp, 600, color = quiet)
                        }
                    }
                    GlyphIcon(Glyph.NEXT, 15.dp, quiet, fill)
                }
            }
        }
    }
}

/** Notes inside a pebble: dots for drums, bars for a line, names for chords. What has sounded this round is dark. */
@Composable
private fun PartShape(part: GroovePart, now: PartNow, key: Key, muted: Boolean, onFm1: Boolean, tape: TapeUi, time: SongTime, behind: Color, modifier: Modifier) {
    val grain = LocalGrain.current
    val less = LocalLessMotion.current
    val measurer = rememberTextMeasurer()
    Spacer(
        modifier.drawWithCache {
            val z = minOf(size.height / .85f, size.width / .96f)
            val cx = size.width / 2
            val cy = maxOf(size.height / 2, size.height - z * .47f) + if (muted) z * .17f else 0f
            val w = z * .86f
            val h = z * if (muted) .46f else .82f
            val shape = pebble(if (part.ordinal % 2 == 0) Side.LEFT else Side.RIGHT, part.ordinal * 4.3f + 1, cx, cy, w, h)
            val base = if (onFm1) Tomo.Mint else Tomo.Coral
            val color = if (muted) mix(base, behind, .62f) else base
            val wide = w * .6f
            val left = cx - wide / 2
            val beats = now.beats.toFloat()
            val middle = Offset(cx, cy)

            val marks = ArrayList<FloatArray>() // x, y, width, height, and the beat it sounds on
            val names = ArrayList<Triple<androidx.compose.ui.text.TextLayoutResult, Float, Float>>()
            var tile = 0f
            when (part) {
                GroovePart.DRUMS -> {
                    val dot = (z * .026f).coerceIn(2.4.dp.toPx(), 6.dp.toPx())
                    for (one in now.timing.notes) {
                        val row = one.note.drum?.ordinal ?: continue
                        marks += floatArrayOf(left + one.beat.toFloat() / beats * wide - dot / 2, cy + (1.5f - row) * h * .13f - dot / 2, dot, dot, one.beat.toFloat())
                    }
                }
                GroovePart.RHYTHM -> {
                    val spans = chordSpans(now.timing.notes, now.beats, key)
                    val shown = spans.take(4)
                    val gap = z * .015f
                    tile = minOf(z * .24f, (w * .74f - gap * (shown.size - 1)) / shown.size)
                    val from = cx - (tile * shown.size + gap * (shown.size - 1)) / 2 + tile / 2
                    shown.forEachIndexed { i, span ->
                        names += Triple(measurer.oneLine(span.name, words((tile * .42f / density / fontScale).sp, 800, color), tile * .86f), from + i * (tile + gap), span.from.toFloat())
                    }
                }
                else -> {
                    val pitches = now.timing.notes.mapNotNull { it.note.place }.map(key.jam::note)
                    val low = pitches.min()
                    val high = maxOf(pitches.max(), low + 7)
                    val tall = (z * .03f).coerceIn(2.6.dp.toPx(), 7.dp.toPx())
                    val long = now.timing.notes.soundingBeats(part, now.beats)
                    for (one in now.timing.notes) {
                        val pitch = key.jam.note(one.note.place ?: continue)
                        val width = (long.getValue(one.at).toFloat() / beats * wide * .92f).coerceAtLeast(tall)
                        marks += floatArrayOf(left + one.beat.toFloat() / beats * wide, cy + (.5f - (pitch - low) / (high - low).toFloat()) * h * .42f - tall / 2, width, tall, one.beat.toFloat())
                    }
                }
            }
            onDrawBehind {
                val since = tape.now.beatsIn(time.beats.doubleValue)
                val at = if (since == null || since < 0) -1f else since.mod(now.beats.toDouble()).toFloat()
                val on = squeeze(time.beat.floatValue).takeIf { !less && !muted && tape.now.playing } ?: 0f
                fun ink(beat: Float) = if (at < 0 || beat <= at) Tomo.Ink else Tomo.Ink.copy(alpha = .4f)
                scale(1 + .035f * on, 1 - .03f * on, middle) {
                    print(shape, color, grain)
                    if (!muted) {
                        for (m in marks) bar(ink(m[4]), m[0], m[1], m[2], m[3], minOf(m[2], m[3]) / 2)
                        names.forEachIndexed { i, (name, x, from) ->
                            val until = names.getOrNull(i + 1)?.third ?: beats
                            bar(if (at < 0 || at in from..until) Tomo.Ink else Tomo.Ink.copy(alpha = .4f), x - tile / 2, cy - tile / 2, tile, tile, tile * .28f)
                            drawWord(name, x, cy)
                        }
                    }
                }
            }
        },
    )
}
