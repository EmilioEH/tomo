package com.emilioeh.tomo.groove

import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.emilioeh.tomo.audio.groove.soundSlot
import com.emilioeh.tomo.contracts.GroovePart
import com.emilioeh.tomo.play.Key
import com.emilioeh.tomo.tape.TapePage
import com.emilioeh.tomo.tape.beatsIn
import com.emilioeh.tomo.tape.dragsTape
import com.emilioeh.tomo.tape.progressOf
import com.emilioeh.tomo.ui.theme.Tomo
import com.emilioeh.tomo.ui.theme.bar
import com.emilioeh.tomo.ui.theme.drawWord
import com.emilioeh.tomo.ui.theme.mix
import com.emilioeh.tomo.ui.theme.oneLine
import com.emilioeh.tomo.ui.theme.pick
import com.emilioeh.tomo.ui.theme.words

private class Mark(val beat: Double, val x: Float, val y: Float, val w: Float, val h: Float, val sound: Boolean, val word: TextLayoutResult?)

/** What is in the chosen part, from its first bar to its last, and where the music is. */
@Composable
fun NoteStrip(page: TapePage, modifier: Modifier) = if (page.holdsSound) SoundStrip(page, modifier.dragsTape(page, page.tape.loop.bars * 4)) else Notes(page, modifier.dragsTape(page, page.groove.shown(page.part).beats))

@Composable
private fun Notes(page: TapePage, modifier: Modifier) {
    val groove = page.groove
    val part = page.part
    val kind = page.kind
    val now = groove.heard(part)
    val his = groove.shown(part)
    val measurer = rememberTextMeasurer()
    val tape = page.tape.now
    val said = if (his.hasNotes) "${his.count} ${if (his.count == 1) "note" else "notes"} in ${his.bars} ${if (his.bars == 1) "bar" else "bars"}" else "Nothing here yet"
    Spacer(modifier.semantics { contentDescription = said }.drawWithCache {
        val top = 12.dp.toPx()
        val gap = 7.dp.toPx()
        val high = size.height - top
        val barWide = (size.width - gap * (now.bars - 1)) / now.bars
        val inset = 7.dp.toPx()
        fun x(beat: Double): Float = (beat / 4).toInt().coerceAtMost(now.bars - 1).let { b -> b * (barWide + gap) + inset + ((beat - b * 4) / 4).toFloat() * (barWide - 2 * inset) }
        val jam = groove.key.jam
        val heard = now.timing.notes.sortedBy { it.beat }
        val chords = kind == GroovePart.RHYTHM || heard.any { it.note.chord != null }
        val drums = kind == GroovePart.DRUMS
        // From low to high: his own sounds lie above the drums, and strings above their chords.
        fun height(note: com.emilioeh.tomo.contracts.GrooveNote): Int = if (kind == GroovePart.SAMPLES) note.sound ?: 0 else if (drums) note.drum?.ordinal ?: (4 + (note.place?.soundSlot ?: 0)) else note.place?.let(jam::note) ?: 0
        val lanes = lanesOf(kind, groove.key)
        val lowest = if (chords) 40 else if (kind == GroovePart.SAMPLES) 0 else lanes.first().pitch(jam)
        val highest = if (chords) 90 else if (kind == GroovePart.SAMPLES) 5 else lanes.last().pitch(jam)
        val lines = heard.filter { it.note.chord == null }.map { height(it.note) }
        val low = minOf(lowest, lines.minOrNull() ?: Int.MAX_VALUE)
        val span = (maxOf(highest, lines.maxOrNull() ?: 0) - low).coerceAtLeast(1)
        val long = now.timing.notes.soundingBeats(kind, now.beats)
        var lastName = ""
        val marks = heard.map { one ->
            val chord = one.note.chord != null
            val thick = if (chord) high * .66f else minOf(high * .15f, 10.dp.toPx())
            val y = if (chord) top + high * .5f else top + high * (.86f - .72f * (height(one.note) - low) / span)
            val wide = (((long[one.at] ?: .0) / 4).toFloat() * (barWide - 2 * inset)).coerceAtLeast(if (chord) 9.dp.toPx() else thick)
            val from = x(one.beat)
            val name = if (chord) nameOf(one.note, groove.key) else ""
            // Only the first of each chord carries its name.
            val word = if (name.isNotEmpty() && name != lastName && wide > 20.dp.toPx()) measurer.oneLine(name, words(16.sp, 800, Tomo.Ink), wide * .86f) else null
            if (chord) lastName = name
            Mark(one.beat, from, y - thick / 2, minOf(wide, x(minOf(one.beat + 8, now.beats.toDouble())) - from + inset / 2), thick, one.note.place?.soundSlot != null, word)
        }.sortedBy { it.word == null && chords && it.h < high * .5f }
        val behind = if (drums) emptyList() else groove.lines(part).filter { it.part != part && it.sounds.isNotEmpty() && !tape.isQuiet(it.part.ordinal) && tape.loops[it.part.ordinal].bars == 0 }.flatMap { line -> faint(line, groove, now.beats, top, high, ::x, measurer) }
        val color = page.color
        val string = mix(color, androidx.compose.ui.graphics.Color.White, .6f)
        val dimmed = mix(color, Tomo.Control, .52f)
        val head = pick(0f, 0f, 8.dp.toPx(), 180f)
        onDrawBehind {
            for (b in 0 until now.bars) {
                val left = b * (barWide + gap)
                bar(Tomo.Control, left, top, barWide, high, 14.dp.toPx())
                for (beat in 1..3) bar(Tomo.Line, left + inset + beat * (barWide - 2 * inset) / 4 - 1.dp.toPx(), top + high * .1f, 2.dp.toPx(), high * .8f, 1.dp.toPx())
            }
            val since = tape.beatsIn(page.time.tape.doubleValue)
            val at = if (since == null || since < 0) -1.0 else since.mod(now.beats.toDouble())
            val round = if (since == null || since < 0) 0 else (since / now.beats).toInt()
            for (f in behind) if (f.round == round % f.of) {
                bar(f.color, f.x, f.y, f.w, f.h, minOf(f.w, f.h, 8.dp.toPx()) / 2)
                if (f.word != null) drawWord(f.word, f.x + f.word.size.width / 2f + 6.dp.toPx(), f.y + f.h / 2)
            }
            for (m in marks) {
                val base = if (m.sound) Tomo.Sounds else if (chords && m.h < high * .5f) string else color
                bar(if (at < 0 || m.beat <= at) base else if (base == color) dimmed else mix(base, Tomo.Control, .5f), m.x, m.y, m.w, m.h, if (m.h > high * .5f) m.h * .24f else minOf(m.w, m.h) / 2)
                if (m.word != null) drawWord(m.word, m.x + m.w / 2, m.y + m.h / 2)
            }
            if (at >= 0) {
                val line = x(at)
                bar(Tomo.Gold, line - 1.5.dp.toPx(), top - 4.dp.toPx(), 3.dp.toPx(), high + 6.dp.toPx(), 1.5.dp.toPx())
                translate(line, 7.dp.toPx()) { drawPath(head, Tomo.Gold) }
            }
        }
    })
}

