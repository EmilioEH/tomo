package com.emilioeh.tomo.groove

import com.emilioeh.tomo.ui.theme.LocalSizes
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import com.emilioeh.tomo.play.progressionChords
import com.emilioeh.tomo.play.rememberChordNow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.emilioeh.tomo.audio.groove.timing
import com.emilioeh.tomo.contracts.ChordQuality
import com.emilioeh.tomo.contracts.GrooveNote
import com.emilioeh.tomo.contracts.GroovePart
import com.emilioeh.tomo.play.Key
import com.emilioeh.tomo.play.isRich
import com.emilioeh.tomo.tape.TapePage
import com.emilioeh.tomo.tape.beatsIn
import com.emilioeh.tomo.ui.theme.Tomo
import com.emilioeh.tomo.ui.theme.bar
import com.emilioeh.tomo.ui.theme.disc
import com.emilioeh.tomo.ui.theme.drawWord
import com.emilioeh.tomo.ui.theme.oneLine
import com.emilioeh.tomo.ui.theme.pick
import com.emilioeh.tomo.ui.theme.words

/** One note or chord of a part, from [from] to [until] in the part's own beats. */
class LineNote(val part: GroovePart, /** One of the first five. */ val kind: GroovePart, val from: Double, val until: Double, val pitch: Int, val chord: ChordQuality?, val note: GrooveNote) {
    private val minor get() = chord?.minor == true

    /** A pad shows it: its own part's pads when they play just that, and another part's when it starts from the same note. */
    fun lights(lane: Lane, own: GroovePart, key: Key): Boolean = when {
        kind == GroovePart.SAMPLES || kind == GroovePart.DRUMS || lane.drum != null || lane.sound != null -> own == part && lane plays note && (note.sound == null || note.place == null)
        lane.strings == null || lane.pitch(key.jam).mod(12) != pitch.mod(12) -> false
        chord == null -> own != part || lane.chord == null
        chord.isRich || lane.strings.isRich -> chord == lane.strings // there can be two on one root
        else -> minor == lane.strings.minor
    }

    /** A string with this [pitch] shows it. All strings are a chord's own, so a chord only says something when all notes lie on them. */
    fun lightsString(pitch: Int, own: GroovePart, allNotes: Boolean): Boolean = when {
        kind == GroovePart.DRUMS || note.sound != null && (note.place == null || part != own) -> false
        chord == null -> if (part == own) pitch == this.pitch else pitch.mod(12) == this.pitch.mod(12)
        else -> allNotes && chord.steps.any { (this.pitch + it - pitch).mod(12) == 0 }
    }
}

/** All that a part plays in one round. */
class PartLine(val part: GroovePart, val beats: Int, val sounds: List<LineNote>) {
    fun at(beat: Double): List<LineNote> = beat.mod(beats.toDouble()).let { now -> sounds.filter { now >= it.from && now < it.until || now + beats < it.until } }
}

/** The lines of the parts that can be seen while [own] is played: itself, and of the others those with notes to match. */
fun GrooveUi.lines(own: GroovePart): List<PartLine> = tracks.filter { it == own || marks && kind(own) != GroovePart.DRUMS && kind(it) != GroovePart.DRUMS && kind(it) != GroovePart.SAMPLES }.map { part ->
    val now = heard(part)
    val heard = now.timing.notes.sortedBy { it.beat }
    val long = heard.soundingBeats(kind(part), now.beats)
    PartLine(part, now.beats, heard.map { one ->
        val pitch = one.note.place?.let(key.jam::note) ?: -1
        // The same note again has to blink, and a very short one still has to be seen.
        val again = heard.filter { it !== one && it.note.place == one.note.place && it.note.drum == one.note.drum && it.note.sound == one.note.sound }.minOfOrNull { (it.beat - one.beat).mod(now.beats.toDouble()).let { gap -> if (gap == 0.0) now.beats.toDouble() else gap } } ?: now.beats.toDouble()
        LineNote(part, kind(part), one.beat, one.beat + minOf(maxOf(SHORTEST_SEEN, long[one.at] ?: 0.0), maxOf(.06, again - DARK_BETWEEN)), pitch, one.note.chord, one.note)
    })
}

private const val SHORTEST_SEEN = .3
private const val DARK_BETWEEN = .08

/** What lights up right now: for each pad or string, one bit for each part that plays it. */
@Composable
fun rememberLit(page: TapePage, count: Int, isLit: (LineNote, Int) -> Boolean): State<List<Int>> {
    val lines = remember(page.groove, page.part) { page.groove.lines(page.part) }
    val tape = page.tape.now
    val holdsSound = page.tape.now.loops.map { it.bars > 0 }
    return remember(lines, tape.playing, tape.only, holdsSound, tape.loops.map { it.muted }, count, isLit) {
        val dark = List(count) { 0 }
        derivedStateOf {
            // As he hears it, which is a little after the phone thinks it sounds.
            val at = tape.beatsIn(page.time.tape.doubleValue - page.model.lateBeats) ?: return@derivedStateOf dark
            if (at < 0) return@derivedStateOf dark
            val now = lines.filter { !holdsSound[it.part.ordinal] && !tape.isQuiet(it.part.ordinal) }.flatMap { it.at(at) }
            if (now.isEmpty()) dark else List(count) { i -> now.fold(0) { bits, one -> if (isLit(one, i)) bits or (1 shl one.part.ordinal) else bits } }
        }
    }
}

