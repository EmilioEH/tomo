package com.emilioeh.tomo.groove

import com.emilioeh.tomo.audio.groove.swings
import com.emilioeh.tomo.audio.groove.straight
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
import com.emilioeh.tomo.ui.theme.firstThatFits
import com.emilioeh.tomo.ui.words.LocalSay
import com.emilioeh.tomo.ui.words.Say
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToInt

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
    class Note(val at: NoteAt, val lane: Int, val beat: Double, val beats: Double, val name: String, /** When it sounds, which is later than its square if it swings. */ val heard: Double = beat)

    /** What he picked for the track, but a beat in threes always has three. */
    val squares: List<Int> = List(4) { if (now.timing.squares.getOrNull(bar * 4 + it) == 3) 3 else now.steps.squares }

    /** This much before a beat a note still belongs to it, and less where the squares are that small. */
    val early = if (now.steps == StepSize.THIRTY_SECONDS) EARLY / 2 else EARLY

    /** The beat of this bar that a note is on, for one a touch early too. */
    fun whole(beat: Double): Int = floor(beat + early).toInt().coerceIn(0, 3)

    /** Two rows can have the same letter. This is the upper one, and it gets a dot above it. */
    fun isHigh(lane: Int) = lane > 0 && lanes[lane].label == lanes[0].label

    val notes: List<Note> = run {
        val long = now.timing.notes.soundingBeats(kind, now.beats)
        now.timing.notes.mapNotNull { one ->
            // A note a touch early belongs to the square it was meant for, also across the bar line.
            val beat = (one.drawn - bar * 4 + early).mod(now.beats.toDouble()) - early
            val lane = lanes.indexOfFirst { it plays one.note }
            if (beat >= 4 - early || lane < 0) null
            else Note(one.at, lane, beat, (long[one.at] ?: minOf(DRUM, 1.0 / squares[whole(beat)])).coerceAtMost(4 - beat), lanes[lane].label.takeIf { one.note.sound != null } ?: nameOf(one.note, key), beat + one.beat - one.drawn)
        }
    }

    /** The square that a note is on, or null when it lies between two of them, as it can after he picked bigger ones. */
    fun squareOf(note: Note): Int? {
        val whole = whole(note.beat)
        val at = (note.beat - whole) * squares[whole]
        val nearest = at.roundToInt()
        return nearest.takeIf { it < squares[whole] && abs(at - nearest) / squares[whole] < minOf(.5 / squares[whole], EARLY) + 1e-6 }
    }

    /** How wide a note is at least: its whole square, or a small piece between two. It never covers the next one of [among]. */
    fun least(note: Note, among: List<Note>): Double {
        val whole = whole(note.beat)
        val of = squares[whole]
        val wide = if (squareOf(note) != null) 1.0 / of else 1.0 / maxOf(of, 4)
        val next = among.filter { it.beat > note.beat + .06 }.minOfOrNull { it.beat } ?: 4.0
        return minOf(wide, whole + 1 - note.beat, next - note.beat).coerceAtLeast(.1)
    }

    /** Where in the squares something is that sounds at [beat] of this bar. Swinging notes light up on their own squares. */
    fun drawnAt(beat: Double): Double = if (now.book.now.swings && now.timing.squares.getOrNull(bar * 4 + floor(beat).toInt()) != 3) floor(beat).let { it + straight(beat - it, now.swing) } else beat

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
        // A hair less than half a 16th, so that a 32nd that he tapped just before a beat stays where it is.
        const val EARLY = .125 - 1e-6
        private const val DRUM = .22

        fun of(part: GroovePart, groove: GrooveUi): StepBar {
            val now = groove.shown(part)
            val rhythm = groove.of(GroovePart.RHYTHM)
            val kind = groove.kind(part)
            val offered = lanesOf(kind, groove.key, groove.drumPads(part), groove.soundNames, groove.padChords)
            // Whatever else is in the part gets a row too, so that nothing sounds that cannot be seen.
            val more = now.timing.notes.map { it.note }.filter { note -> offered.none { it plays note } }.distinctBy { Triple(it.sound, it.place.takeIf { _ -> it.sound == null }, it.chord) }
                .map { nameOf(it, groove.key, groove.soundNames).let { name -> Lane(name, name, it.drum, it.place.takeIf { _ -> it.sound == null }, it.chord, it.sound ?: it.place?.soundSlot) } }
            val lanes = offered + more
            return StepBar(kind, now, lanes, groove.bar.coerceAtMost(now.bars - 1), chordSpans(rhythm.timing.notes, rhythm.beats, groove.key), lanes.map { it.pitch(groove.key.jam) }, groove.key)
        }
    }
}

/** Where everything lies: each row is a beat. */
private class Places(val size: Size, val label: Float, val gap: Float) {
    val rowHigh = size.height / 4
    private val wide = size.width - label

    /** From one place in a beat to another. */
    fun piece(beat: Int, from: Double, until: Double) =
        Rect(label + from.toFloat() * wide + gap / 2, beat * rowHigh + gap / 2, label + until.toFloat() * wide - gap / 2, (beat + 1) * rowHigh - gap / 2)