/** A note of another part. When that part is longer, the strip shows the stretch that sounds in this [round], [of] so many. */
private class Faint(val round: Int, val of: Int, val x: Float, val y: Float, val w: Float, val h: Float, val color: Color, val word: TextLayoutResult?)

/** Lead lies along the top, Bass along the bottom and chords between them, so that they stay apart from his own. */
private fun Density.faint(line: PartLine, groove: GrooveUi, beats: Int, top: Float, high: Float, x: (Double) -> Float, measurer: TextMeasurer): List<Faint> {
    val of = maxOf(1, line.beats / beats)
    val color = mix(groove.color(line.part), Tomo.Control, .58f)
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
        val wide = (x(minOf(at + (one.until - one.from), beats - .01)) - left).coerceAtLeast(6.dp.toPx())
        val chord = one.chord != null
        val h = if (chord) high * .3f else 6.dp.toPx()
        val y = if (chord) top + high * .35f else top + high * (from + room * (1 - (one.pitch - low) / span.toFloat())) - h / 2
        val word = if (chord && wide > 34.dp.toPx()) measurer.oneLine(nameOf(one.note, groove.key), words(13.sp, 700, Tomo.QuietText), wide * .8f) else null
        found += Faint(round, of, left, y, wide, h, if (chord) mix(groove.color(line.part), Tomo.Control, .76f) else color, word)
    }
    return found
}

/** A recording shows how loud it is, from its start to its end. */
@Composable
private fun SoundStrip(page: TapePage, modifier: Modifier) {
    val loop = page.tape.loop
    val color = page.color
    val dimmed = mix(color, Tomo.Control, .52f)
    Spacer(modifier.semantics { contentDescription = "A recording of ${loop.bars} ${if (loop.bars == 1) "bar" else "bars"}" }.drawWithCache {
        val top = 12.dp.toPx()
        val high = size.height - top
        val peaks = loop.peaks
        val most = peaks?.maxOrNull()?.coerceAtLeast(.02f) ?: 1f
        val count = 64
        val each = (size.width - 20.dp.toPx()) / count
        onDrawBehind {
            bar(Tomo.Control, 0f, top, size.width, high, 14.dp.toPx())
            val past = page.tape.now.progressOf(loop, page.time.tape.doubleValue)
            if (peaks != null) for (i in 0 until count) {
                val h = maxOf(3.dp.toPx(), high * .8f * peaks[i * peaks.size / count] / most)
                bar(if (page.tape.now.playing && i / count.toFloat() > past) dimmed else color, 10.dp.toPx() + i * each, top + (high - h) / 2, each * .6f, h, each * .3f)
            }
        }
    })
}
