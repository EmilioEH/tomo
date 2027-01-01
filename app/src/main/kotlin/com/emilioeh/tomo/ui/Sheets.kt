package com.emilioeh.tomo.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.emilioeh.tomo.Sheet
import com.emilioeh.tomo.TomoModel
import com.emilioeh.tomo.TomoUi
import com.emilioeh.tomo.audio.SoundCharacter
import com.emilioeh.tomo.audio.groove.SWINGS
import com.emilioeh.tomo.contracts.ChordStep
import com.emilioeh.tomo.contracts.FirmwareId
import com.emilioeh.tomo.contracts.LinkState
import com.emilioeh.tomo.groove.GrooveModel
import com.emilioeh.tomo.groove.GrooveUi
import com.emilioeh.tomo.groove.chordsOf
import com.emilioeh.tomo.groove.color
import com.emilioeh.tomo.play.FEELING_BEATS
import com.emilioeh.tomo.play.FEELS
import com.emilioeh.tomo.play.Feeling
import com.emilioeh.tomo.play.feelingOf
import com.emilioeh.tomo.play.feelingsOf
import com.emilioeh.tomo.play.Key
import com.emilioeh.tomo.play.Mood
import com.emilioeh.tomo.play.Scale
import com.emilioeh.tomo.play.name
import com.emilioeh.tomo.play.playedTake
import com.emilioeh.tomo.play.progressionPads
import com.emilioeh.tomo.play.progressionWord
import com.emilioeh.tomo.play.progressionsOf
import com.emilioeh.tomo.play.spoken
import com.emilioeh.tomo.play.spokenNote
import com.emilioeh.tomo.profiles.Profiles
import com.emilioeh.tomo.tape.SourceRow
import com.emilioeh.tomo.tape.TapePage
import com.emilioeh.tomo.ui.parts.BeatDots
import com.emilioeh.tomo.ui.parts.ButtonRow
import com.emilioeh.tomo.ui.parts.Choice
import com.emilioeh.tomo.ui.parts.Choices
import com.emilioeh.tomo.ui.parts.Pressable
import com.emilioeh.tomo.ui.parts.SoftButton
import com.emilioeh.tomo.ui.parts.StringSlider
import com.emilioeh.tomo.ui.theme.Glyph
import com.emilioeh.tomo.ui.theme.GlyphIcon
import com.emilioeh.tomo.ui.theme.Line
import com.emilioeh.tomo.ui.theme.LocalSizes
import com.emilioeh.tomo.ui.theme.Tomo
import com.emilioeh.tomo.ui.theme.lozenge
import com.emilioeh.tomo.ui.theme.words
import com.emilioeh.tomo.ui.words.LocalSay
import kotlin.math.roundToInt

/** A panel over the page. Tapping beside it closes it. */
@Composable
fun SheetFrame(title: String, onClose: () -> Unit, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) = Box(
    modifier
        .fillMaxSize()
        .background(Tomo.Night.copy(alpha = .72f))
        .pointerInput(Unit) { detectTapGestures { onClose() } }
        .imePadding()
        .padding(12.dp),
    contentAlignment = Alignment.Center,
) {
    Column(
        Modifier
            .widthIn(max = 460.dp)
            .fillMaxWidth()
            .background(Tomo.Panel, RoundedCornerShape(44.dp))
            .pointerInput(Unit) { detectTapGestures { } } // a tap on the panel itself is not a tap beside it
            .then(if (LocalSizes.current.air > 0.dp) Modifier.padding(start = 20.dp, end = 8.dp, top = 6.dp, bottom = 14.dp) else Modifier.padding(start = 26.dp, end = 14.dp, top = 14.dp, bottom = 26.dp)),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Line(title, 24.sp, 800, Modifier.weight(1f).semantics { heading() })
            Pressable(onClose, spoken = "Close") { GlyphIcon(Glyph.CLOSE, 22.dp, Tomo.QuietText, Tomo.Panel) }
        }
        Column(
            Modifier.padding(top = 6.dp, end = 12.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(if (LocalSizes.current.air > 0.dp) 4.dp else 14.dp),
        ) { content() }
    }
}

