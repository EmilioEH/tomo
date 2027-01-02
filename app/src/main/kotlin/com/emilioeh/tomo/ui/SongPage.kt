package com.emilioeh.tomo.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.emilioeh.tomo.FASTEST_BPM
import com.emilioeh.tomo.SLOWEST_BPM
import com.emilioeh.tomo.Sheet
import com.emilioeh.tomo.contracts.Chord
import com.emilioeh.tomo.contracts.ChordStep
import com.emilioeh.tomo.groove.GrooveUi
import com.emilioeh.tomo.groove.chordsOf
import com.emilioeh.tomo.play.FEELING_BEATS
import com.emilioeh.tomo.play.Key
import com.emilioeh.tomo.play.Mood
import com.emilioeh.tomo.play.Scale
import com.emilioeh.tomo.play.chordIn
import com.emilioeh.tomo.play.feelingOf
import com.emilioeh.tomo.play.feelingsOf
import com.emilioeh.tomo.play.name
import com.emilioeh.tomo.play.progressionChords
import com.emilioeh.tomo.play.progressionPads
import com.emilioeh.tomo.play.progressionWord
import com.emilioeh.tomo.play.progressionsOf
import com.emilioeh.tomo.play.rememberChordNow
import com.emilioeh.tomo.play.spoken
import com.emilioeh.tomo.tape.TapePage
import com.emilioeh.tomo.ui.parts.ButtonRow
import com.emilioeh.tomo.ui.parts.Choice
import com.emilioeh.tomo.ui.parts.Choices
import com.emilioeh.tomo.ui.parts.Pressable
import com.emilioeh.tomo.ui.parts.SoftButton
import com.emilioeh.tomo.ui.parts.SunOrMoon
import com.emilioeh.tomo.ui.parts.goesAlong
import com.emilioeh.tomo.ui.parts.hills
import com.emilioeh.tomo.ui.parts.octave
import com.emilioeh.tomo.ui.parts.padShape
import com.emilioeh.tomo.ui.parts.pull
import com.emilioeh.tomo.ui.parts.steps
import com.emilioeh.tomo.ui.parts.ticks
import com.emilioeh.tomo.ui.theme.Glyph
import com.emilioeh.tomo.ui.theme.GlyphIcon
import com.emilioeh.tomo.ui.theme.Line
import com.emilioeh.tomo.ui.theme.LocalControl
import com.emilioeh.tomo.ui.theme.LocalGrain
import com.emilioeh.tomo.ui.theme.LocalSizes
import com.emilioeh.tomo.ui.theme.OnASheet
import com.emilioeh.tomo.ui.theme.Tomo
import com.emilioeh.tomo.ui.theme.fitsHeight
import com.emilioeh.tomo.ui.theme.lozenge
import com.emilioeh.tomo.ui.theme.mix
import com.emilioeh.tomo.ui.theme.pick
import com.emilioeh.tomo.ui.theme.print
import com.emilioeh.tomo.ui.words.mood
import kotlin.math.roundToInt

// What kind of song it is: its key, its chords, its tempo and its length. Each is set right on its own tile, and only the
// progressions, of which there are many, open as a list.

@Composable
fun SongPage(page: TapePage, layout: Layout, modifier: Modifier = Modifier) {
    val gap = 8.dp
    val chordNow = rememberChordNow(page)
    val tile: @Composable (SongPart, Modifier) -> Unit = { part, m -> Tile(page, part, chordNow, m) }
    Column(modifier.fillMaxSize().padding(horizontal = if (layout == Layout.UNFOLDED) 2.dp else 0.dp), Arrangement.spacedBy(gap)) {
        val rest = Modifier.fillMaxWidth().weight(1f)
        when {
            !page.ui.picksChords -> {
                val rows = if (layout == Layout.COVER_SIDEWAYS) listOf(SongPart.entries) else SongPart.entries.chunked(2)
                for (two in rows) Row(rest, Arrangement.spacedBy(gap)) { for (one in two) tile(one, Modifier.weight(1f).fillMaxHeight()) }
                if (page.ui.askedBpm != null) AskedBpm(page) else ButtonRow(Modifier.fillMaxWidth()) {
                    SoftButton("Metronome", { page.model.setMetronome(!page.ui.metronome) }, Modifier.weight(1f).height(50.dp), on = page.ui.metronome, textSize = 16.sp)
                    SoftButton("Settings", { page.model.open(Sheet.SETUP) }, Modifier.weight(1f).height(50.dp), textSize = 16.sp, spoken = "Settings: recording, sound output, Kid Lock")
                }
            }
            layout == Layout.UNFOLDED -> Row(rest, Arrangement.spacedBy(gap)) {
                Column(Modifier.width(300.dp).fillMaxHeight(), Arrangement.spacedBy(gap)) { for (one in SongPart.entries - SongPart.CHORDS) tile(one, Modifier.fillMaxWidth().weight(1f)) }
                Progressions(page, chordNow, Modifier.weight(1f).fillMaxHeight())
            }
            else -> Progressions(page, chordNow, rest)
        }
    }
}

