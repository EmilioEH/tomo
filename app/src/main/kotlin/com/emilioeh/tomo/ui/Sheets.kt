package com.emilioeh.tomo.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.emilioeh.tomo.TomoUi
import com.emilioeh.tomo.audio.SoundCharacter
import com.emilioeh.tomo.contracts.FirmwareId
import com.emilioeh.tomo.contracts.LinkState
import com.emilioeh.tomo.play.Key
import com.emilioeh.tomo.play.Scale
import com.emilioeh.tomo.play.spokenNote
import com.emilioeh.tomo.profiles.Profiles
import com.emilioeh.tomo.ui.parts.BeatDots
import com.emilioeh.tomo.ui.parts.ButtonRow
import com.emilioeh.tomo.ui.parts.Pressable
import com.emilioeh.tomo.ui.parts.SoftButton
import com.emilioeh.tomo.ui.theme.Glyph
import com.emilioeh.tomo.ui.theme.GlyphIcon
import com.emilioeh.tomo.ui.theme.Line
import com.emilioeh.tomo.ui.theme.Tomo
import com.emilioeh.tomo.ui.theme.words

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
            .padding(start = 26.dp, end = 14.dp, top = 14.dp, bottom = 26.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Line(title, 24.sp, 800, Modifier.weight(1f).semantics { heading() })
            Pressable(onClose, spoken = "Close") { GlyphIcon(Glyph.CLOSE, 22.dp, Tomo.QuietText, Tomo.Panel) }
        }
        Column(
            Modifier.padding(top = 6.dp, end = 12.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) { content() }
    }
}

@Composable
fun Notice(text: String, modifier: Modifier = Modifier) =
    Text(text, modifier, style = words(16.sp, 500), lineHeight = 22.sp)

@Composable
private fun Quiet(text: String, modifier: Modifier = Modifier) =
    Text(text, modifier, style = words(15.sp, 500, Tomo.QuietText), lineHeight = 21.sp)

@Composable
fun TempoSheet(
    ui: TomoUi,
    beat: State<Float>,
    onBpm: (Int) -> Unit,
    onTap: (nanos: Long) -> Unit,
    onMetronome: (Boolean) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    onConfirmBpm: () -> Unit = {},
    onCancelBpm: () -> Unit = {},
) = SheetFrame("Tempo", onClose, modifier) {
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        StepButton(Glyph.MINUS, "Slower") { onBpm(ui.bpm - 1) }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            BpmField(ui.bpm, onBpm)
            Line("beats a minute", 14.sp, 500, color = Tomo.QuietText)
        }
        StepButton(Glyph.PLUS, "Faster") { onBpm(ui.bpm + 1) }
    }
    ui.tempoWarnPendingBpm?.let { nextBpm ->
        Notice("Changing tempo from ${ui.bpm} to $nextBpm will pitch your loops like tape.")
        ButtonRow(Modifier.fillMaxWidth()) {
            SoftButton("Change tempo", onConfirmBpm, Modifier.weight(1f), fill = Tomo.Gold)
            SoftButton("Keep ${ui.bpm}", onCancelBpm, Modifier.weight(1f))
        }
    }
    BeatDots(beat, Tomo.hot(ui.fm1Ready), Modifier.align(Alignment.CenterHorizontally).width(176.dp).height(44.dp))
    ButtonRow(Modifier.fillMaxWidth()) {
        SoftButton("Tap the beat", { onTap(System.nanoTime()) }, Modifier.weight(1f).height(72.dp), fill = Tomo.Coral, textSize = 20.sp)
        SoftButton("Click", { onMetronome(!ui.metronome) }, Modifier.weight(.7f).height(72.dp), on = ui.metronome, textSize = 20.sp, spoken = "Metronome click")
    }
    Quiet("Tap four times in time with a song and Tomo finds its tempo.")
}

@Composable
private fun StepButton(glyph: Glyph, spoken: String, onClick: () -> Unit) =
    SoftButton("", onClick, Modifier.width(76.dp).height(60.dp), glyph = glyph, spoken = spoken, glyphSize = 22.dp)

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
        textStyle = words(52.sp, 800).copy(textAlign = TextAlign.Center),
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
        cursorBrush = SolidColor(Tomo.Coral),
    )
}

@Composable
fun DeviceSheet(
    ui: TomoUi,
    onFirmware: () -> Unit,
    onCheck: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    onCalibrate: (() -> Unit)? = null,
) {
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
                link.profile.tips["ROUT"]?.let { Quiet("If the pads play another track than you expect: $it") }
                SoftButton("It's another firmware", onFirmware, Modifier.fillMaxWidth())
            }
        }
        if (link !is LinkState.Ready) Fact("Memory chip", ui.badge)
        if (onCalibrate != null) SoftButton("Calibrate delay", onCalibrate, Modifier.fillMaxWidth())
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
            SoftButton(if (scale == Scale.MAJOR) "Major, sunny" else "Minor, moody", { onKey(key.copy(scale = scale)) }, Modifier.weight(1f), on = scale == key.scale)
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

@Composable
fun SoundSheet(sound: SoundCharacter, onSound: (SoundCharacter) -> Unit, onClose: () -> Unit, modifier: Modifier = Modifier) =
    SheetFrame("Your phone's sound", onClose, modifier) {
        SoundCharacter.entries.forEach { one ->
            SoftButton(one.title, { onSound(one) }, Modifier.fillMaxWidth().height(64.dp), on = one == sound, textSize = 20.sp)
        }
        Quiet("Tap one to hear it. With an FM-1 plugged in, the FM-1 makes the sound.")
    }