@Composable
fun Notice(text: String, modifier: Modifier = Modifier) =
    Text(text, modifier, style = words(LocalSizes.current.words(16.sp), 500), lineHeight = 1.45.em)

@Composable
fun Quiet(text: String, modifier: Modifier = Modifier) =
    Text(text, modifier, style = words(LocalSizes.current.words(15.sp), 500, Tomo.QuietText), lineHeight = 1.45.em)

@Composable
fun TempoSheet(model: TomoModel, ui: TomoUi, beat: State<Float>, modifier: Modifier = Modifier) = SheetFrame("Tempo", model::closeSheet, modifier) {
    val asked = ui.askedBpm
    if (asked != null) {
        Notice("Your loops are like a tape: faster also makes them higher, slower makes them lower. Go to $asked?")
        ButtonRow(Modifier.fillMaxWidth()) {
            SoftButton("Go to $asked", { model.answerNewBpm(true) }, Modifier.weight(1f).height(LocalSizes.current.tall(64.dp)), fill = Tomo.Gold, textSize = 19.sp)
            SoftButton("Stay at ${ui.bpm}", { model.answerNewBpm(false) }, Modifier.weight(1f).height(LocalSizes.current.tall(64.dp)), textSize = 19.sp)
        }
        return@SheetFrame
    }
    Row(Modifier.fillMaxWidth(), if (ui.follow) Arrangement.Center else Arrangement.SpaceBetween, Alignment.CenterVertically) {
        if (!ui.follow) StepButton(Glyph.MINUS, "Slower") { model.setBpm(ui.bpm - 1) }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            if (ui.follow) Line("${ui.bpm}", 52.sp, 800) else BpmField(ui.bpm, model::setBpm)
            Line("beats a minute", 14.sp, 500, color = Tomo.QuietText)
        }
        if (!ui.follow) StepButton(Glyph.PLUS, "Faster") { model.setBpm(ui.bpm + 1) }
    }
    BeatDots(beat, Tomo.Gold, Modifier.align(Alignment.CenterHorizontally).width(176.dp).height(44.dp))
    ButtonRow(Modifier.fillMaxWidth()) {
        if (!ui.follow) SoftButton("Tap the beat", { model.tapTempo(System.nanoTime()) }, Modifier.weight(1f).height(LocalSizes.current.tall(72.dp)), fill = Tomo.Gold, textSize = 20.sp)
        SoftButton("Click", { model.setMetronome(!ui.metronome) }, Modifier.weight(.7f).height(LocalSizes.current.tall(72.dp)), on = ui.metronome, textSize = 20.sp, spoken = "Metronome click")
    }
    if (ui.fm1Ready) {
        Line("Who keeps time", 16.sp, 700, color = Tomo.QuietText)
        Choices(listOf(Choice("Tomo"), Choice("FM-1")), if (ui.follow) 1 else 0, { model.setFollow(it == 1) }, Modifier.fillMaxWidth(), color = if (ui.follow) Tomo.Mint else Tomo.Chosen)
        when {
            !ui.follow -> Quiet("The FM-1 starts, stops and stays on the beat with your loops.")
            ui.fm1Beat == null -> Quiet("Waiting for the FM-1's beat. Start it there.")
            else -> {
                Quiet("Your loops start and stop with the FM-1.")
                SoftButton("Bar 1 is now", model::syncBarOne, Modifier.fillMaxWidth(), spoken = "Start the bar right now")
            }
        }
    } else {
        Quiet("Tap four times in time with any music and Tomo finds its tempo.")
    }
}