private enum class SongPart { KEY, CHORDS, TEMPO, LENGTH }

/** How long a loop can be. */
private val BARS = listOf(2, 4, 8, 16)

/** One of the four: its real name, what it is now, and a picture of that, which he can take hold of. */
@Composable
private fun Tile(page: TapePage, part: SongPart, chordNow: State<Int>, modifier: Modifier) {
    val back = modifier.drawBehind { drawRoundRect(Tomo.Bar, cornerRadius = CornerRadius(20.dp.toPx())) }
    OnASheet {
        when (part) {
            SongPart.KEY -> KeyTile(page, back)
            SongPart.CHORDS -> ChordsTile(page, chordNow, back)
            SongPart.TEMPO -> TempoTile(page, back)
            SongPart.LENGTH -> LengthTile(page, back)
        }
    }
}

@Composable
private fun TileHead(name: String, now: String) = Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
    Line(name, 20.sp, 800, Modifier.weight(1f))
    Line(now, 17.sp, 800, color = Tomo.Gold)
}

private val INSIDE = Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 10.dp)

/** All that he sets here works the same way: he taps or slides on the picture, and minus and plus go one step. */
@Composable
private fun SetTile(
    name: String, now: String, at: Float, onAt: (Float) -> Unit, less: String, more: String, onStep: (Int) -> Unit, modifier: Modifier, enabled: Boolean = true,
    /** Null where the picture alone is enough. */ between: (@Composable () -> Unit)?, picture: DrawScope.(Rect) -> Unit,
) = Column(modifier.then(INSIDE), Arrangement.spacedBy(6.dp)) {
    TileHead(name, now)
    val slides = if (!enabled) Modifier else Modifier.goesAlong(at, onAt, null) { it.x / size.width.coerceAtLeast(1) }
    Spacer(
        Modifier.fillMaxWidth().weight(1f).then(slides)
            .semantics {
                contentDescription = name
                stateDescription = now
                progressBarRangeInfo = ProgressBarRangeInfo(at, 0f..1f)
                if (enabled) setProgress { onAt(it.coerceIn(0f, 1f)); true }
            }
            .drawBehind { minOf(size.height, (if (between == null) 116 else 78).dp.toPx()).let { high -> picture(Rect(Offset(0f, (size.height - high) / 2), Size(size.width, high))) } },
    )
    if (enabled && between != null) Row(Modifier.fillMaxWidth().height(48.dp), Arrangement.spacedBy(4.dp), Alignment.CenterVertically) {
        SoftButton("", { onStep(-1) }, Modifier.width(48.dp).height(48.dp), glyph = Glyph.MINUS, glyphSize = 16.dp, spoken = less)
        Box(Modifier.weight(1f).fillMaxHeight()) { between() }
        SoftButton("", { onStep(1) }, Modifier.width(48.dp).height(48.dp), glyph = Glyph.PLUS, glyphSize = 16.dp, spoken = more)
    }
}

/** An octave of a keyboard. The gold one is home. */
@Composable
private fun KeyTile(page: TapePage, modifier: Modifier) {
    val key = page.groove.key
    val put = page.model.play::setKey
    val minor = key.scale == Scale.MINOR
    SetTile(
        "Key", key.name, (key.root + .5f) / 12, { to -> (to * 12).toInt().coerceIn(0, 11).let { if (it != page.model.play.state.value.key.root) put(key.copy(root = it)) } },
        "Key one half step down", "Key one half step up", { put(key.copy(root = (key.root + it).mod(12))) }, modifier,
        between = {
            BoxWithConstraints { val wide = maxWidth > 62.dp; Pressable(
                { put(key.copy(scale = if (minor) Scale.MAJOR else Scale.MINOR)) }, Modifier.fillMaxSize().tileButton(),
                spoken = if (minor) "Minor. Change to major" else "Major. Change to minor",
            ) {
                Row(Modifier.padding(horizontal = 2.dp), Arrangement.spacedBy(5.dp), Alignment.CenterVertically) {
                    if (wide) SunOrMoon(minor, 20.dp, Tomo.Gold)
                    Line(if (minor) "Minor" else "Major", 15.sp, 700)
                }
            } }
        },
    ) { where -> octave(key.root, where, Tomo.Gold) }
}

