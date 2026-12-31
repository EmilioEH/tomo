package com.emilioeh.tomo.ui

import com.emilioeh.tomo.groove.LONGEST_NAME
import com.emilioeh.tomo.tape.TapePage
import com.emilioeh.tomo.ui.theme.LocalSizes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.emilioeh.tomo.LineUp
import com.emilioeh.tomo.TomoModel
import com.emilioeh.tomo.TomoUi
import com.emilioeh.tomo.audio.fx.DirtKind
import com.emilioeh.tomo.audio.fx.EchoTime
import com.emilioeh.tomo.audio.fx.FxKnob
import com.emilioeh.tomo.contracts.OutputRoute
import com.emilioeh.tomo.fxsample.PHONE_TARGETS
import com.emilioeh.tomo.fxsample.SoundModel
import com.emilioeh.tomo.fxsample.SoundUi
import com.emilioeh.tomo.fxsample.XyTarget
import com.emilioeh.tomo.fxsample.word
import com.emilioeh.tomo.fxsample.words
import com.emilioeh.tomo.ui.parts.ButtonRow
import com.emilioeh.tomo.ui.parts.Pressable
import com.emilioeh.tomo.ui.parts.SoftButton
import com.emilioeh.tomo.ui.parts.StringSlider
import com.emilioeh.tomo.ui.parts.Switch
import com.emilioeh.tomo.ui.theme.Line
import com.emilioeh.tomo.ui.theme.Tomo

/** A word, a second line and a switch. */
@Composable
fun SwitchRow(title: String, under: String, on: Boolean, onSwitch: (Boolean) -> Unit, modifier: Modifier = Modifier) =
    Pressable({ onSwitch(!on) }, modifier.fillMaxWidth(), spoken = "$title. $under", state = if (on) "On" else "Off") {
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Line(title, 17.sp, 700)
                Quiet(under)
            }
            Switch(on, Modifier.size(54.dp, 30.dp))
        }
    }

private val OUTPUT_NAMES = listOf(
    OutputRoute.SPEAKER to "Phone speaker",
    OutputRoute.OTHER to "Headphones",
    OutputRoute.BLUETOOTH to "Bluetooth",
    OutputRoute.FM1_RETURN to "The FM-1",
)

/** Where Tomo's sound comes out, and whether the FM-1 does too. */
@Composable
fun OutputSheet(model: TomoModel, ui: TomoUi, onLineUp: () -> Unit, onClose: () -> Unit, modifier: Modifier = Modifier) = SheetFrame("Sound comes out of", onClose, modifier) {
    OUTPUT_NAMES.forEach { (route, name) ->
        val there = if (route == OutputRoute.FM1_RETURN) ui.mayPlayThroughFm1 else route in ui.outputs
        if (there) SoftButton(name, { model.useOutput(route) }, Modifier.fillMaxWidth().height(LocalSizes.current.tall(60.dp)), on = route == ui.output, textSize = 19.sp)
    }
    if (ui.output == OutputRoute.FM1_RETURN) ui.profile?.tips?.let { it["USB VOLUME"] ?: it["USB Loopback"] }?.let { Quiet(it) }
    if (ui.fm1Ready) {
        if (ui.mayMonitor) {
            SwitchRow("Hear the FM-1 here too", "It sounds a little late, with your effects on it.", ui.monitor, model::setMonitor)
        } else {
            Quiet(if (ui.output == OutputRoute.BLUETOOTH) "The FM-1 can't come out of Bluetooth too. It would be far too late." else "The FM-1 plays itself already, so Tomo sends only your loops and sounds.")
        }
    }
    SoftButton("Loops land off the beat?", onLineUp, Modifier.fillMaxWidth())
}

/** He plays along with the click, and Tomo learns how late this output is. */
@Composable
fun LineUpSheet(model: TomoModel, ui: TomoUi, onClose: () -> Unit, modifier: Modifier = Modifier) = SheetFrame("Line up my recordings", onClose, modifier) {
    val now = ui.lineUp
    when {
        now == null -> {
            Notice("Only needed when your loops land early or late. You tap along with a click, and Tomo learns how late the sound is.")
            ui.trims[ui.output]?.let { Quiet("Lined up already, by $it thousandths of a second.") }
            SoftButton("Start", model::startLineUp, Modifier.fillMaxWidth().height(LocalSizes.current.tall(64.dp)), fill = Tomo.Gold, textSize = 20.sp)
            if (ui.output in ui.trims) SoftButton("Back to how it was", { model.setTrim(null) }, Modifier.fillMaxWidth())
        }
        now.trimMs != null -> {
            Notice("Done. New loops will land where you hear them.")
            SoftButton("Good", onClose, Modifier.fillMaxWidth().height(LocalSizes.current.tall(64.dp)), fill = Tomo.Gold, textSize = 20.sp)
        }
        now.failed -> {
            Notice("Those taps were too far apart to go by, so nothing changed.")
            SoftButton("Try again", model::startLineUp, Modifier.fillMaxWidth().height(LocalSizes.current.tall(64.dp)), fill = Tomo.Gold, textSize = 20.sp)
        }
        else -> {
            Notice("Listen to the click and tap right on it.")
            // The moment the finger comes down counts, not when the screen gets to it.
            Box(
                Modifier.fillMaxWidth().height(150.dp).pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) for (change in awaitPointerEvent().changes) if (change.pressed && !change.previousPressed) model.tapAlongNow(change.uptimeMillis * 1_000_000)
                    }
                },
            ) { SoftButton("Tap", {}, Modifier.matchParentSize(), fill = Tomo.Gold, textSize = 30.sp) }
            Quiet(if (now.taps == 0) "Go on for eight taps." else "${LineUp.TAPS - now.taps} more")
        }
    }
}

