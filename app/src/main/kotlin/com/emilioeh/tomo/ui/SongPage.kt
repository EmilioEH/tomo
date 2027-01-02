package com.emilioeh.tomo.ui

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.emilioeh.tomo.Sheet
import com.emilioeh.tomo.SongPart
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
import com.emilioeh.tomo.play.spokenNote
import com.emilioeh.tomo.tape.TapePage
import com.emilioeh.tomo.ui.parts.BeatDots
import com.emilioeh.tomo.ui.parts.ButtonRow
import com.emilioeh.tomo.ui.parts.Choice
import com.emilioeh.tomo.ui.parts.Choices
import com.emilioeh.tomo.ui.parts.Pressable
import com.emilioeh.tomo.ui.parts.SoftButton
import com.emilioeh.tomo.ui.parts.blocks
import com.emilioeh.tomo.ui.parts.hills
import com.emilioeh.tomo.ui.parts.padShape
import com.emilioeh.tomo.ui.parts.pull
import com.emilioeh.tomo.ui.parts.sunOrMoon
import com.emilioeh.tomo.ui.parts.ticks
import com.emilioeh.tomo.ui.theme.Glyph
import com.emilioeh.tomo.ui.theme.GlyphIcon
import com.emilioeh.tomo.ui.theme.Line
import com.emilioeh.tomo.ui.theme.LocalControl
import com.emilioeh.tomo.ui.theme.LocalGrain
import com.emilioeh.tomo.ui.theme.LocalSizes
import com.emilioeh.tomo.ui.theme.OnASheet
import com.emilioeh.tomo.ui.theme.Tomo
import com.emilioeh.tomo.ui.theme.mix
import com.emilioeh.tomo.ui.theme.print
import com.emilioeh.tomo.ui.theme.words
import com.emilioeh.tomo.ui.words.mood
import com.emilioeh.tomo.ui.words.pace

// What kind of song it is: its key, its chords, its tempo and its length. All four side by side, and the one he taps opens.

@Composable
fun SongPage(page: TapePage, layout: Layout, modifier: Modifier = Modifier) {
    val open = page.ui.songPart
    val gap = 8.dp
    val chordNow = rememberChordNow(page)
    val tile: @Composable (SongPart, Boolean, Modifier) -> Unit = { part, small, m -> Tile(page, part, small, chordNow, m) }
    Column(modifier.fillMaxSize().padding(horizontal = if (layout == Layout.UNFOLDED) 2.dp else 0.dp), Arrangement.spacedBy(gap)) {
        when {
            open == null -> {
                val rows = if (layout == Layout.COVER_SIDEWAYS) listOf(SongPart.entries) else SongPart.entries.chunked(2)
                for (two in rows) Row(Modifier.fillMaxWidth().weight(1f), Arrangement.spacedBy(gap)) { for (one in two) tile(one, false, Modifier.weight(1f).fillMaxHeight()) }
                // Less often needed, and nothing of it is the song itself.
                SoftButton("More", { page.model.open(Sheet.SETUP) }, Modifier.fillMaxWidth().height(50.dp), textSize = 16.sp, under = "What Record keeps, sound out, Kid Lock", spoken = "More: what Record keeps, where the sound comes out, Kid Lock")
            }
            layout == Layout.COVER -> {
                Row(Modifier.fillMaxWidth().height(92.dp), Arrangement.spacedBy(gap)) { for (one in SongPart.entries - open) tile(one, true, Modifier.weight(1f).fillMaxHeight()) }
                Opened(page, open, chordNow, Modifier.fillMaxWidth().weight(1f))
            }
            else -> Row(Modifier.fillMaxWidth().weight(1f), Arrangement.spacedBy(gap)) {
                Column(Modifier.width(172.dp).fillMaxHeight(), Arrangement.spacedBy(gap)) { for (one in SongPart.entries - open) tile(one, true, Modifier.fillMaxWidth().weight(1f)) }
                Opened(page, open, chordNow, Modifier.weight(1f).fillMaxHeight())
            }
        }
    }
}

private val SongPart.word get() = when (this) { SongPart.KEY -> "Key"; SongPart.CHORDS -> "Chord progression"; SongPart.TEMPO -> "Tempo"; SongPart.LENGTH -> "Length" }