/** How the notes sit on the beat: the last take of the track he picked, by ear, and how much the jam swings. */
@Composable
fun TimingSheet(page: TapePage, modifier: Modifier = Modifier) = SheetFrame("Timing", page.model::closeSheet, modifier) {
    val groove = page.groove
    page.playedTake?.let { take ->
        Line("Your last take on ${page.name}", 16.sp, 700, color = Tomo.QuietText)
        FEELS.chunked(2).forEach { two ->
            ButtonRow(Modifier.fillMaxWidth()) {
                for ((feel, word) in two) SoftButton(word, { page.parts.setFeel(feel) }, Modifier.weight(1f), on = feel == take.feel, fill = if (feel == take.feel) page.color else Tomo.Control, textSize = 16.sp)
            }
        }
    }
    val wide = SWINGS.endInclusive - SWINGS.start
    val percent = (groove.swing * 100).roundToInt()
    val say = LocalSay.current
    Line(say.or("How much the song bounces", "How much the song swings"), 16.sp, 700, color = Tomo.QuietText)
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
        Line("Straight", 15.sp, 600, color = Tomo.QuietText)
        Line("$percent%", 18.sp, 800, color = Tomo.Gold)
        Line("A lot", 15.sp, 600, color = Tomo.QuietText)
    }
    StringSlider(((groove.swing - SWINGS.start) / wide).toFloat(), { page.parts.setSwing(SWINGS.start + it * wide) }, "How much swing", Modifier.fillMaxWidth(), color = Tomo.Gold)
    val full = groove.tracks.filter { it in groove.withNotes }
    if (full.isEmpty()) return@SheetFrame Quiet(say.or("Bounce makes every second note come late. Put some notes in, then pick which tracks bounce.", "Swing makes every second note come late. Put some notes in, then pick which tracks swing."))
    Line(say.or("Which tracks bounce", "Which tracks swing"), 16.sp, 700, color = Tomo.QuietText)
    full.chunked(3).forEach { some ->
        ButtonRow(Modifier.fillMaxWidth()) {
            for (part in some) (part in groove.swinging).let { on ->
                SoftButton(groove.name(part), { page.parts.letSwing(part, !on) }, Modifier.weight(1f), on = on, fill = if (on) groove.color(part) else Tomo.Control, textSize = 16.sp, spoken = "Swing ${groove.name(part)}")
            }
            repeat(3 - some.size) { Spacer(Modifier.weight(1f)) }
        }
    }
    Quiet("Every second note comes a little late. Triplets stay as they are.")
}

@Composable
private fun StepButton(glyph: Glyph, spoken: String, onClick: () -> Unit) =
    SoftButton("", onClick, Modifier.width(76.dp).height(LocalSizes.current.tall(60.dp)), glyph = glyph, spoken = spoken, glyphSize = 22.dp)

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

/** Everything that he sets once and then forgets. */
@Composable
fun SetupSheet(page: TapePage, modifier: Modifier = Modifier) = SheetFrame("Set up the song", page.model::closeSheet, modifier) {
    val model = page.model
    val ui = page.ui
    val groove = page.groove
    val marks = groove.marks
    val each = Modifier.weight(1f).height(LocalSizes.current.tall(72.dp))
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Line(LocalSay.current.or("Loop of", "Bars"), 16.sp, 700, color = Tomo.QuietText)
        Choices(BARS.map { Choice("$it", spoken = "Each part is $it bars long") }, BARS.indexOf(page.tape.now.loopBars), { page.loops.setBars(BARS[it]) }, Modifier.weight(1f), textSize = 17.sp)
    }
    ButtonRow(Modifier.fillMaxWidth()) {
        SoftButton("Click", { model.setMetronome(!ui.metronome) }, each, on = ui.metronome, spoken = "Metronome click")
        KeepsButton(groove, page.parts, each, textSize = 17.sp)
    }
    // Only the sound itself can come from two places.
    if (ui.fm1Ready && groove.keepsSound) {
        if (ui.keysPlaySounds) Quiet("Record keeps your sounds, while the FM-1's keys play them.")
        else {
            Line("Record the sound from", 16.sp, 700, color = Tomo.QuietText)
            SourceRow(page.tape.now.source, page.loops::recordFrom)
        }
    }
    SoftButton("Show others", { page.parts.setMarks(!marks) }, Modifier.fillMaxWidth(), on = marks, glyph = Glyph.MARKS, spoken = "Show what the other tracks play")
    ButtonRow(Modifier.fillMaxWidth()) {
        SoftButton("Sound out", { model.open(Sheet.OUTPUT) }, each, glyph = Glyph.SOUND, spoken = "Where the sound comes out")
        SoftButton("Kid Lock", model::lock, each, glyph = Glyph.LOCK)
    }
    Quiet("Show others marks what your other tracks play right now on the pads and strings.")
    // Ideas that he can leave again. They are about Tomo and not about this song, so they come last.
    Line("Try it", 16.sp, 700, Modifier.padding(top = 6.dp).semantics { heading() }, Tomo.QuietText)
    ButtonRow(Modifier.fillMaxWidth()) {
        SoftButton("Live", { model.tryLive(!ui.tries.live) }, each, on = ui.tries.live, spoken = "Live, your tracks as big shapes")
        SoftButton("Friendlier words", { model.tryWords(!ui.tries.words) }, each, on = ui.tries.words)
    }
    Quiet(
        when {
            ui.tries.live -> "Live: tap Tomo, and your tracks become big shapes. Tap a shape to bring it in or out, slide on it for how loud, hold it for only that one. Tap Tomo again to give him a turn."
            else -> "Two ideas to play with. Turn one off and Tomo is as it was. Your songs stay the same either way."
        },
    )
    if (ui.tries.words) Quiet("Friendlier words: hold a pad or a button to see its real name.")
}

