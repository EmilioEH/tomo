package com.emilioeh.tomo.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.emilioeh.tomo.Sheet
import com.emilioeh.tomo.audio.groove.soundSlot
import com.emilioeh.tomo.audio.tape.LoopState
import com.emilioeh.tomo.contracts.GrooveNote
import com.emilioeh.tomo.contracts.GroovePart
import com.emilioeh.tomo.groove.GrooveUi
import com.emilioeh.tomo.groove.PartLine
import com.emilioeh.tomo.groove.StepSize
import com.emilioeh.tomo.groove.color
import com.emilioeh.tomo.groove.jam
import com.emilioeh.tomo.groove.lanesOf
import com.emilioeh.tomo.groove.lines
import com.emilioeh.tomo.groove.nameOf
import com.emilioeh.tomo.groove.shown
import com.emilioeh.tomo.groove.soundingBeats
import com.emilioeh.tomo.play.chordOn
import com.emilioeh.tomo.play.name
import com.emilioeh.tomo.play.progressionChords
import com.emilioeh.tomo.tape.TapePage
import com.emilioeh.tomo.tape.beatsIn
import com.emilioeh.tomo.tape.dragsTape
import com.emilioeh.tomo.ui.parts.Pressable
import com.emilioeh.tomo.ui.theme.Line
import com.emilioeh.tomo.ui.theme.Tomo
import com.emilioeh.tomo.ui.theme.bar
import com.emilioeh.tomo.ui.theme.drawWord
import com.emilioeh.tomo.ui.theme.firstThatFits
import com.emilioeh.tomo.ui.theme.fitsHeight
import com.emilioeh.tomo.ui.theme.lozenge
import com.emilioeh.tomo.ui.theme.mix
import com.emilioeh.tomo.ui.theme.oneLine
import com.emilioeh.tomo.ui.theme.pick
import com.emilioeh.tomo.ui.theme.words
import com.emilioeh.tomo.ui.words.LocalSay
import com.emilioeh.tomo.ui.words.Say
import com.emilioeh.tomo.ui.words.peeks
import com.emilioeh.tomo.ui.words.rememberPeek

/** What goes on, in a few words. */
fun TapePage.inWords(countingIn: Boolean, moving: Boolean = false): String {
    val now = tape.now
    val loop = now.loops[part.ordinal]
    return when {
        loop.state == LoopState.NO_ROOM -> "No room. Erase a loop first."
        groove.waiting || loop.state == LoopState.WAITING && loop.firstSeconds != null -> "Play when you're ready"
        recording && countingIn || loop.state == LoopState.WAITING -> "Get ready: $name"
        loop.overdub -> "Adding to $name"
        recording -> "Recording $name"
        moving -> "Keeping slider moves"
        else -> ""
    }
}

/** How many beats lie across it: the whole jam, or more when the picked track is longer. */
private val TapePage.across: Int get() = maxOf(tape.now.loopBars, tape.loop.bars, groove.shown(part).bars) * 4

/**
 * The one timeline, over the full width and the same on every page: the jam from its first bar to its last, with a mark for each
 * bar, beat and step, the chords, what the picked track plays, and where the music is. He drags it like tape. At its end
 * is how long the jam is, which opens the rest of the setup. While he performs, that ends the performance.
 */
@Composable
fun Timeline(page: TapePage, wide: Boolean, modifier: Modifier = Modifier) {
    val performing = page.model.performances.state.collectAsState().value.running
    val moving = page.model.sound.moves.state.collectAsState().value.recording
    val countingIn by remember(page) { derivedStateOf { page.tape.now.playing && page.time.beats.doubleValue < page.tape.now.zeroBeat } }
    val said = page.inWords(countingIn, moving)
    Row(modifier.fillMaxWidth().height(if (wide) 60.dp else 52.dp).drawBehind { drawRoundRect(Tomo.Panel, cornerRadius = CornerRadius(16.dp.toPx())) }, verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f).fillMaxHeight()) {
            Music(page, wide, Modifier.fillMaxSize().dragsTape(page, page.across))
            Box(Modifier.semantics { liveRegion = LiveRegionMode.Polite }.padding(4.dp)) {
                if (said.isNotEmpty()) Box(Modifier.height(20.dp).drawBehind { drawPath(lozenge(0f, 0f, size.width, size.height), if (page.recording || moving) Tomo.Record else Tomo.Gold) }.padding(horizontal = 10.dp), Alignment.Center) {
                    Line(said, 13.sp, 700, Modifier.fitsHeight(1.dp), Tomo.Ink)
                }
            }
        }
        val end = Modifier.width(if (wide) 74.dp else 58.dp).fillMaxHeight()
        if (performing != null) Pressable(page.model.performances::stop, end, spoken = "End the recording") {
            Spacer(Modifier.matchParentSize().padding(4.dp).drawBehind { drawRoundRect(Tomo.Record, cornerRadius = CornerRadius(13.dp.toPx())) })
            Two("End", "${performing / 60}:${"%02d".format(performing % 60)}", Tomo.Ink, Tomo.Ink)
        } else page.tape.now.loopBars.let { bars ->
            val peek = rememberPeek()
            Pressable({ page.model.open(Sheet.SETUP) }, end.peeks(peek), spoken = "Set up the song: $bars bars") { Two(peek.say("Loop", "$bars"), peek.say("$bars bars", "bars"), Tomo.Text, Tomo.QuietText) }
        }
    }
}