/** One of the four: a picture, its real name, what it is now, and how that feels. */
@Composable
private fun Tile(page: TapePage, part: SongPart, small: Boolean, chordNow: State<Int>, modifier: Modifier) {
    val groove = page.groove
    val key = groove.key
    val chords = groove.progressionChords
    val bars = page.tape.now.loopBars
    val (now, feels) = when (part) {
        SongPart.KEY -> key.name to mood(key.scale)
        SongPart.CHORDS -> if (chords.isEmpty()) "None yet" to "tap to pick a mood" else chords.joinToString(" ") { it.name } to groove.progressionWord.let { name -> feelingOf(groove.feeling)?.line?.let { "$name: ${it.replaceFirstChar(Char::lowercase)}" } ?: name }
        SongPart.TEMPO -> "${page.ui.bpm} BPM" to pace(page.ui.bpm)
        SongPart.LENGTH -> "$bars bars" to "how long the loop is"
    }
    Pressable({ page.model.openSong(part) }, modifier.drawBehind { drawRoundRect(Tomo.Bar, cornerRadius = CornerRadius(20.dp.toPx())) }, spoken = "${part.word}: $now. $feels") {
        val aside = if (small) 10.dp else 18.dp
        Column(Modifier.fillMaxSize().padding(horizontal = aside, vertical = if (small) 8.dp else 14.dp), horizontalAlignment = if (small) Alignment.CenterHorizontally else Alignment.Start) {
            Spacer(Modifier.fillMaxWidth().weight(1f).drawBehind { picture(part, key, chords.map { it.pull(key) }, chordNow.value, page.ui.bpm, bars, small) })
            val words = if (small) 15.sp else 22.sp
            Line(if (small && part == SongPart.CHORDS) "Chords" else part.word, words, 800)
            Line(if (small && part == SongPart.CHORDS && chords.isNotEmpty()) groove.progressionWord else now, if (small) 14.sp else 17.sp, 700, color = Tomo.Gold)
            if (!small) Line(feels, 15.sp, 500, color = Tomo.QuietText)
        }
    }
}

private fun DrawScope.picture(part: SongPart, key: Key, pulls: List<Float>, now: Int, bpm: Int, bars: Int, small: Boolean) {
    val h = size.height * .84f
    when (part) {
        SongPart.KEY -> minOf(h / 2, 46.dp.toPx()).let { r -> sunOrMoon(key.scale == Scale.MINOR, if (small) size.width / 2 else r, h / 2, r, Tomo.Gold) }
        SongPart.CHORDS -> hills(pulls.ifEmpty { listOf(0f, 1f, .7f, 2f) }, 0f, 0f, size.width, h, if (pulls.isEmpty()) Tomo.Line else Tomo.Gold, now)
        SongPart.TEMPO -> minOf(h, 60.dp.toPx()).let { tall -> ticks(bpm, 0f, (h - tall) / 2, size.width, tall, Tomo.Gold) }
        SongPart.LENGTH -> minOf(h, 46.dp.toPx()).let { tall -> blocks(bars, 0f, (h - tall) / 2, size.width, tall, Tomo.Gold) }
    }
}

/** The one he tapped, with a gold edge. The music plays on, so every change is heard at once. */
@Composable
private fun Opened(page: TapePage, part: SongPart, chordNow: State<Int>, modifier: Modifier) = Column(
    modifier.drawBehind {
        val round = CornerRadius(22.dp.toPx())
        drawRoundRect(Tomo.Bar, cornerRadius = round)
        val edge = 2.dp.toPx()
        drawRoundRect(Tomo.Gold, Offset(edge / 2, edge / 2), Size(size.width - edge, size.height - edge), round, style = Stroke(edge))
    }.padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 10.dp),
) {
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        Line(part.word, 21.sp, 800, Modifier.semantics { heading() })
        Line(if (part == SongPart.CHORDS) "pick a mood" else "", 15.sp, 500, Modifier.weight(1f), Tomo.QuietText)
        CloseButton({ page.model.openSong() }, "Back to the whole song")
    }
    val inside = Modifier.fillMaxWidth().weight(1f)
    OnASheet {
        when (part) {
            SongPart.KEY -> KeyPart(page, inside)
            SongPart.CHORDS -> ChordsPart(page, chordNow, inside)
            SongPart.TEMPO -> TempoPart(page, inside)
            SongPart.LENGTH -> LengthPart(page, inside)
        }
    }
}