/** How long a jam can be. */
private val BARS = listOf(2, 4, 8, 16)

/** What the record button keeps. */
@Composable
private fun KeepsButton(groove: GrooveUi, parts: GrooveModel, modifier: Modifier, textSize: TextUnit) {
    val sound = groove.keepsSound
    SoftButton(if (sound) "Keeps sound" else "Keeps notes", { parts.setKeepsSound(!sound) }, modifier, on = sound, textSize = textSize, spoken = if (sound) "Record keeps the sound itself. Change to notes" else "Record keeps notes. Change to the sound itself")
}

@Composable
fun DeviceSheet(ui: TomoUi, onFirmware: () -> Unit, onOutput: () -> Unit, onCheck: () -> Unit, onClose: () -> Unit, modifier: Modifier = Modifier) {
    val link = ui.link
    SheetFrame(link.inWords(narrow = false).first, onClose, modifier) {
        when (link) {
            LinkState.Unplugged -> Notice("Plug in your FM-1 with the USB-C cable and switch it on. Until then your phone makes the sound.")
            is LinkState.Connecting -> Notice("Tomo is asking the FM-1 which firmware it has.")
            is LinkState.Failed -> Notice(link.plainReason)
            is LinkState.AskWhichFirmware -> Notice("Tomo can't tell which firmware this is.")
            is LinkState.Ready -> {
                link.version?.let { Fact("Version", it) }
                Fact("Memory chip", ui.badge)
                listOf("Drums", "ROUT").forEach { about -> link.profile.tips[about]?.let { Quiet(it) } }
                SoftButton("It's another firmware", onFirmware, Modifier.fillMaxWidth())
            }
        }
        if (link !is LinkState.Ready) Fact("Memory chip", ui.badge)
        SoftButton("Where the sound comes out", onOutput, Modifier.fillMaxWidth(), glyph = Glyph.SOUND)
        SoftButton("Check my setup", onCheck, Modifier.fillMaxWidth())
    }
}