    fun square(beat: Int, k: Int, of: Int): Rect = piece(beat, k.toDouble() / of, (k + 1.0) / of)

    /** A note in the row of the beat [whole]. It ends at the edge. */
    fun note(whole: Int, beat: Double, beats: Double, least: Double): Rect = (beat - whole).let { piece(whole, it, it + maxOf(least, minOf(beats, 1 - it))) }

    /** The beat under a finger, with a fraction that may be a little below it. */
    fun at(point: Offset, early: Double): Double = (point.y / rowHigh).toInt().coerceIn(0, 3) + ((point.x - label) / wide).toDouble().coerceIn(-early, .999)
}

private class Drag(val at: NoteAt?, val lane: Int, val beat: Double, val beats: Double)

/**
 * The squares of one bar. Each row is a beat, and a tap puts in the chosen [lane]. The other notes are there with their
 * names, the other drums as small letters. Tap an empty square for a note, tap a note to take it out. Pull to the right for a long one.
 * Hold a note to change it, and slide it anywhere. Hold an empty square to choose three squares for its beat.
 */
@Composable
fun StepGrid(
    bar: StepBar,
    lane: Int,
    picked: NoteAt?,
    tape: TapeUi,
    time: SongTime,
    hot: Color,
    touch: StepTouch,
    modifier: Modifier = Modifier,
    partColor: Color = Tomo.Gold,
) {
    val say = LocalSay.current
    val grain = LocalGrain.current
    val measurer = rememberTextMeasurer()
    val haptics = LocalHapticFeedback.current
    val now by rememberUpdatedState(bar)
    val shownLane by rememberUpdatedState(lane)
    val does by rememberUpdatedState(touch)
    // All notes are in the squares, but drums can lie on top of each other.
    val everything = bar.kind != GroovePart.DRUMS
    fun StepBar.here(lane: Int) = if (everything) notes else notes.filter { it.lane == lane }
    var drag by remember { mutableStateOf<Drag?>(null) }

    fun places(size: Size, density: Float) = Places(size, 34 * density, 9 * density)

    BoxWithConstraints(modifier) {
        val density = LocalDensity.current.density
        val size = Size(constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat())
        Box(
            Modifier.size(maxWidth, maxHeight)
                .pointerInput(everything) {
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        down.consume()
                        val places = places(Size(this.size.width.toFloat(), this.size.height.toFloat()), density)
                        val bar = now
                        val onLane = shownLane
                        val onBeat = places.at(down.position, bar.early)
                        val there = bar.here(onLane)
                        val hit = there.lastOrNull { places.note(bar.whole(it.beat), it.beat, it.beats, bar.least(it, there)).inflate(places.gap / 2).contains(down.position) }
                        val of = bar.squares[floor(maxOf(0.0, onBeat)).toInt()]
                        val from = floor(maxOf(0.0, onBeat) * of + 1e-6) / of
                        var held = false
                        var moved = false
                        val slop = viewConfiguration.touchSlop * 1.4f

                        fun follow(point: Offset) {
                            val beat = places.at(point, bar.early)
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
                    val dark = mix(Tomo.Night, Tomo.Control, .8f)
                    val labels = List(4) { measurer.oneLine("${it + 1}", words(18.sp, 800, Tomo.QuietText), places.label) }
                    val sounding = if (hot == partColor) mix(partColor, Color.White, .34f) else hot
                    val moving = drag
                    val notes = bar.here(lane).map { note ->
                        if (moving?.at == note.at) StepBar.Note(note.at, note.lane, moving.beat, moving.beats, note.name) else note
                    } + listOfNotNull(moving?.takeIf { it.at == null }?.let { StepBar.Note(NoteAt(-1, -1), it.lane, it.beat, it.beats, bar.lanes[it.lane].label) })
                    val shapes = notes.map { note ->
                        val r = places.note(bar.whole(note.beat), note.beat, note.beats, bar.least(note, notes))
                        val seed = (note.at.index * 7 + note.at.take * 3 + note.lane) % 9
                        val path = if (r.width > r.height * 1.75f) lozenge(r.left, r.top, r.width, r.height)
                        else pebble(if (seed % 2 == 0) Side.LEFT else Side.RIGHT, seed * 2.1f + 1, r.center.x, r.center.y, r.width * 1.03f, r.height * 1.04f)
                        Triple(note, r, path)
                    }
                    // A note that is longer than its row goes on in the next one.
                    val rest = shapes.flatMap { (note) ->
                        (bar.whole(note.beat) + 1..3).filter { note.beat + note.beats > it + .06 }.map { note to places.note(it, it.toDouble(), note.beat + note.beats - it, .06) }
                    }
                    val dot = 2.6.dp.toPx()
                    val names = if (bar.kind != GroovePart.DRUMS) shapes.map { (note, r, _) -> measurer.firstThatFits(listOf(say.row(bar.lanes[note.lane]).takeIf { bar.lanes[note.lane].chord != null } ?: note.name, note.name), words(22.sp, 800, Tomo.Ink), r.width * .8f) } else null
                    // The other drums are there as small letters, on their square or between two.
                    val others = if (bar.kind == GroovePart.DRUMS) bar.notes.filter { it.lane != lane }.groupBy { note ->
                        val whole = bar.whole(note.beat)
                        val on = bar.squareOf(note)
                        val fine = if (on != null) bar.squares[whole] else maxOf(bar.squares[whole], 4)
                        Triple(whole, on ?: ((note.beat - whole) * fine + .5).toInt().coerceIn(0, fine - 1), fine)
                    }.map { (where, those) ->
                        val r = places.square(where.first, where.second, where.third)
                        val letters = those.map { it.lane }.distinct().sorted().joinToString(" ") { (if (say.friendly) SOUNDS else LETTERS)[DrumVoice.entries.getOrNull(it)] ?: "*" }
                        val covered = shapes.any { (_, note, _) -> note.contains(r.center) }
                        val y = if (covered) r.bottom - r.height * .2f else r.center.y
                        measurer.oneLine(letters, words(14.sp, 800, if (covered) Tomo.Ink else partColor), r.width) to Offset(r.center.x, y)
                    } else emptyList()
                    onDrawBehind {
                        val since = tape.now.beatsIn(time.tape.doubleValue)
                        val inPattern = if (since == null || since < 0) -1.0 else since.mod(bar.now.beats.toDouble()) - bar.bar * 4
                        val here = inPattern in 0.0..4.0
                        for (beat in 0..3) {
                            for (k in 0 until bar.squares[beat]) {
                                val r = places.square(beat, k, bar.squares[beat])
                                bar(if (bar.fits(lane, beat + k.toDouble() / bar.squares[beat])) light else dark, r.left, r.top, r.width, r.height, square)
                            }
                            val y = places.rowHigh * (beat + .5f)
                            drawWord(labels[beat], places.label * .38f, y)
                            if (here && inPattern.toInt() == beat) drawCircle(hot, 3.dp.toPx(), Offset(places.label * .38f, y + 16.dp.toPx()))
                        }
                        if (here) {
                            // The square that sounds now glows behind its note.
                            val beat = inPattern.toInt().coerceIn(0, 3)
                            val k = ((bar.drawnAt(inPattern) - beat) * bar.squares[beat]).toInt().coerceIn(0, bar.squares[beat] - 1)
                            val r = places.square(beat, k, bar.squares[beat])
                            val edge = 3.dp.toPx()
                            bar(hot.copy(alpha = .26f), r.left - edge, r.top - edge, r.width + 2 * edge, r.height + 2 * edge, square + edge)
                        }
                        for ((note, r) in rest) bar(if (here && inPattern >= note.heard && inPattern < note.heard + note.beats) sounding.copy(alpha = .5f) else partColor.copy(alpha = .42f), r.left, r.top, r.width, r.height, square)
                        shapes.forEachIndexed { i, (note, r, path) ->
                            val on = here && inPattern >= note.heard && inPattern < note.heard + maxOf(note.beats, .2)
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
        // For a screen reader every square is a button of its own, and so is a note between two of them.
        val where = places(size, density)
        val there = bar.here(lane)
        val onSquares = there.groupBy { note -> bar.squareOf(note)?.let { bar.whole(note.beat) to it } }
        for (beat in 0..3) for (k in 0 until bar.squares[beat]) {
            val of = bar.squares[beat]
            val note = onSquares[beat to k]?.first()
            Named(where.square(beat, k, of).inflate(where.gap / 2), density, "${bar.lanes[lane].spoken}, beat ${beat + 1}, square ${k + 1}", note != null) {
                if (note != null) touch.onNote(note.at) else touch.onSquare(lane, bar.bar * 4 + beat + k.toDouble() / of, 1.0 / of)
            }
        }
        for (note in onSquares[null].orEmpty()) {
            val beat = bar.whole(note.beat)
            Named(where.note(beat, note.beat, note.beats, bar.least(note, there)).inflate(where.gap / 2), density, "${bar.lanes[note.lane].spoken}, beat ${beat + 1}, between two squares", true) { touch.onNote(note.at) }
        }
    }
}

@Composable
private fun Named(r: Rect, density: Float, name: String, on: Boolean, onTap: () -> Unit) = Box(
    Modifier.offset((r.left / density).dp, (r.top / density).dp).size((r.width / density).dp, (r.height / density).dp).semantics {
        role = Role.Button
        contentDescription = name
        stateDescription = if (on) "On" else "Off"
        onClick { onTap(); true }
    },
)

private const val HOLD_MS = 380L
/** The same by the sound they make, see [Say.drum]. */
private val SOUNDS = mapOf(DrumVoice.KICK to "B", DrumVoice.SNARE to "Cr", DrumVoice.CLOSED_HAT to "T", DrumVoice.CLAP to "Cl")
private val LETTERS = mapOf(DrumVoice.KICK to "K", DrumVoice.SNARE to "S", DrumVoice.CLOSED_HAT to "H", DrumVoice.CLAP to "C")
