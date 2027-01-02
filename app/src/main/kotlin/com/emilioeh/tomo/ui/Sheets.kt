package com.emilioeh.tomo.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.emilioeh.tomo.Sheet
import com.emilioeh.tomo.TomoUi
import com.emilioeh.tomo.contracts.FirmwareId
import com.emilioeh.tomo.contracts.LinkState
import com.emilioeh.tomo.groove.color
import com.emilioeh.tomo.play.name
import com.emilioeh.tomo.play.spoken
import com.emilioeh.tomo.profiles.Profiles
import com.emilioeh.tomo.tape.SourceRow
import com.emilioeh.tomo.tape.TapePage
import com.emilioeh.tomo.ui.parts.ButtonRow
import com.emilioeh.tomo.ui.parts.Choice
import com.emilioeh.tomo.ui.parts.Choices
import com.emilioeh.tomo.ui.parts.SoftButton
import com.emilioeh.tomo.ui.theme.Glyph
import com.emilioeh.tomo.ui.theme.Line
import com.emilioeh.tomo.ui.theme.LocalLessMotion
import com.emilioeh.tomo.ui.theme.LocalSizes
import com.emilioeh.tomo.ui.theme.OnASheet
import com.emilioeh.tomo.ui.theme.Tomo
import com.emilioeh.tomo.ui.theme.bar
import com.emilioeh.tomo.ui.theme.mix
import com.emilioeh.tomo.ui.theme.words
import kotlinx.coroutines.launch

/** A panel that comes up from the bottom, over the page. A tap beside it closes it, and so does a pull at its handle or its name, and nowhere else. */
@Composable
fun SheetFrame(title: String, onClose: () -> Unit, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) = BoxWithConstraints(
    Modifier
        .fillMaxSize()
        .background(Tomo.Night.copy(alpha = .6f))
        .pointerInput(Unit) { detectTapGestures { onClose() } }
        .then(modifier)
        .imePadding()
        .padding(top = 12.dp),
    contentAlignment = Alignment.BottomCenter,
) {
    val less = LocalLessMotion.current
    val close by rememberUpdatedState(onClose)
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current.density
    // How far down it is: 1 is all of its height.
    val away = remember { Animatable(if (less) 0f else 1f) }
    LaunchedEffect(Unit) { away.animateTo(0f, spring(dampingRatio = .9f, stiffness = 600f)) }
    val pulls = Modifier.pointerInput(Unit) {
        val speed = VelocityTracker()
        var pulled = 0f
        detectVerticalDragGestures(
            onDragStart = { speed.resetTracking(); pulled = 0f },
            onDragEnd = { if (pulled > 90 * density || speed.calculateVelocity().y > 420 * density && pulled > 0) close() else scope.launch { away.animateTo(0f) } },
            onDragCancel = { scope.launch { away.animateTo(0f) } },
        ) { change, by ->
            pulled = (pulled + by).coerceAtLeast(0f)
            speed.addPosition(change.uptimeMillis, change.position.copy(y = pulled))
            change.consume()
            val to = pulled
            scope.launch { away.snapTo(-to) } // below zero it counts pixels
        }
    }
    Column(
        Modifier
            .widthIn(max = 540.dp)
            .fillMaxWidth()
            .graphicsLayer { translationY = away.value.let { if (it < 0) -it else it * size.height } }
            .pointerInput(Unit) { detectTapGestures { } } // a tap on the panel itself is not a tap beside it
            .drawBehind {
                // It goes on under the bar of the phone.
                val round = CornerRadius(26.dp.toPx())
                drawPath(Path().apply { addRoundRect(RoundRect(Rect(0f, 0f, size.width, size.height + 400.dp.toPx()), topLeft = round, topRight = round)) }, Tomo.Bar)
                bar(Tomo.Gold, round.x, 0f, size.width - 2 * round.x, 2.5.dp.toPx(), 1.25.dp.toPx())
            }
            .padding(start = 18.dp, end = 18.dp, bottom = 14.dp),
    ) {
        Box(Modifier.fillMaxWidth().height(16.dp).then(pulls), Alignment.Center) { Spacer(Modifier.size(44.dp, 5.dp).drawBehind { bar(mix(Tomo.QuietText, Tomo.Bar, .35f), 0f, 0f, size.width, size.height, size.height / 2) }) }
        Row(pulls, verticalAlignment = Alignment.CenterVertically) {
            Line(title, 23.sp, 800, Modifier.weight(1f).semantics { heading() })
            CloseButton(onClose, "Close")
        }
        Column(
            Modifier.padding(top = 8.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(if (LocalSizes.current.air > 0.dp) 8.dp else 12.dp),
        ) { OnASheet { content() } }
    }
}

@Composable
fun Notice(text: String, modifier: Modifier = Modifier) =
    Text(text, modifier, style = words(LocalSizes.current.words(16.sp), 500), lineHeight = 1.45.em)

@Composable
fun Quiet(text: String, modifier: Modifier = Modifier) =
    Text(text, modifier, style = words(LocalSizes.current.words(15.sp), 500, Tomo.QuietText), lineHeight = 1.45.em)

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
