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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.emilioeh.tomo.Sheet
import com.emilioeh.tomo.TomoUi
import com.emilioeh.tomo.audio.groove.SWINGS
import com.emilioeh.tomo.contracts.FirmwareId
import com.emilioeh.tomo.contracts.LinkState
import com.emilioeh.tomo.groove.color
import com.emilioeh.tomo.play.FEELS
import com.emilioeh.tomo.play.name
import com.emilioeh.tomo.play.playedTake
import com.emilioeh.tomo.play.spoken
import com.emilioeh.tomo.profiles.Profiles
import com.emilioeh.tomo.tape.SourceRow
import com.emilioeh.tomo.tape.TapePage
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
import com.emilioeh.tomo.ui.theme.OnASheet
import com.emilioeh.tomo.ui.theme.Tomo
import com.emilioeh.tomo.ui.theme.words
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
        ) { OnASheet { content() } }
    }
}

@Composable
fun Notice(text: String, modifier: Modifier = Modifier) =
    Text(text, modifier, style = words(LocalSizes.current.words(16.sp), 500), lineHeight = 1.45.em)

@Composable
fun Quiet(text: String, modifier: Modifier = Modifier) =
    Text(text, modifier, style = words(LocalSizes.current.words(15.sp), 500, Tomo.QuietText), lineHeight = 1.45.em)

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
    Line("How much the song swings", 16.sp, 700, color = Tomo.QuietText)
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
        Line("Straight", 15.sp, 600, color = Tomo.QuietText)
        Line("$percent%", 18.sp, 800, color = Tomo.Gold)
        Line("A lot", 15.sp, 600, color = Tomo.QuietText)
    }
    StringSlider(((groove.swing - SWINGS.start) / wide).toFloat(), { page.parts.setSwing(SWINGS.start + it * wide) }, "How much swing", Modifier.fillMaxWidth(), color = Tomo.Gold)
    val full = groove.tracks.filter { it in groove.withNotes }
    if (full.isEmpty()) return@SheetFrame Quiet("Swing makes every second note come late. Put some notes in, then pick which tracks swing.")
    Line("Which tracks swing", 16.sp, 700, color = Tomo.QuietText)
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

/** What is less often needed, behind More on the song's page. */
@Composable
fun SetupSheet(page: TapePage, modifier: Modifier = Modifier) = SheetFrame("More", page.model::closeSheet, modifier) {
    val model = page.model
    val ui = page.ui
    val groove = page.groove
    val each = Modifier.weight(1f).height(LocalSizes.current.tall(64.dp))
    Line("Record keeps", 16.sp, 700, color = Tomo.QuietText)
    Choices(
        listOf(Choice("Notes", spoken = "Record keeps notes", under = "you can change them"), Choice("Sound", spoken = "Record keeps the sound itself", under = "just as it was")), if (groove.keepsSound) 1 else 0, { page.parts.setKeepsSound(it == 1) },
        Modifier.fillMaxWidth(), color = Tomo.Gold, base = Tomo.Night, tall = 54.dp,
    )
    // Only the sound itself can come from two places.
    if (ui.fm1Ready && groove.keepsSound) {
        if (ui.keysPlaySounds) Quiet("Record keeps your sounds, while the FM-1's keys play them.")
        else {
            Line("Record the sound from", 16.sp, 700, color = Tomo.QuietText)
            SourceRow(page.tape.now.source, page.loops::recordFrom)
        }
    }
    SoftButton("Show others", { page.parts.setMarks(!groove.marks) }, Modifier.fillMaxWidth().height(LocalSizes.current.tall(64.dp)), on = groove.marks, glyph = Glyph.MARKS, spoken = "Show what the other tracks play", under = "marks what they play on pads and strings")
    ButtonRow(Modifier.fillMaxWidth()) {
        SoftButton("Sound out", { model.open(Sheet.OUTPUT) }, each, glyph = Glyph.SOUND, spoken = "Where the sound comes out")
        SoftButton("Kid Lock", model::lock, each, glyph = Glyph.LOCK)
    }
    // An idea that he can leave again. It is about Tomo and not about this song, so it comes last.
    Line("Try it", 16.sp, 700, Modifier.padding(top = 6.dp).semantics { heading() }, Tomo.QuietText)
    SoftButton("Live", { model.tryLive(!ui.tries.live) }, Modifier.fillMaxWidth().height(LocalSizes.current.tall(64.dp)), on = ui.tries.live, spoken = "Live, your tracks as big pads", under = "tap Tomo, and your tracks become big pads")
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