@Composable
private fun Two(big: String, small: String, ink: Color, quiet: Color) = Column(Modifier.fitsHeight(5.dp), Arrangement.Center, Alignment.CenterHorizontally) {
    Line(big, 17.sp, 800, color = ink)
    Line(small, 13.sp, 600, color = quiet)
}

/** One thing that is played, with its place on the timeline. */
private class Mark(val beat: Double, val x: Float, val y: Float, val w: Float, val h: Float, val color: Color, val word: TextLayoutResult?)

/** The rows of the timeline: the chords on top, then the music, and the marks at its foot. */
private class Rows(size: Size, density: Density) {
    val top = with(density) { 15.dp.toPx() }
    val foot = with(density) { 10.dp.toPx() }
    val high = size.height - top - foot
    val inset = with(density) { 9.dp.toPx() }
    val across = size.width - 2 * inset
    val bottom = size.height
}

@Composable
private fun Music(page: TapePage, wide: Boolean, modifier: Modifier) {
    val groove = page.groove
    val part = page.part
    val tape = page.tape.now
    val measurer = rememberTextMeasurer()
    val beats = page.across
    val his = groove.shown(part)
    val bars = beats / 4
    val holds = "$bars ${if (bars == 1) "bar" else "bars"}. ${page.name}: " + when {
        page.holdsSound -> "a recording of ${page.tape.loop.bars} ${if (page.tape.loop.bars == 1) "bar" else "bars"}"
        his.hasNotes -> "${his.count} ${if (his.count == 1) "note" else "notes"}"
        else -> "nothing yet"
    }
    val chords = groove.progressionChords.map { it.name }
    val say = LocalSay.current
    val felt = groove.progressionChords.map(say::chord)
    Spacer(modifier.semantics { contentDescription = holds }.drawWithCache {
        val rows = Rows(size, this)
        val beat = rows.across / beats
        fun x(at: Double) = rows.inset + (at * beat).toFloat()
        val steps = stepsThatFit(beat / density, his.steps)
        // Never taller than its row, however big his words are.
        fun small(size: Float) = minOf(size * fontScale, 14f).div(fontScale).sp
        val spans = if (chords.isEmpty()) (0 until bars).map { Triple(it * 4.0, it * 4.0 + 4, listOf("${it + 1}")) } else chordSpans(groove, tape.loopBars, beats).map { (from, to, which) -> Triple(from, to, listOf(felt[which], chords[which])) }
        val names = spans.map { (from, to, word) -> Triple(from, to, measurer.firstThatFits(word, words(small(if (chords.isEmpty()) 11f else 13f), 700, Tomo.QuietText), ((to - from) * beat).toFloat() * .86f)) }
        val marks = if (page.holdsSound) emptyList() else marks(page, beats, rows, ::x, measurer, say)
        val behind = if (page.kind == GroovePart.DRUMS) emptyList() else groove.lines(part)
            .filter { it.part != part && it.sounds.isNotEmpty() && !tape.isQuiet(it.part.ordinal) && tape.loops[it.part.ordinal].bars == 0 }
            .flatMap { faint(it, groove, beats, rows, ::x) }
        val head = pick(0f, 0f, 7.dp.toPx(), 180f)
        val thin = 1.dp.toPx()
        onDrawBehind {
            ruler(rows, beats, steps, beat, wide)
            val since = tape.beatsIn(page.time.tape.doubleValue)
            val at = if (since == null || since < 0) -1.0 else since.mod(beats.toDouble())
            val round = if (since == null || since < 0) 0 else (since / beats).toInt()
            lightBeats(rows, beats, beat, page.time.pulse.floatValue)
            for (f in behind) if (f.round == round % f.of) bar(f.color, f.x, f.y, f.w, f.h, minOf(f.w, f.h) / 2)
            if (page.holdsSound) loudness(page, rows, beats)
            for (m in marks) {
                bar(if (at < 0 || m.beat <= at) m.color else mix(m.color, Tomo.Panel, .5f), m.x, m.y, m.w, m.h, if (m.word != null) m.h * .28f else minOf(m.w, m.h) / 2)
                if (m.word != null) drawWord(m.word, m.x + m.w / 2, m.y + m.h / 2)
            }
            for ((from, to, name) in names) {
                val here = chords.isNotEmpty() && at >= from && at < to
                drawWord(name, x(from) + 5 * thin + name.size.width / 2f, rows.top / 2 + thin, if (here) Tomo.Gold else Tomo.QuietText)
            }
            if (at >= 0) {
                bar(Tomo.Gold, x(at) - 1.25f * thin, 2 * thin, 2.5f * thin, rows.bottom - 4 * thin, thin)
                translate(x(at), 6 * thin) { drawPath(head, Tomo.Gold) }
            }
        }
    })
}

