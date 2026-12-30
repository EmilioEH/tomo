package com.emilioeh.tomo.groove

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventTimeoutCancellationException
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.emilioeh.tomo.audio.groove.NoteAt
import com.emilioeh.tomo.contracts.DrumVoice
import com.emilioeh.tomo.contracts.GroovePart
import com.emilioeh.tomo.tape.beatsIn
import com.emilioeh.tomo.tape.TapeUi
import com.emilioeh.tomo.ui.parts.SongTime
import com.emilioeh.tomo.ui.theme.LocalGrain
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
import com.emilioeh.tomo.audio.groove.soundSlot
import kotlin.math.floor

/** What a finger on the squares asks for. Beats count from the start of the pattern. */
class StepTouch(
    val onSquare: (lane: Int, beat: Double, square: Double) -> Unit,
    val onNote: (NoteAt) -> Unit,
    val onHold: (NoteAt) -> Unit,
    val onHoldBeat: (beat: Int) -> Unit,
    val onDraw: (lane: Int, beat: Double, beats: Double) -> Unit,
    val onStretch: (NoteAt, beats: Double) -> Unit,
    val onMove: (NoteAt, beat: Double) -> Unit,
)

/** One bar of a part, ready to draw: which notes are in it and what its squares are. */
class StepBar(/** One of the first five. */ val kind: GroovePart, val now: PartNow, val lanes: List<Lane>, val bar: Int, private val chords: List<ChordSpan>, val pitches: List<Int>, val key: com.emilioeh.tomo.play.Key) {
    /** [beat] is in this bar and may be a little below zero, for a note just before it. */
    class Note(val at: NoteAt, val lane: Int, val beat: Double, val beats: Double, val name: String)

    val squares: List<Int> = List(4) { now.timing.squares.getOrElse(bar * 4 + it) { 4 } }

    /** Two rows can have the same letter. This is the upper one, and it gets a dot above it. */
    fun isHigh(lane: Int) = lane > 0 && lanes[lane].label == lanes[0].label

    val notes: List<Note> = run {
        val long = now.timing.notes.soundingBeats(kind, now.beats)
        now.timing.notes.mapNotNull { one ->
            // A note a touch early belongs to the square it was meant for, also across the bar line.
            val beat = (one.beat - bar * 4 + EARLY).mod(now.beats.toDouble()) - EARLY
            val lane = lanes.indexOfFirst { it plays one.note }
            if (beat >= 4 - EARLY || lane < 0) null
            else Note(one.at, lane, beat, (long[one.at] ?: DRUM).coerceAtMost(4 - beat), lanes[lane].label.takeIf { one.note.sound != null } ?: nameOf(one.note, key))
        }
    }

    /** The chord that the Rhythm part is on. */
    fun chordAt(beat: Double): ChordSpan? {
        if (chords.isEmpty()) return null
        val at = (bar * 4 + beat).mod(chords.last().until)
        return chords.firstOrNull { at >= it.from - 1e-6 && at < it.until }
    }

    val chordsHere: List<ChordSpan> get() {
        val round = chords.lastOrNull()?.until ?: return emptyList()
        val from = (bar * 4.0).mod(round)
        return chords.filter { it.until > from && it.from < from + 4 }.map { ChordSpan((it.from - from).coerceAtLeast(0.0), (it.until - from).coerceAtMost(4.0), it.name, it.notes) }
    }

    fun fits(lane: Int, beat: Double): Boolean = (kind == GroovePart.BASS || kind == GroovePart.LEAD) && chordAt(beat)?.notes?.contains(pitches[lane].mod(12)) == true