@Composable
fun CloseButton(onClose: () -> Unit, spoken: String = "Close", modifier: Modifier = Modifier) = Pressable(onClose, modifier.size(48.dp), spoken = spoken) {
    Spacer(Modifier.size(40.dp).drawBehind { drawCircle(mix(Tomo.Line, Tomo.Bar, .35f)) })
    GlyphIcon(Glyph.CLOSE, 17.dp, Tomo.Text, Tomo.Bar)
}

@Composable
private fun KeyPart(page: TapePage, modifier: Modifier) = Column(modifier.verticalScroll(rememberScrollState()), Arrangement.spacedBy(10.dp)) {
    val key = page.groove.key
    val put = page.model.play::setKey
    Choices(Scale.entries.map { Choice(it.word.replaceFirstChar(Char::uppercase), under = mood(it)) }, key.scale.ordinal, { put(key.copy(scale = Scale.entries[it])) }, Modifier.fillMaxWidth(), color = Tomo.Gold, base = Tomo.Night, tall = 56.dp, textSize = 18.sp)
    (0..11).chunked(4).forEach { four ->
        Choices(
            four.map { root -> Key(root, key.scale).rootName.let { Choice(it, spoken = spokenNote(it)) } }, four.indexOf(key.root), { put(key.copy(root = four[it])) },
            Modifier.fillMaxWidth(), color = Tomo.Gold, base = Tomo.Night, tall = 56.dp, textSize = 21.sp,
        )
    }
    Quiet("The pads, the strings and the notes in your tracks move along. A recorded sound stays as it is.")
}

@Composable
private fun TempoPart(page: TapePage, modifier: Modifier) = Column(modifier.verticalScroll(rememberScrollState()), Arrangement.spacedBy(12.dp), Alignment.CenterHorizontally) {
    val model = page.model
    val ui = page.ui
    val asked = ui.askedBpm
    val high = Modifier.height(64.dp)
    if (asked != null) {
        Notice("Your loops are like a tape: faster also makes them higher, slower makes them lower. Go to $asked?")
        ButtonRow(Modifier.fillMaxWidth()) {
            SoftButton("Go to $asked", { model.answerNewBpm(true) }, high.weight(1f), fill = Tomo.Gold, textSize = 19.sp)
            SoftButton("Stay at ${ui.bpm}", { model.answerNewBpm(false) }, high.weight(1f), textSize = 19.sp)
        }
        return@Column
    }
    Row(Modifier.fillMaxWidth().widthIn(max = 420.dp), if (ui.follow) Arrangement.Center else Arrangement.SpaceBetween, Alignment.CenterVertically) {
        if (!ui.follow) StepButton(Glyph.MINUS, "Slower") { model.setBpm(ui.bpm - 1) }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            if (ui.follow) Line("${ui.bpm}", 52.sp, 800) else BpmField(ui.bpm, model::setBpm)
            Line("BPM, ${pace(ui.bpm)}", 15.sp, 500, color = Tomo.QuietText)
        }
        if (!ui.follow) StepButton(Glyph.PLUS, "Faster") { model.setBpm(ui.bpm + 1) }
    }
    BeatDots(page.time.beat, Tomo.Gold, Modifier.width(176.dp).height(40.dp))
    ButtonRow(Modifier.fillMaxWidth()) {
        if (!ui.follow) SoftButton("Tap the beat", { model.tapTempo(System.nanoTime()) }, high.weight(1f), fill = Tomo.Gold, textSize = 18.sp, under = "four times or more")
        SoftButton("Metronome", { model.setMetronome(!ui.metronome) }, high.weight(1f), on = ui.metronome, textSize = 18.sp, under = "a click on every beat")
    }
    if (!ui.fm1Ready) return@Column Quiet("Tap along with any music, and Tomo finds its tempo.")
    Line("Who keeps time", 16.sp, 700, Modifier.align(Alignment.Start), Tomo.QuietText)
    Choices(listOf(Choice("Tomo"), Choice("FM-1")), if (ui.follow) 1 else 0, { model.setFollow(it == 1) }, Modifier.fillMaxWidth(), color = if (ui.follow) Tomo.Mint else Tomo.Gold, base = Tomo.Night)
    when {
        !ui.follow -> Quiet("The FM-1 starts, stops and stays on the beat with your loops.")
        ui.fm1Beat == null -> Quiet("Waiting for the FM-1's beat. Start it there.")
        else -> {
            Quiet("Your loops start and stop with the FM-1.")
            SoftButton("Bar 1 is now", model::syncBarOne, Modifier.fillMaxWidth(), spoken = "Start the bar right now")
        }
    }
}