/** From which beat to which beat each chord of the progression goes on, over all of the timeline. */
internal fun chordSpans(groove: GrooveUi, loopBars: Int, beats: Int): List<Triple<Double, Double, Int>> {
    val spans = ArrayList<Triple<Double, Double, Int>>()
    for (i in 0 until beats * GRAIN) {
        val from = i / GRAIN.toDouble()
        val which = groove.chordOn(from + 1e-6, loopBars)
        val last = spans.lastOrNull()
        if (last == null || last.third != which) spans += Triple(from, from + 1.0 / GRAIN, which) else spans[spans.lastIndex] = last.copy(second = from + 1.0 / GRAIN)
    }
    return spans
}

/** Sixteen beats of chords in the shortest loop of two bars: each beat of them takes half a one. */
private const val GRAIN = 8

/** The smallest marks, in so many for each beat, that can still be told apart when a beat is so many dp wide. */
internal fun stepsThatFit(beatWide: Float, size: StepSize): Int = when (size) {
    StepSize.TRIPLETS -> listOf(3, 1)
    StepSize.FOURTHS -> listOf(1)
    else -> generateSequence(size.squares) { it / 2 }.takeWhile { it >= 1 }.toList()
}.firstOrNull { beatWide / it >= CLOSEST } ?: 1

private const val CLOSEST = 5f

/** Bars stand through the whole height, beats a little at the foot, and steps less. */
private fun DrawScope.ruler(rows: Rows, beats: Int, steps: Int, beat: Float, wide: Boolean) {
    val one = 1.dp.toPx()
    val foot = rows.bottom - 3 * one
    val tall = rows.foot * if (wide) 1f else .9f
    for (i in 0..beats * steps) {
        val x = rows.inset + i * beat / steps
        when {
            i % (steps * 4) == 0 -> bar(mix(Tomo.QuietText, Tomo.Panel, .25f), x - one, 4 * one, 2 * one, foot - 4 * one, one)
            i % steps == 0 -> bar(mix(Tomo.QuietText, Tomo.Panel, .2f), x - one, foot - tall, 2 * one, tall, one)
            else -> bar(mix(Tomo.QuietText, Tomo.Panel, .5f), x - one / 2, foot - tall * .55f, one, tall * .55f, one / 2)
        }
    }
}

/** The small marks of the beats light up a little on every beat and let go. The playhead lies on the one that sounds, so all of them do it. */
private fun DrawScope.lightBeats(rows: Rows, beats: Int, beat: Float, pulse: Float) {
    if (pulse <= 0) return
    val one = 1.dp.toPx()
    val tall = rows.foot * (.9f + .15f * pulse)
    for (i in 0..beats) drawRoundRect(Tomo.Gold, Offset(rows.inset + i * beat - one, rows.bottom - 3 * one - tall), Size(2 * one, tall), CornerRadius(one), alpha = MARKS_LIGHT * pulse)
}

private const val MARKS_LIGHT = .7f