    companion object {
        const val EARLY = .125
        private const val DRUM = .22

        fun of(part: GroovePart, groove: GrooveUi): StepBar {
            val now = groove.shown(part)
            val rhythm = groove.of(GroovePart.RHYTHM)
            val kind = groove.kind(part)
            val offered = lanesOf(kind, groove.key, groove.drumPads(part), groove.soundNames)
            // Whatever else is in the part gets a row too, so that nothing sounds that cannot be seen.
            val more = now.timing.notes.map { it.note }.filter { note -> offered.none { it plays note } }.distinctBy { Triple(it.sound, it.place.takeIf { _ -> it.sound == null }, it.chord) }
                .map { nameOf(it, groove.key, groove.soundNames).let { name -> Lane(name, name, it.drum, it.place.takeIf { _ -> it.sound == null }, it.chord, it.sound ?: it.place?.soundSlot) } }
            val lanes = offered + more
            return StepBar(kind, now, lanes, groove.bar.coerceAtMost(now.bars - 1), chordSpans(rhythm.timing.notes, rhythm.beats, groove.key), lanes.map { it.pitch(groove.key.jam) }, groove.key)
        }
    }
}

/** Where everything lies. [rows] of squares, each showing [beatsWide] beats: four on the open screen, one folded. */
private class Places(val size: Size, val label: Float, val gap: Float, val beatGap: Float, val rows: Int, val beatsWide: Int, val folded: Boolean) {
    val rowHigh = size.height / rows
    private val beatWide = (size.width - label - beatGap * (beatsWide - 1)) / beatsWide

    private fun column(beat: Int) = label + (beat % beatsWide) * (beatWide + beatGap)
    private fun row(lane: Int, beat: Int) = if (folded) beat else rows - 1 - lane

    fun square(lane: Int, beat: Int, k: Int, of: Int): Rect {
        val wide = beatWide / of
        val x = column(beat) + k * wide
        val y = row(lane, beat) * rowHigh
        return Rect(x + gap / 2, y + gap / 2, x + wide - gap / 2, y + rowHigh - gap / 2)
    }

    fun note(lane: Int, beat: Double, beats: Double, of: Int): Rect {
        val whole = floor(beat + StepBar.EARLY).toInt().coerceIn(0, 3)
        val x = column(whole) + (beat - whole).toFloat() * beatWide
        val y = row(lane, whole) * rowHigh
        val least = beatWide / of
        // Folded, a line ends at the edge. Over several beats the gaps between them count too.
        val room = if (folded) (whole + 1 - beat).coerceAtLeast(1.0 / of) else beats
        val long = minOf(beats, room).toFloat() * beatWide + if (folded) 0f else floor(beat - whole + beats - 1e-6).toFloat().coerceAtLeast(0f) * beatGap
        return Rect(x + gap / 2, y + gap / 2, x + maxOf(least, long) - gap / 2, y + rowHigh - gap / 2)
    }

    /** The beat under a finger, as a number with a fraction, and the lane. */
    fun at(point: Offset, lane: Int): Pair<Int, Double> {
        val row = (point.y / rowHigh).toInt().coerceIn(0, rows - 1)
        val column = ((point.x - label) / (beatWide + beatGap)).toInt().coerceIn(0, beatsWide - 1)
        val part = ((point.x - label - column * (beatWide + beatGap)) / beatWide).toDouble().coerceIn(-StepBar.EARLY, .999)
        return if (folded) lane to row + part else rows - 1 - row to column + part
    }
}

private class Drag(val at: NoteAt?, val lane: Int, val beat: Double, val beats: Double)

/**
 * The squares of one bar. On the open screen there is a row for every lane. Folded, each row is a beat, and a tap puts in
 * the chosen [lane]. The other notes are there with their names, the other drums as small letters. Tap an empty square for a note, tap a note to take it out. Pull to the right for a long one.
 * Hold a note to change it, and slide it anywhere. Hold an empty square to choose three or four squares for its beat.
 */