@Composable
private fun StepButton(glyph: Glyph, spoken: String, onClick: () -> Unit) =
    SoftButton("", onClick, Modifier.width(84.dp).height(64.dp), glyph = glyph, spoken = spoken, glyphSize = 22.dp)

/** The number itself can be typed over. */
@Composable
private fun BpmField(bpm: Int, onBpm: (Int) -> Unit) {
    var typing by remember { mutableStateOf<String?>(null) }
    val focus = LocalFocusManager.current
    fun done() {
        typing?.toIntOrNull()?.let(onBpm)
        typing = null
    }
    BasicTextField(
        value = typing ?: "$bpm",
        onValueChange = { typed -> typing = typed.filter(Char::isDigit).take(3) },
        modifier = Modifier
            .width(130.dp)
            .heightIn(min = 56.dp)
            .semantics { contentDescription = "Beats a minute" }
            .onFocusChanged { if (it.isFocused) typing = "" else done() },
        textStyle = words(LocalSizes.current.words(52.sp), 800).copy(textAlign = TextAlign.Center),
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
        cursorBrush = SolidColor(Tomo.Gold),
    )
}

/** How long a loop can be. */
private val BARS = listOf(2, 4, 8, 16)

@Composable
private fun LengthPart(page: TapePage, modifier: Modifier) = Column(modifier.verticalScroll(rememberScrollState()), Arrangement.spacedBy(14.dp)) {
    val bars = page.tape.now.loopBars
    Spacer(Modifier.fillMaxWidth().height(64.dp).drawBehind { blocks(bars, 0f, 0f, size.width, size.height, Tomo.Gold, most = 16) })
    Choices(BARS.map { Choice("$it", spoken = "$it bars", under = "bars") }, BARS.indexOf(bars), { page.loops.setBars(BARS[it]) }, Modifier.fillMaxWidth(), color = Tomo.Gold, base = Tomo.Night, tall = 60.dp, textSize = 21.sp)
    Quiet("A bar is four beats. A track that is shorter goes round again until the loop is over.")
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

/** His chords one by one. A tap on one shows what can go there. */
@Composable
private fun HisChords(page: TapePage, onPads: (List<Int>) -> Unit, onSteps: (List<ChordStep>) -> Unit) {
    val groove = page.groove
    val pads = groove.progressionPads
    val offered = groove.padChords
    var change by remember(pads.size) { mutableStateOf<Int?>(null) }
    val high = Modifier.height(50.dp)
    pads.withIndex().chunked(4).forEach { four ->
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(6.dp)) {
            four.forEach { (i, pad) -> SoftButton(offered[pad].name, { change = if (change == i) null else i }, high.weight(1f), on = change == i, textSize = 17.sp, spoken = "Chord ${i + 1}: ${offered[pad].spoken}. Change it") }
            if (pads.size > 4) repeat(4 - four.size) { Spacer(Modifier.weight(1f)) }
        }
    }
    val slot = change
    if (slot != null) {
        Quiet("Now pick the chord that goes there.")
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
    } else ButtonRow(Modifier.fillMaxWidth()) {
        SoftButton("Tracks follow", { page.parts.setFollows(!groove.follows) }, high.weight(1f), on = groove.follows, textSize = 16.sp, under = "they move to each chord", spoken = "Tracks follow the chords")
        SoftButton("None", { onPads(emptyList()) }, high.weight(.6f), textSize = 16.sp, under = "no progression", spoken = "No progression")
    }
    if (groove.feeling.isNotEmpty() && groove.loopBars < FEELING_BEATS / 4) Quiet("With only ${groove.loopBars} bars they go by twice as fast. Four bars suit them better.")
}