/** What he put into the picked track, once for each time it goes round in the jam. */
private fun Density.marks(page: TapePage, beats: Int, rows: Rows, x: (Double) -> Float, measurer: TextMeasurer, say: Say): List<Mark> {
    val groove = page.groove
    val kind = page.kind
    val now = groove.heard(page.part)
    val jam = groove.key.jam
    val heard = now.timing.notes.sortedBy { it.beat }
    val chords = kind == GroovePart.RHYTHM || heard.any { it.note.chord != null }
    // From low to high: his own sounds lie above the drums, and strings above their chords.
    fun height(note: GrooveNote): Int = when {
        kind == GroovePart.SAMPLES -> note.sound ?: 0
        kind == GroovePart.DRUMS -> note.drum?.ordinal ?: (4 + (note.place?.soundSlot ?: 0))
        else -> note.place?.let(jam::note) ?: 0
    }
    val lanes = lanesOf(kind, groove.key)
    val lowest = if (chords) 40 else if (kind == GroovePart.SAMPLES) 0 else lanes.first().pitch(jam)
    val highest = if (chords) 90 else if (kind == GroovePart.SAMPLES) 5 else lanes.last().pitch(jam)
    val lines = heard.filter { it.note.chord == null }.map { height(it.note) }
    val low = minOf(lowest, lines.minOrNull() ?: Int.MAX_VALUE)
    val span = (maxOf(highest, lines.maxOrNull() ?: 0) - low).coerceAtLeast(1)
    val long = now.timing.notes.soundingBeats(kind, now.beats)
    val color = page.color
    val string = mix(color, Color.White, .6f)
    val thin = minOf(rows.high * .2f, 7.dp.toPx())
    var last = ""
    return (0 until maxOf(1, beats / now.beats)).flatMap { round -> heard.map { it to it.beat + round * now.beats } }.map { (one, beat) ->
        val chord = one.note.chord != null
        val h = if (chord) rows.high * .84f else thin
        val y = rows.top + if (chord) rows.high * .5f else rows.high * (.9f - .8f * (height(one.note) - low) / span)
        val from = x(beat)
        val wide = minOf(x(beat + (long[one.at] ?: .0)) - from - 1.dp.toPx(), x(beats.toDouble()) - from).coerceAtLeast(if (chord) 7.dp.toPx() else thin)
        val name = if (chord) nameOf(one.note, groove.key) else ""
        // Only the first of each chord carries its name.
        val word = if (name.isNotEmpty() && name != last && wide > 20.dp.toPx()) measurer.firstThatFits(listOf(say.note(one.note), name), words((h * .72f).toSp(), 800, Tomo.Ink), wide * .86f) else null
        if (chord) last = name
        Mark(beat, from, y - h / 2, wide, h, if (one.note.place?.soundSlot != null) Tomo.Sounds else if (chords && !chord) string else color, word)
    }.sortedBy { chords && it.h < rows.high * .5f }
}

/** A note of another track. When that one is longer, the timeline shows the stretch that sounds in this [round], [of] so many. */
private class Faint(val round: Int, val of: Int, val x: Float, val y: Float, val w: Float, val h: Float, val color: Color)

/** Lead lies along the top, Bass along the bottom and chords between them, so that they stay apart from his own. */
private fun Density.faint(line: PartLine, groove: GrooveUi, beats: Int, rows: Rows, x: (Double) -> Float): List<Faint> {
    val of = maxOf(1, line.beats / beats)
    val color = mix(groove.color(line.part), Tomo.Panel, .62f)
    val single = line.sounds.filter { it.chord == null }
    val low = single.minOfOrNull { it.pitch } ?: 0
    val span = maxOf(5, (single.maxOfOrNull { it.pitch } ?: 0) - low)
    val (from, room) = when (groove.kind(line.part)) {
        GroovePart.LEAD -> .08f to .2f
        GroovePart.BASS -> .74f to .2f
        else -> .34f to .32f
    }
    val found = ArrayList<Faint>()
    for (round in 0 until of) for (again in 0 until maxOf(1, beats / line.beats)) for (one in line.sounds) {
        val at = one.from + again * line.beats - round * beats
        if (at < 0 || at >= beats) continue
        val left = x(at)
        val h = if (one.chord != null) rows.high * .3f else 4.dp.toPx()
        val y = if (one.chord != null) rows.top + rows.high * .35f else rows.top + rows.high * (from + room * (1 - (one.pitch - low) / span.toFloat())) - h / 2
        found += Faint(round, of, left, y, (x(minOf(at + (one.until - one.from), beats - .01)) - left).coerceAtLeast(4.dp.toPx()), h, if (one.chord != null) mix(groove.color(line.part), Tomo.Panel, .78f) else color)
    }
    return found
}

/** A recording shows how loud it is, as often as it goes round in the jam. */
private fun DrawScope.loudness(page: TapePage, rows: Rows, beats: Int) {
    val loop = page.tape.loop
    val peaks = loop.peaks ?: return
    val most = (peaks.maxOrNull() ?: 0f).coerceAtLeast(.02f)
    val rounds = maxOf(1, beats / (loop.bars * 4).coerceAtLeast(1))
    val count = (96 / rounds).coerceAtLeast(8)
    val each = rows.across / rounds / count
    for (round in 0 until rounds) for (i in 0 until count) {
        val h = maxOf(2.dp.toPx(), rows.high * .94f * peaks[i * peaks.size / count] / most)
        bar(page.color, rows.inset + (round * count + i) * each, rows.top + (rows.high - h) / 2, each * .6f, h, each * .3f)
    }
}