@Composable
private fun Fact(label: String, value: String) = Row(
    Modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
    horizontalArrangement = Arrangement.spacedBy(12.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    Line(label, 15.sp, 500, color = Tomo.QuietText)
    Box(Modifier.weight(1f), Alignment.CenterEnd) { Line(value, 16.sp, 700) }
}

@Composable
fun FirmwareSheet(link: LinkState, onChoose: (FirmwareId) -> Unit, onClose: () -> Unit, modifier: Modifier = Modifier) =
    SheetFrame("Which one is on your FM-1?", onClose, modifier) {
        val asked = (link as? LinkState.AskWhichFirmware)?.choices
        val now = (link as? LinkState.Ready)?.profile?.id
        Quiet(if (asked != null) "They look the same to Tomo. The name is on the FM-1's screen when it starts." else "Pick the one whose name shows on the FM-1's screen when it starts.")
        (asked ?: FirmwareId.entries.filter { it != FirmwareId.UNKNOWN }).chunked(2).forEach { two ->
            ButtonRow(Modifier.fillMaxWidth()) {
                two.forEach { id -> SoftButton(Profiles.of(id).displayName, { onChoose(id) }, Modifier.weight(1f), on = if (now == null) null else id == now) }
                if (two.size == 1) Box(Modifier.weight(1f))
            }
        }
    }

@Composable
fun KeySheet(key: Key, onKey: (Key) -> Unit, onClose: () -> Unit, modifier: Modifier = Modifier) = SheetFrame("Key", onClose, modifier) {
    ButtonRow(Modifier.fillMaxWidth()) {
        Scale.entries.forEach { scale ->
            SoftButton(LocalSay.current.run { if (friendly) mood(scale) else if (scale == Scale.MAJOR) "Major, sunny" else "Minor, moody" }, { onKey(key.copy(scale = scale)) }, Modifier.weight(1f), on = scale == key.scale)
        }
    }
    (0..11).chunked(4).forEach { four ->
        ButtonRow(Modifier.fillMaxWidth()) {
            four.forEach { root ->
                val name = Key(root, key.scale).rootName
                SoftButton(name, { onKey(key.copy(root = root)) }, Modifier.weight(1f), on = root == key.root, textSize = 20.sp, spoken = spokenNote(name))
            }
        }
    }
}

/** Which progressions the sheet shows: the ones from the key's own pads, or those that may leave the key. */
private enum class Shelf(val word: String, val moods: List<Mood>) {
    SIMPLE("Simple", emptyList()), JAZZ("Jazz", Mood.entries.filter { it.jazz }), WARM("Warm", listOf(Mood.WARM));

    companion object {
        fun of(groove: GrooveUi): Shelf = if (groove.feeling.isEmpty()) SIMPLE else entries.firstOrNull { feelingOf(groove.feeling)?.mood in it.moods } ?: JAZZ
    }
}

/** Chords that light up on the pads: one of Tomo's by how it feels, or his own. */
@Composable
fun ChordsSheet(groove: GrooveUi, parts: GrooveModel, onClose: () -> Unit, modifier: Modifier = Modifier) = SheetFrame(LocalSay.current.or("Path", "Progression"), onClose, modifier) {
    val say = LocalSay.current
    val key = groove.key
    val pads = groove.progressionPads
    val offered = groove.padChords
    val chords = remember(key) { chordsOf(key) }
    fun pick(four: List<Int>) { parts.setProgression(four); if (four.isNotEmpty()) parts.hearProgression() }
    fun pickFeeling(steps: List<ChordStep>) { parts.setFeeling(steps); parts.hearProgression() }
    // The one of them that he changes.
    var change by remember { mutableStateOf<Int?>(null) }
    var shelf by remember { mutableStateOf(Shelf.of(groove)) }
    if (pads.isEmpty()) Quiet("Pick a feeling. The chord to play gets a gold ring on the pads, and the next one gold dots.") else {
        Quiet(if (change != null) "Now pick the chord that goes there." else if (groove.feeling.isEmpty()) "A bar each. Tap one to change it." else "They are on your pads now, in this order. Tap one to change it.", Modifier.fillMaxWidth())
        pads.withIndex().chunked(4).forEach { four ->
            ButtonRow(Modifier.fillMaxWidth()) {
                four.forEach { (i, pad) -> SoftButton(say.chord(offered[pad]), { change = if (change == i) null else i }, Modifier.weight(1f).height(LocalSizes.current.tall(60.dp)), fill = if (change == i) Tomo.Text else Tomo.Gold, textSize = 20.sp, spoken = "Chord ${i + 1}: ${offered[pad].spoken}. Change it") }
                if (pads.size > 4) repeat(4 - four.size) { Spacer(Modifier.weight(1f)) }
            }
        }
        if (groove.feeling.isNotEmpty() && groove.loopBars < FEELING_BEATS / 4) Quiet("With only ${groove.loopBars} bars they go by twice as fast. Four bars suit them better.", Modifier.fillMaxWidth())
    }
    val slot = change?.takeIf { it in pads.indices }
    if (slot != null) offered.indices.chunked(4).forEach { four ->
        ButtonRow(Modifier.fillMaxWidth()) {
            four.forEach { pad ->
                SoftButton(say.chord(offered[pad]), {
                    change = null
                    if (groove.feeling.isEmpty()) pick(pads.toMutableList().also { it[slot] = pad })
                    else pickFeeling(groove.feeling.toMutableList().also { it[slot] = it[slot].copy(up = (offered[pad].root - key.root).mod(12), quality = offered[pad].quality) })
                }, Modifier.weight(1f).height(LocalSizes.current.tall(60.dp)), on = pads[slot] == pad, textSize = 20.sp, spoken = "Put ${offered[pad].spoken} there")
            }
        }
    } else {
        if (pads.isNotEmpty()) {
            ButtonRow(Modifier.fillMaxWidth()) {
                SoftButton("Tracks follow", { parts.setFollows(!groove.follows) }, Modifier.weight(1f), on = groove.follows, textSize = 16.sp, spoken = "Tracks follow the chords")
                SoftButton(say.or("No path", "No progression"), { pick(emptyList()) }, Modifier.weight(1f), textSize = 16.sp)
            }
            Quiet(if (groove.follows) "Bass, Rhythm and Lead move along to each chord. What you played stays as it is." else "With Tracks follow, a short loop moves along to each chord.", Modifier.fillMaxWidth())
        }
        Choices(Shelf.entries.map { Choice(it.word, spoken = "${it.word} progressions") }, shelf.ordinal, { shelf = Shelf.entries[it] }, Modifier.fillMaxWidth(), textSize = 17.sp)
        if (shelf == Shelf.SIMPLE) progressionsOf(key.scale).chunked(2).forEach { two ->
            ButtonRow(Modifier.fillMaxWidth()) {
                two.forEach { one ->
                    val names = one.pads.joinToString(" ") { chords[it].name }
                    // With jazz on the pads these are still plain ones.
                    val felt = if (say.friendly) one.pads.joinToString(" ") { say.copy(jazz = false).chord(chords[it]) } else names
                    val on = one.pads == groove.progression
                    Pressable({ pick(one.pads) }, Modifier.weight(1f).height(LocalSizes.current.tall(60.dp)).drawBehind { drawPath(lozenge(0f, 0f, size.width, size.height), if (on) Tomo.Chosen else Tomo.Control) }, "${one.name}: $names", if (on) "On" else "Off") {
                        Column(Modifier.padding(horizontal = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Line(say.path(one.name), 17.sp, 700, color = if (on) Tomo.Ink else Tomo.Text)
                            Line(felt, 14.sp, 600, color = if (on) Tomo.Ink else Tomo.QuietText)
                        }
                    }
                }
            }
        }
        for (mood in shelf.moods) {
            if (shelf.moods.size > 1) Line(mood.word, 16.sp, 700, Modifier.padding(top = 4.dp).semantics { heading() }, Tomo.QuietText)
            for (one in feelingsOf(key.scale).filter { it.mood == mood }) FeelingRow(one, one.steps == groove.feeling) { pickFeeling(one.steps) }
        }
    }
}

/** One of them, by its name and by how it feels. A tap plays it and puts it on the pads. */
@Composable
private fun FeelingRow(one: Feeling, on: Boolean, onPick: () -> Unit) =
    Pressable(onPick, Modifier.fillMaxWidth().heightIn(min = 56.dp).background(if (on) Tomo.Chosen else Tomo.Control, RoundedCornerShape(24.dp)), "${one.name}: ${one.line}", if (on) "On" else "Off") {
        Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 6.dp)) {
            Line(one.name, 17.sp, 700, color = if (on) Tomo.Ink else Tomo.Text)
            Text(one.line, Modifier.fillMaxWidth(), style = words(LocalSizes.current.words(14.sp), 500, if (on) Tomo.Ink else Tomo.QuietText), lineHeight = 1.45.em)
        }
    }

@Composable
fun SoundSheet(sound: SoundCharacter, onSound: (SoundCharacter) -> Unit, onClose: () -> Unit, modifier: Modifier = Modifier) =
    SheetFrame("Your phone's sound", onClose, modifier) {
        SoundCharacter.entries.forEach { one ->
            SoftButton(one.title, { onSound(one) }, Modifier.fillMaxWidth().height(LocalSizes.current.tall(64.dp)), on = one == sound, textSize = 20.sp)
        }
        Quiet("Tap one to hear it. With an FM-1 plugged in, the FM-1 makes the sound.")
    }