/** What is one tap further away than the sliders. */
@Composable
fun EffectsSheet(model: SoundModel, ui: SoundUi, onClose: () -> Unit, modifier: Modifier = Modifier) = SheetFrame("Distortion, echo and whistle", onClose, modifier) {
    Line("Kind of distortion", 16.sp, 700, color = Tomo.QuietText)
    ButtonRow(Modifier.fillMaxWidth()) {
        DirtKind.entries.forEach { kind -> SoftButton(kind.word, { model.setFx(FxKnob.DIRT_KIND, kind.knob) }, Modifier.weight(1f), on = kind == ui.dirtKind, textSize = 16.sp) }
    }
    if (ui.fx.getValue(FxKnob.DIRT) == 0f) Quiet("You hear it once Distortion is up.")
    Line("Echo repeats every", 16.sp, 700, color = Tomo.QuietText)
    EchoTime.entries.chunked(2).forEach { two ->
        ButtonRow(Modifier.fillMaxWidth()) {
            two.forEach { time -> SoftButton(time.words.replaceFirstChar(Char::uppercase), { model.setFx(FxKnob.ECHO_TIME, time.knob) }, Modifier.weight(1f), on = time == ui.echoTime, textSize = 16.sp) }
            if (two.size == 1) Box(Modifier.weight(1f))
        }
    }
    if (ui.fx.getValue(FxKnob.ECHO) == 0f) Quiet("You hear it once Echo is up.")
    Line(FxKnob.RESONANCE.word, 16.sp, 700, color = Tomo.QuietText)
    StringSlider(ui.fx.getValue(FxKnob.RESONANCE), { model.setFx(FxKnob.RESONANCE, it) }, FxKnob.RESONANCE.word, Modifier.fillMaxWidth())
    Quiet("Makes Bright whistle a little where it cuts. You hear it once Bright is away from the middle.")
}

/** What the X/Y pad moves. Each firmware keeps its own choice. */
@Composable
fun XySheet(model: SoundModel, ui: SoundUi, firmware: String?, onClose: () -> Unit, modifier: Modifier = Modifier) = SheetFrame("What the pad moves", onClose, modifier) {
    val fm1 = ui.targets.filter { it.onFm1 }
    @Composable
    fun pickOne(title: String, now: XyTarget, onPick: (XyTarget) -> Unit) {
        Line(title, 16.sp, 700, color = Tomo.QuietText)
        (PHONE_TARGETS + fm1).chunked(3).forEach { three ->
            ButtonRow(Modifier.fillMaxWidth()) {
                three.forEach { target -> SoftButton(target.name, { onPick(target) }, Modifier.weight(1f), on = target.id == now.id, fill = if (target.id != now.id) Tomo.Control else if (target.onFm1) Tomo.Mint else Tomo.Gold, textSize = 15.sp) }
                repeat(3 - three.size) { Box(Modifier.weight(1f)) }
            }
        }
    }
    pickOne("Left and right", ui.x) { model.setXy(it, ui.y) }
    pickOne("Up and down", ui.y) { model.setXy(ui.x, it) }
    if (fm1.isNotEmpty()) Quiet("The last ${fm1.size} are knobs on ${firmware ?: "your FM-1"}. Tomo remembers your choice for it.")
}

/** The name on a sound's pad. */
@Composable
fun RenameSheet(model: SoundModel, ui: SoundUi, onClose: () -> Unit, modifier: Modifier = Modifier) =
    NameSheet("Name this sound", ui.sound?.name.orEmpty(), "Name of the sound", null, model::rename, onClose, modifier)

/** What a track is called, wherever it is named. */
@Composable
fun RenameTrackSheet(page: TapePage, onClose: () -> Unit, modifier: Modifier = Modifier) =
    NameSheet("Name this track", page.name, "Name of the track", page.groove.usualName(page.part), { page.parts.rename(page.part, it) }, onClose, modifier)

/** [usual] is what it is called without a name of his own. */
@Composable
private fun NameSheet(title: String, now: String, spoken: String, usual: String?, onName: (String) -> Unit, onClose: () -> Unit, modifier: Modifier) = SheetFrame(title, onClose, modifier) {
    var name by remember { mutableStateOf(now) }
    val done = { onName(name); onClose() }
    RenameField(name, { name = it }, spoken, done)
    if (name.trim().length > LONGEST_NAME) Quiet("Tomo keeps the first $LONGEST_NAME letters.")
    ButtonRow(Modifier.fillMaxWidth()) {
        if (usual != null && usual != now) SoftButton("Back to $usual", { onName(""); onClose() }, Modifier.weight(1f))
        SoftButton("Save", done, Modifier.weight(1f), fill = Tomo.Gold)
    }
}