/** Each part has a shape as well as a color, so that nobody has to go by color alone. */
fun DrawScope.partMark(kind: GroovePart, color: Color, x: Float, y: Float, r: Float) {
    disc(Tomo.Night, x, y, r * 1.5f)
    when (kind) {
        GroovePart.BASS -> disc(color, x, y, r)
        GroovePart.LEAD -> drawPath(pick(x, y, r * 1.12f), color)
        else -> bar(color, x - r * .88f, y - r * .88f, r * 1.76f, r * 1.76f, r * .3f)
    }
}

/** Over the pads: a lamp behind the letter of each pad that the loop plays, and the marks of the other parts above it. */
@Composable
fun PadLights(page: TapePage, lanes: List<Lane>, columns: Int, labelSize: TextUnit, modifier: Modifier, /** The words of all pads, where they are long and share one size with their pads. The air between those goes along. */ lengths: List<String>? = null, gapX: Dp = 0.dp) {
    val own = page.part
    val groove = page.groove
    val key = groove.key
    val others = remember(groove, own) { groove.others(own) }
    val names = lanes.map { it.label }
    val sizes = LocalSizes.current
    val lit = rememberLit(page, lanes.size, remember(names, own, key) { { one, i -> one.lights(lanes[i], own, key) } })
    val measurer = rememberTextMeasurer()
    Spacer(modifier.drawWithCache {
        val wide = size.width / columns
        val high = size.height / ((lanes.size + columns - 1) / columns)
        val style = words(sizes.words(labelSize), 800, Tomo.Ink)
        val fits = lengths?.minOfOrNull { measurer.oneLine(it.ifEmpty { "C" }, style, (wide - gapX.toPx()) * .74f).layoutInput.style.fontSize.value }
        val words = names.map { if (it.isEmpty()) null else measurer.oneLine(it, if (fits == null) style else style.copy(fontSize = fits.sp), wide * .72f) }
        val r = 7.dp.toPx()
        onDrawBehind {
            lit.value.forEachIndexed { i, parts ->
                if (parts == 0) return@forEachIndexed
                val x = wide * (i % columns + .5f)
                val y = high * (i / columns + .5f)
                val word = words[i]
                if (parts and (1 shl own.ordinal) != 0 && word != null) {
                    val h = minOf(high * .5f, word.size.height + 6.dp.toPx())
                    val w = maxOf(h, word.size.width + 22.dp.toPx())
                    bar(Tomo.Text, x - w / 2, y - h / 2, w, h, h / 2)
                    drawWord(word, x, y)
                }
                val some = others.filter { parts and (1 shl it.ordinal) != 0 }
                val room = minOf(r * 3.4f, wide * .9f / some.size.coerceAtLeast(1))
                some.forEachIndexed { k, part -> partMark(groove.kind(part), groove.color(part), x + (k - (some.size - 1) / 2f) * room, y - high * .33f, minOf(r, room / 3)) }
            }
        }
    })
}

/** The parts with notes beside the one he plays, always in the same order. */
private fun GrooveUi.others(own: GroovePart) = tracks.filter { it != own && kind(it) != GroovePart.DRUMS && kind(it) != GroovePart.SAMPLES }

/** Over the strings: a bright foot on each one that the loop plays, and above it the marks of the other parts. */
@Composable
fun StringLights(page: TapePage, pitches: List<Int>, letters: List<String>?, modifier: Modifier) {
    val own = page.part
    val groove = page.groove
    val all = groove.hasAllNotes(own)
    val others = remember(groove, own) { groove.others(own) }
    val lit = rememberLit(page, pitches.size, remember(pitches, own, all) { { one, i -> one.lightsString(pitches[i], own, all) } })
    // With all notes on the strings, those of the chord to follow have a gold ring.
    val chords = remember(groove.progression, groove.feeling, groove.key) { groove.progressionChords.map { chord -> chord.quality.steps.map { (chord.root + it) % 12 }.toSet() } }
    val chordNow = rememberChordNow(page)
    val measurer = rememberTextMeasurer()
    Spacer(modifier.drawWithCache {
        val room = size.width / pitches.size
        val foot = room * .34f
        val names = letters?.map { measurer.oneLine(it, words((room * .4f / density / fontScale).sp, 800, Tomo.Ink), room * .5f) }
        val r = minOf(6.dp.toPx(), room * .2f)
        val ring = Stroke(3.dp.toPx())
        onDrawBehind {
            if (all) chords.getOrNull(chordNow.value)?.let { notes ->
                pitches.forEachIndexed { i, pitch -> if (pitch.mod(12) in notes) drawCircle(Tomo.Gold, foot + 1.dp.toPx(), Offset(room * (i + .5f), size.height - foot), style = ring) }
            }
            lit.value.forEachIndexed { i, parts ->
                if (parts == 0) return@forEachIndexed
                val x = room * (i + .5f)
                val y = size.height - foot
                if (parts and (1 shl own.ordinal) != 0) {
                    disc(Tomo.Text, x, y, foot)
                    names?.get(i)?.let { drawWord(it, x, y) }
                }
                others.filter { parts and (1 shl it.ordinal) != 0 }.forEachIndexed { k, part -> partMark(groove.kind(part), groove.color(part), x, y - foot - r * (2 + 3.2f * k), r) }
            }
        }
    })
}