@Composable
fun StepGrid(
    bar: StepBar,
    lane: Int,
    folded: Boolean,
    picked: NoteAt?,
    tape: TapeUi,
    time: SongTime,
    hot: Color,
    touch: StepTouch,
    modifier: Modifier = Modifier,
    partColor: Color = Tomo.Gold,
) {
    val grain = LocalGrain.current
    val measurer = rememberTextMeasurer()
    val haptics = LocalHapticFeedback.current
    val now by rememberUpdatedState(bar)
    val lanes = if (folded) 1 else bar.lanes.size
    val shownLane by rememberUpdatedState(lane)
    val does by rememberUpdatedState(touch)
    // Folded, all notes are in the squares, but drums can lie on top of each other.
    val everything = folded && bar.kind != GroovePart.DRUMS
    var drag by remember { mutableStateOf<Drag?>(null) }

    fun places(size: Size, density: Float) = if (folded) Places(size, 34 * density, 9 * density, 0f, 4, 1, true)
    else Places(size, (if (bar.kind == GroovePart.DRUMS) 62 else 44) * density, 6 * density, 8 * density, lanes, 4, false)

    BoxWithConstraints(modifier) {
        val density = LocalDensity.current.density
        val size = Size(constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat())
        Box(
            Modifier.size(maxWidth, maxHeight)
                .pointerInput(folded, lanes, everything) {
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        down.consume()
                        val places = places(Size(this.size.width.toFloat(), this.size.height.toFloat()), density)
                        val (onLane, onBeat) = places.at(down.position, shownLane)
                        fun squares(beat: Double) = now.squares[floor(beat).toInt().coerceIn(0, 3)]
                        val hit = now.notes.lastOrNull { (it.lane == onLane || everything) && places.note(it.lane, it.beat, it.beats, squares(maxOf(0.0, it.beat))).inflate(places.gap / 2).contains(down.position) }
                        val of = squares(maxOf(0.0, onBeat))
                        val from = floor(maxOf(0.0, onBeat) * of + 1e-6) / of
                        var held = false
                        var moved = false
                        val slop = viewConfiguration.touchSlop * 1.4f

                        fun follow(point: Offset) {
                            val (_, beat) = places.at(point, shownLane)
                            drag = when {
                                held && hit != null -> {
                                    Drag(hit.at, hit.lane, (hit.beat + beat - onBeat).coerceIn(-.1, 3.99), hit.beats)
                                }
                                hit != null -> Drag(hit.at, hit.lane, hit.beat, (beat + .5 / of - hit.beat).coerceAtLeast(.5 / of))
                                else -> Drag(null, onLane, from, (floor(beat * of + 1e-6) / of + 1.0 / of - from).coerceAtLeast(1.0 / of))
                            }
                        }

                        fun finish() {
                            val last = drag
                            drag = null
                            val start = now.bar * 4
                            when {
                                !moved && held -> Unit
                                !moved && hit != null -> does.onNote(hit.at)
                                !moved -> does.onSquare(onLane, start + from, 1.0 / of)
                                last == null -> Unit
                                held && hit == null -> Unit
                                held && last.at != null -> does.onMove(last.at, start + last.beat)
                                last.at != null -> does.onStretch(last.at, last.beats)
                                else -> does.onDraw(last.lane, start + last.beat, last.beats)
                            }
                        }

                        // Until he lifts his finger, moves it, or has held it for a while.
                        try {
                            withTimeout(HOLD_MS) {
                                while (true) {
                                    val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: return@withTimeout
                                    change.consume()
                                    if (!change.pressed) { finish(); return@withTimeout }
                                    if ((change.position - down.position).getDistance() > slop) { moved = true; follow(change.position); return@withTimeout }
                                }
                            }
                        } catch (_: PointerEventTimeoutCancellationException) {
                            if (hit != null) {
                                held = true
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                does.onHold(hit.at)
                            } else {
                                held = true
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                does.onHoldBeat(now.bar * 4 + floor(maxOf(0.0, onBeat)).toInt())
                            }
                        }
                        while (true) {
                            if (currentEvent.changes.none { it.id == down.id && it.pressed }) break
                            val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id }
                            if (change == null) { drag = null; break }
                            change.consume()
                            if (!change.pressed) { finish(); break }
                            if (!moved && (change.position - down.position).getDistance() > slop) moved = true
                            if (moved && !(held && hit == null)) follow(change.position)
                        }
                    }
                }
                .drawWithCache {
                    val places = places(this.size, density)
                    val square = 10.dp.toPx()
                    val light = mix(Tomo.Control, partColor, .26f)
                    val dark = mix(Tomo.Night, Tomo.Control, if (folded) .8f else .62f)
                    val rows = if (folded) listOf(lane) else bar.lanes.indices.toList()
                    val sizes = if (folded) 20 else if (bar.kind == GroovePart.DRUMS) 16 else 17
                    val labels = if (folded) List(4) { measurer.oneLine("${it + 1}", words(18.sp, 800, Tomo.QuietText), places.label) }
                    else bar.lanes.map { measurer.oneLine(it.label, words(sizes.sp, 800, Tomo.QuietText), places.label - 8.dp.toPx()) }
                    val sounding = if (hot == partColor) mix(partColor, Color.White, .34f) else hot
                    val moving = drag
                    val notes = bar.notes.filter { !folded || everything || it.lane == lane }.map { note ->
                        if (moving?.at == note.at) StepBar.Note(note.at, note.lane, moving.beat, moving.beats, note.name) else note
                    } + listOfNotNull(moving?.takeIf { it.at == null }?.let { StepBar.Note(NoteAt(-1, -1), it.lane, it.beat, it.beats, bar.lanes[it.lane].label) })
                    val shapes = notes.map { note ->
                        val of = bar.squares[floor(note.beat + StepBar.EARLY).toInt().coerceIn(0, 3)]
                        val r = places.note(note.lane, note.beat, note.beats, of)
                        val seed = (note.at.index * 7 + note.at.take * 3 + note.lane) % 9
                        val path = if (r.width > r.height * 1.75f) lozenge(r.left, r.top, r.width, r.height)
                        else pebble(if (seed % 2 == 0) Side.LEFT else Side.RIGHT, seed * 2.1f + 1, r.center.x, r.center.y, r.width * 1.03f, r.height * 1.04f)
                        Triple(note, r, path)
                    }
                    // Folded, a note that is longer than its row goes on in the next one.
                    val rest = if (!folded) emptyList() else shapes.flatMap { (note) ->
                        val first = floor(note.beat + StepBar.EARLY).toInt().coerceIn(0, 3)
                        (first + 1..3).filter { note.beat + note.beats > it + .06 }.map { note to places.note(note.lane, it.toDouble(), note.beat + note.beats - it, 16) }
                    }
                    val dot = 2.6.dp.toPx()
                    val names = if (folded && bar.kind != GroovePart.DRUMS) shapes.map { (note, r, _) -> measurer.oneLine(note.name, words(22.sp, 800, Tomo.Ink), r.width * .8f) } else null
                    // Folded, the other drums on a square are there as small letters.
                    val others = if (folded && bar.kind == GroovePart.DRUMS) bar.notes.filter { it.lane != lane }.groupBy { note ->
                        val beat = maxOf(0.0, note.beat)
                        val whole = floor(beat + StepBar.EARLY).toInt().coerceIn(0, 3)
                        whole to ((beat - whole) * bar.squares[whole] + .5).toInt().coerceIn(0, bar.squares[whole] - 1)
                    }.map { (where, those) ->
                        val r = places.square(lane, where.first, where.second, bar.squares[where.first])
                        val letters = those.map { it.lane }.distinct().sorted().joinToString(" ") { LETTERS[DrumVoice.entries.getOrNull(it)] ?: "*" }
                        val covered = shapes.any { (_, note, _) -> note.contains(r.center) }
                        val y = if (covered) r.bottom - r.height * .2f else r.center.y
                        measurer.oneLine(letters, words(14.sp, 800, if (covered) Tomo.Ink else partColor), r.width) to Offset(r.center.x, y)
                    } else emptyList()
                    onDrawBehind {
                        val since = tape.now.beatsIn(time.tape.doubleValue)
                        val inPattern = if (since == null || since < 0) -1.0 else since.mod(bar.now.beats.toDouble()) - bar.bar * 4
                        val here = inPattern in 0.0..4.0
                        rows.forEachIndexed { i, one ->
                            for (beat in 0..3) for (k in 0 until bar.squares[beat]) {
                                val r = places.square(one, beat, k, bar.squares[beat])
                                bar(if (bar.fits(one, beat + k.toDouble() / bar.squares[beat])) light else dark, r.left, r.top, r.width, r.height, square)
                            }
                            if (!folded) labels[one].let { drawWord(it, it.size.width / 2f + 4.dp.toPx(), places.square(one, 0, 0, 4).center.y); if (bar.isHigh(one)) drawCircle(Tomo.QuietText, dot * .8f, Offset(it.size.width / 2f + 4.dp.toPx(), places.square(one, 0, 0, 4).center.y - it.size.height * .55f)) }
                        }
                        if (folded) for (beat in 0..3) {
                            val on = here && inPattern.toInt() == beat
                            drawWord(labels[beat], places.label * .38f, places.square(lane, beat, 0, 4).center.y)
                            if (on) drawCircle(hot, 3.dp.toPx(), Offset(places.label * .38f, places.square(lane, beat, 0, 4).center.y + 16.dp.toPx()))
                        }
                        if (here) {
                            // The square that sounds now glows behind its note.
                            val beat = inPattern.toInt().coerceIn(0, 3)
                            val k = ((inPattern - beat) * bar.squares[beat]).toInt().coerceIn(0, bar.squares[beat] - 1)
                            val top = places.square(rows.last(), beat, k, bar.squares[beat])
                            val foot = places.square(rows.first(), beat, k, bar.squares[beat])
                            val edge = 3.dp.toPx()
                            bar(hot.copy(alpha = .26f), top.left - edge, minOf(top.top, foot.top) - edge, top.width + 2 * edge, maxOf(top.bottom, foot.bottom) - minOf(top.top, foot.top) + 2 * edge, square + edge)
                        }
                        for ((note, r) in rest) bar(if (here && inPattern >= note.beat && inPattern < note.beat + note.beats) sounding.copy(alpha = .5f) else partColor.copy(alpha = .42f), r.left, r.top, r.width, r.height, square)
                        shapes.forEachIndexed { i, (note, r, path) ->
                            val on = here && inPattern >= note.beat && inPattern < note.beat + maxOf(note.beats, .2)
                            val color = if (on) sounding else partColor
                            print(path, color, grain, alpha = if (note.at.take < 0) .8f else 1f)
                            if (note.at == picked) drawPath(path, Tomo.Text, style = Stroke(3.dp.toPx()))
                            names?.get(i)?.let {
                                drawWord(it, r.center.x, r.center.y)
                                if (bar.isHigh(note.lane)) drawCircle(Tomo.Ink, dot, Offset(r.center.x, r.center.y - it.size.height * .52f))
                            }
                        }
                        for ((letters, at) in others) drawWord(letters, at.x, at.y)
                    }
                },
        )
        // For a screen reader every square is a button of its own.
        val where = places(size, density)
        val rows = if (folded) listOf(lane) else bar.lanes.indices.toList()
        for (one in rows) for (beat in 0..3) for (k in 0 until bar.squares[beat]) {
            val of = bar.squares[beat]
            val r = where.square(one, beat, k, of).inflate(where.gap / 2)
            val start = beat + k.toDouble() / of
            val note = bar.notes.firstOrNull { (it.lane == one || everything) && it.beat >= start - .5 / of && it.beat < start + .5 / of }
            fun dp(px: Float): Dp = (px / density).dp
            Box(
                Modifier.offset(dp(r.left), dp(r.top)).size(dp(r.width), dp(r.height)).semantics {
                    role = Role.Button
                    contentDescription = "${bar.lanes[one].spoken}, beat ${beat + 1}, square ${k + 1}"
                    stateDescription = if (note != null) "On" else "Off"
                    onClick { if (note != null) touch.onNote(note.at) else touch.onSquare(one, bar.bar * 4 + start, 1.0 / of); true }
                },
            )
        }
    }
}

private const val HOLD_MS = 380L
private val LETTERS = mapOf(DrumVoice.KICK to "K", DrumVoice.SNARE to "S", DrumVoice.CLOSED_HAT to "H", DrumVoice.CLAP to "C")