@Composable
private fun Modifier.tileButton(): Modifier {
    val back = LocalControl.current
    val air = LocalSizes.current.air
    return drawBehind { drawPath(lozenge(0f, air.toPx(), size.width, size.height - 2 * air.toPx()), back) }
}

@Composable
private fun TempoTile(page: TapePage, modifier: Modifier) {
    val model = page.model
    val ui = page.ui
    val bpm = ui.askedBpm ?: ui.bpm
    val wide = (FASTEST_BPM - SLOWEST_BPM).toFloat()
    SetTile(
        "Tempo", if (ui.follow) "${ui.bpm}, from the FM-1" else "$bpm BPM", (bpm - SLOWEST_BPM) / wide, { to -> (SLOWEST_BPM + to * wide).roundToInt().let { if (it != bpm) model.setBpm(it) } },
        "Slower", "Faster", { model.setBpm(bpm + it) }, modifier, enabled = !ui.follow,
        between = { SoftButton("Tap", { model.tapTempo(System.nanoTime()) }, Modifier.fillMaxSize(), textSize = 16.sp, spoken = "Tap the beat, four times or more") },
    ) { where -> ticks(bpm, where.left, where.top, where.width, where.height, Tomo.Gold) }
}

@Composable
private fun LengthTile(page: TapePage, modifier: Modifier) {
    val bars = page.tape.now.loopBars
    val put = { to: Int -> if (to != bars) page.loops.setBars(to) }
    val measurer = rememberTextMeasurer()
    SetTile(
        "Length", "$bars bars", (BARS.indexOf(bars) + .5f) / BARS.size, { to -> put(BARS[(to * BARS.size).toInt().coerceIn(0, BARS.size - 1)]) },
        "Half as long", "Twice as long", { put(BARS[(BARS.indexOf(bars) + it).coerceIn(0, BARS.size - 1)]) }, modifier, between = null,
    ) { where -> steps(BARS, bars, where, Tomo.Gold, measurer) }
}

/** What he has, and the way to the list. */
@Composable
private fun ChordsTile(page: TapePage, chordNow: State<Int>, modifier: Modifier) {
    val groove = page.groove
    val chords = groove.progressionChords
    val pulls = chords.map { it.pull(groove.key) }
    val now = if (chords.isEmpty()) "None yet" else groove.progressionWord
    Pressable({ page.model.openSong(chords = true) }, modifier, spoken = "Chord progression: $now. Choose one from the list") {
        Column(INSIDE, Arrangement.spacedBy(4.dp)) {
            Line("Chord progression", 20.sp, 800)
            Line(now, 17.sp, 800, color = Tomo.Gold)
            if (chords.isNotEmpty()) Line(chords.joinToString(" ") { it.name }, 15.sp, 600)
            Spacer(Modifier.fillMaxWidth().weight(1f).drawBehind { hills(pulls.ifEmpty { listOf(0f, 1f, .7f, 2f) }, 0f, 0f, size.width, size.height * .9f, if (pulls.isEmpty()) Tomo.Line else Tomo.Gold, chordNow.value) })
            Row(Modifier.fillMaxWidth().height(48.dp).tileButton().padding(horizontal = 14.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                Line(if (chords.isEmpty()) "Choose one" else "Change", 16.sp, 700, Modifier.weight(1f))
                Spacer(Modifier.size(12.dp).drawBehind { drawPath(pick(size.width / 2, size.height / 2, size.width * .5f, 180f), Tomo.QuietText) })
            }
        }
    }
}

/** A recording is like tape, so he is asked once whether that is what he wants. */
@Composable
private fun AskedBpm(page: TapePage) = Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(6.dp)) {
    val asked = page.ui.askedBpm ?: return@Column
    Quiet("Your recorded loops play like tape, so a faster tempo also makes them higher.", Modifier.padding(horizontal = 4.dp))
    ButtonRow(Modifier.fillMaxWidth()) {
        SoftButton("Go to $asked", { page.model.answerNewBpm(true) }, Modifier.weight(1f).height(50.dp), fill = Tomo.Gold)
        SoftButton("Stay at ${page.ui.bpm}", { page.model.answerNewBpm(false) }, Modifier.weight(1f).height(50.dp))
    }
}

@Composable
fun CloseButton(onClose: () -> Unit, spoken: String = "Close", modifier: Modifier = Modifier) = Pressable(onClose, modifier.size(48.dp), spoken = spoken) {
    Spacer(Modifier.size(40.dp).drawBehind { drawCircle(mix(Tomo.Line, Tomo.Bar, .35f)) })
    GlyphIcon(Glyph.CLOSE, 17.dp, Tomo.Text, Tomo.Bar)
}

/** The list of them, with a gold edge. The music plays on, so he hears each one at once. */
@Composable
private fun Progressions(page: TapePage, chordNow: State<Int>, modifier: Modifier) = Column(
    modifier.drawBehind {
        val round = CornerRadius(22.dp.toPx())
        drawRoundRect(Tomo.Bar, cornerRadius = round)
        val edge = 2.dp.toPx()
        drawRoundRect(Tomo.Gold, Offset(edge / 2, edge / 2), Size(size.width - edge, size.height - edge), round, style = Stroke(edge))
    }.padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 10.dp),
) {
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        Column(Modifier.weight(1f).fitsHeight(start = true)) {
            Line("Pick a chord progression", 20.sp, 800, Modifier.semantics { heading() })
            Line("Ready-made. Tap one to hear it.", 14.sp, 500, color = Tomo.QuietText)
        }
        CloseButton({ page.model.openSong() }, "Back to the song")
    }
    OnASheet { ChordsPart(page, chordNow, Modifier.fillMaxWidth().weight(1f)) }
}

// ---- chords

/** Which progressions he sees: the ones from the key's own pads, or those that may leave the key. */
private enum class Shelf(val word: String, val mood: Mood?) {
    EASY("Easy", null), WARM("Warm", Mood.WARM), COOL("Cool", Mood.COOL), SUNLIT("Sunlit", Mood.SUNLIT), CROOKED("Crooked", Mood.CROOKED);

    companion object {
        fun of(groove: GrooveUi): Shelf = if (groove.feeling.isEmpty()) EASY else feelingOf(groove.feeling)?.mood.let { mood -> entries.firstOrNull { it.mood == mood } } ?: EASY
    }
}

/** One that he can pick, whichever kind it is. */
private class Offer(val name: String, val line: String?, val chords: List<Chord>, val on: Boolean, val pick: () -> Unit)

/** Chords that light up on the pads. The one he has is open, so that he can change single chords of it. */
@Composable
private fun ChordsPart(page: TapePage, chordNow: State<Int>, modifier: Modifier) = Column(modifier, Arrangement.spacedBy(8.dp)) {
    val groove = page.groove
    val parts = page.parts
    val key = groove.key
    val easy = remember(key) { chordsOf(key) }
    fun put(four: List<Int>) { parts.setProgression(four); if (four.isNotEmpty()) parts.hearProgression() }
    fun put(steps: List<ChordStep>, rich: Unit) { parts.setFeeling(steps); parts.hearProgression() }
    var shelf by remember { mutableStateOf(Shelf.of(groove)) }
    Choices(Shelf.entries.map { Choice(it.word, spoken = "${it.word} progressions") }, shelf.ordinal, { shelf = Shelf.entries[it] }, Modifier.fillMaxWidth(), color = Tomo.Gold, base = Tomo.Night, textSize = 15.sp, tall = 48.dp)
    val offers = shelf.mood.let { mood ->
        if (mood == null) progressionsOf(key.scale).map { one -> Offer(one.name, null, one.pads.map(easy::get), groove.feeling.isEmpty() && one.pads == groove.progression) { put(one.pads) } }
        else feelingsOf(key.scale).filter { it.mood == mood }.map { one -> Offer(one.name, one.line, one.steps.map { it.chordIn(key) }, one.steps == groove.feeling) { put(one.steps, Unit) } }
    }
    val state = rememberScrollState()
    Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(state), Arrangement.spacedBy(8.dp)) {
        // One that he changed is on no shelf.
        val his = groove.hasChords && groove.progressionWord == "Your own"
        if (his) {
            OfferCard(Offer("Your own", null, groove.progressionChords, true) {}, key, chordNow)
            HisChords(page, { pads -> put(pads) }, { steps -> put(steps, Unit) })
        }
        for (one in offers) {
            OfferCard(one, key, chordNow)
            if (one.on) HisChords(page, { pads -> put(pads) }, { steps -> put(steps, Unit) })
        }
    }
}

@Composable
private fun OfferCard(one: Offer, key: Key, chordNow: State<Int>) {
    val ink = if (one.on) Tomo.Ink else Tomo.Text
    val grain = LocalGrain.current
    val back = LocalControl.current
    val pulls = remember(one.chords, key) { one.chords.map { it.pull(key) } }
    val names = one.chords.joinToString(" ") { it.name }
    Pressable(
        one.pick, Modifier.fillMaxWidth().heightIn(min = 76.dp).semantics { selected = one.on }.drawWithCache {
            val shape = padShape(0f, 0f, size.width, size.height)
            onDrawBehind { print(shape, if (one.on) Tomo.Gold else back, grain.takeIf { one.on }) }
        },
        spoken = listOfNotNull(one.name, one.line).joinToString(", ") + ": " + one.chords.joinToString(" ") { it.spoken },
    ) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
            Spacer(Modifier.weight(.42f).height(54.dp).drawBehind { hills(pulls, 0f, 0f, size.width, size.height, if (one.on) Tomo.Ink else Tomo.QuietText, if (one.on) chordNow.value else -1) })
            Column(Modifier.weight(1f)) {
                Line(one.name, 17.sp, 700, color = ink)
                if (one.line != null) Line(one.line, 14.sp, 500, color = if (one.on) Tomo.Ink else Tomo.QuietText)
                Line(names, 15.sp, 600, color = ink)
            }
        }
    }
}

/** What he can do with the one he has: change single chords of it, have the tracks go along, or take it away. */
@Composable
private fun HisChords(page: TapePage, onPads: (List<Int>) -> Unit, onSteps: (List<ChordStep>) -> Unit) {
    val groove = page.groove
    val pads = groove.progressionPads
    val offered = groove.padChords
    var swaps by remember { mutableStateOf(false) }
    var change by remember(pads.size) { mutableStateOf<Int?>(null) }
    val high = Modifier.height(50.dp)
    if (!swaps) return ButtonRow(Modifier.fillMaxWidth()) {
        SoftButton("Swap a chord", { swaps = true }, high.weight(1f), textSize = 15.sp)
        SoftButton("Tracks follow", { page.parts.setFollows(!groove.follows) }, high.weight(1f), on = groove.follows, textSize = 15.sp, spoken = "Tracks follow the chords")
        SoftButton("Remove", { onPads(emptyList()) }, high.weight(.7f), textSize = 15.sp, spoken = "Remove the progression")
    }
    pads.withIndex().chunked(4).forEach { four ->
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(6.dp)) {
            four.forEach { (i, pad) -> SoftButton(offered[pad].name, { change = if (change == i) null else i }, high.weight(1f), on = change == i, textSize = 17.sp, spoken = "Chord ${i + 1}: ${offered[pad].spoken}. Change it") }
            if (pads.size > 4) repeat(4 - four.size) { Spacer(Modifier.weight(1f)) }
        }
    }
    val slot = change
    if (slot != null) {
        Quiet("Which chord goes there instead?")
        offered.indices.chunked(4).forEach { four ->
            Choices(
                four.map { Choice(offered[it].name, spoken = "Put ${offered[it].spoken} there") }, four.indexOf(pads[slot]),
                { at ->
                    val pad = four[at]
                    change = null
                    if (groove.feeling.isEmpty()) onPads(pads.toMutableList().also { it[slot] = pad })
                    else onSteps(groove.feeling.toMutableList().also { it[slot] = it[slot].copy(up = (offered[pad].root - groove.key.root).mod(12), quality = offered[pad].quality) })
                },
                Modifier.fillMaxWidth(), color = Tomo.Gold, base = Tomo.Night, tall = 48.dp, textSize = 17.sp,
            )
        }
    } else {
        Quiet("Tap the chord that you want to swap.")
        SoftButton("Done", { swaps = false }, Modifier.fillMaxWidth().height(50.dp), textSize = 16.sp)
    }
    if (groove.feeling.isNotEmpty() && groove.loopBars < FEELING_BEATS / 4) Quiet("With only ${groove.loopBars} bars they go by twice as fast. Four bars suit them better.")
}
