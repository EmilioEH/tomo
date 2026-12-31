package com.emilioeh.tomo.ui

import com.emilioeh.tomo.groove.LONGEST_NAME
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.emilioeh.tomo.contracts.ExportedWav
import com.emilioeh.tomo.groove.color
import com.emilioeh.tomo.tape.JamKeeper
import com.emilioeh.tomo.tape.JamsUi
import com.emilioeh.tomo.tape.Performance
import com.emilioeh.tomo.tape.Performances
import com.emilioeh.tomo.tape.PerformancesUi
import com.emilioeh.tomo.ui.parts.ButtonRow
import com.emilioeh.tomo.ui.parts.Choice
import com.emilioeh.tomo.ui.parts.Choices
import com.emilioeh.tomo.ui.parts.HoldButton
import com.emilioeh.tomo.ui.parts.Pressable
import com.emilioeh.tomo.ui.parts.SoftButton
import com.emilioeh.tomo.ui.theme.Glyph
import com.emilioeh.tomo.ui.theme.GlyphIcon
import com.emilioeh.tomo.ui.theme.Line
import com.emilioeh.tomo.ui.theme.LocalSizes
import com.emilioeh.tomo.ui.theme.Tomo
import com.emilioeh.tomo.ui.theme.words
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Something he can type over. */
@Composable
fun NameField(name: String, onName: (String) -> Unit, spoken: String, onDone: () -> Unit, modifier: Modifier = Modifier) = BasicTextField(
    value = name,
    onValueChange = { onName(it.take(60)) },
    modifier = modifier.fillMaxWidth().heightIn(min = 56.dp).background(Tomo.Control, RoundedCornerShape(24.dp)).semantics { contentDescription = spoken },
    textStyle = words(LocalSizes.current.words(19.sp), 700),
    singleLine = true,
    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
    keyboardActions = KeyboardActions(onDone = { onDone() }),
    cursorBrush = SolidColor(Tomo.Gold),
    decorationBox = { words -> Box(Modifier.padding(horizontal = 20.dp, vertical = 16.dp)) { words() } }, // the whole field takes a tap
)

/** A short name to type over: the old one is picked already, and the keyboard is up. */
@Composable
fun RenameField(name: String, onName: (String) -> Unit, spoken: String, onDone: () -> Unit, /** The keyboard comes by itself. */ focused: Boolean = true) {
    var field by remember { mutableStateOf(TextFieldValue(name, TextRange(0, name.length))) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { if (focused) focus.requestFocus() }
    BasicTextField(
        value = field,
        onValueChange = {
            // A little more than fits, so that nothing he is still changing gets lost.
            if (it.text.length <= 2 * LONGEST_NAME) { field = it; onName(it.text) }
        },
        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).background(Tomo.Control, RoundedCornerShape(24.dp)).focusRequester(focus).semantics { contentDescription = spoken },
        textStyle = words(LocalSizes.current.words(19.sp), 700),
        singleLine = true,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { onDone() }),
        cursorBrush = SolidColor(Tomo.Gold),
        decorationBox = { words -> Box(Modifier.padding(horizontal = 20.dp, vertical = 16.dp)) { words() } },
    )
}

/** Save the jam he is in, or open another one. */
@Composable
fun JamsSheet(jams: JamKeeper, ui: JamsUi, somethingToSave: Boolean, onClose: () -> Unit, modifier: Modifier = Modifier) = SheetFrame("Your jams", onClose, modifier) {
    var name by remember(ui.open) { mutableStateOf(jams.suggestedName()) }
    if (somethingToSave) {
        NameField(name, { name = it }, "Name of this jam", { jams.save(name) })
        ButtonRow(Modifier.fillMaxWidth()) {
            SoftButton(if (ui.busy == "Saving") "Saving" else "Save", { if (ui.busy == null) jams.save(name) }, Modifier.weight(1f), fill = Tomo.Gold, glyph = Glyph.SAVE)
            if (ui.open != null) SoftButton("Save as new", { if (ui.busy == null) jams.save(name, asNew = true) }, Modifier.weight(1f))
        }
    } else {
        Notice("Make a part or record a sound, and you can save it here.")
    }
    ui.message?.let { Notice(it, Modifier.fillMaxWidth()) }
    if (somethingToSave) SoftButton("Start with empty tracks", jams::startNew, Modifier.fillMaxWidth(), glyph = Glyph.PLUS, glyphSize = 17.dp)
    if (ui.saved.isNotEmpty()) Line("Saved", 16.sp, 700, color = Tomo.QuietText)
    var asked by remember { mutableStateOf<String?>(null) }
    ui.saved.forEach { jam ->
        Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(6.dp)) {
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
                Pressable({ if (ui.busy == null) jams.open(jam.id) }, Modifier.weight(1f), spoken = "Open ${jam.name}") {
                    Column(Modifier.fillMaxWidth()) {
                        Line(jam.name, 17.sp, 700, color = if (jam.id == ui.open?.id) Tomo.Gold else Tomo.Text)
                        Line(if (jam.id == ui.open?.id) "Open now" else dayOf(jam.savedAtEpochMs), 14.sp, 500, color = Tomo.QuietText)
                    }
                }
                Pressable({ asked = if (asked == jam.id) null else jam.id }, spoken = "Delete ${jam.name}") { GlyphIcon(Glyph.CLOSE, 16.dp, Tomo.QuietText, Tomo.Panel) }
            }
            if (asked == jam.id) HoldButton("Hold to delete it for good", { asked = null; jams.delete(jam.id) }, Modifier.fillMaxWidth())
        }
    }
}

private fun dayOf(ms: Long) = DateTimeFormatter.ofPattern("MMMM d, h:mm a", Locale.US).withZone(ZoneId.systemDefault()).format(Instant.ofEpochMilli(ms))

private val ROUNDS = listOf(1, 2, 4, 8)

/** The last step: one file with everything he hears, or the jam itself kept in Tomo. */
@Composable
fun ShareSheet(jams: JamKeeper, ui: JamsUi, performances: Performances, onPerform: () -> Unit, hasMusic: Boolean, somethingToSave: Boolean, song: Int, onSend: (ExportedWav) -> Unit, onClose: () -> Unit, modifier: Modifier = Modifier) = SheetFrame("Share or save", onClose, modifier) {
    var rounds by remember { mutableStateOf(2) }
    var wholeSong by remember(song > 0) { mutableStateOf(song > 0) }
    var name by remember(ui.open) { mutableStateOf(jams.suggestedName()) }
    val live by performances.state.collectAsState()
    DisposableEffect(performances) { onDispose { performances.stopHearing(); performances.settle() } }
    val made = live.kept.firstOrNull { it.id == live.fresh }
    live.message?.let { Notice(it, Modifier.fillMaxWidth()) }
    if (made != null) {
        // He has just played it, so this is about nothing else. The next time the rest is here again.
        Line("Your performance", 16.sp, 700, color = Tomo.QuietText)
        PerformanceRow(made, performances, live, onSend, big = true)
        SoftButton("Record another", onPerform, Modifier.fillMaxWidth(), spoken = "Record another performance")
        return@SheetFrame
    }
    val mixed = ui.mixed
    val mixing = ui.mixing
    LaunchedEffect(Unit) { if (mixed == null && mixing == null) jams.quietMessage() } // what was said about saving is old by now
    when {
        !hasMusic -> Notice("Make a part first. Then Tomo can turn your jam into one file.", Modifier.fillMaxWidth())
        mixing != null -> {
            Notice(ui.mixingNote ?: "Making your mix")
            Box(Modifier.fillMaxWidth().height(16.dp).background(Tomo.Control, RoundedCornerShape(8.dp))) {
                Box(Modifier.fillMaxWidth(mixing.coerceIn(.04f, 1f)).height(16.dp).background(Tomo.Gold, RoundedCornerShape(8.dp)))
            }
            SoftButton("Stop", jams::cancelMix, Modifier.fillMaxWidth())
        }
        mixed != null -> {
            Line(mixed.fileName, 18.sp, 700)
            ui.message?.let { Notice(it, Modifier.fillMaxWidth()) }
            SoftButton("Send it", { onSend(mixed) }, Modifier.fillMaxWidth().height(LocalSizes.current.tall(64.dp)), fill = Tomo.Gold, glyph = Glyph.SHARE, textSize = 20.sp)
            SoftButton("Make another", jams::forgetMix, Modifier.fillMaxWidth())
        }
        else -> {
            Line("Send it as music", 16.sp, 700, color = Tomo.QuietText)
            if (song > 0) Choices(listOf(Choice("The song"), Choice("Just this loop")), if (wholeSong) 0 else 1, { wholeSong = it == 0 }, Modifier.fillMaxWidth())
            if (!wholeSong) Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                Line("Rounds", 16.sp, 700)
                Choices(ROUNDS.map { Choice("$it", spoken = if (it == 1) "Once" else "$it times") }, ROUNDS.indexOf(rounds), { rounds = ROUNDS[it] }, Modifier.weight(1f), textSize = 19.sp)
            }
            val long = if (wholeSong) jams.secondsOfSong() else jams.secondsOf(rounds)
            val fits = long <= JamKeeper.LONGEST_MIX_SECONDS
            Notice(if (fits) "That makes ${if (long >= 60) "${long / 60} min ${long % 60} s" else "$long seconds"} of music, with your effects." else "A mix can be 15 minutes at most, and this is longer.", Modifier.fillMaxWidth())
            if (fits) SoftButton("Make the mix", { jams.mix(rounds, wholeSong) }, Modifier.fillMaxWidth().height(LocalSizes.current.tall(64.dp)), fill = Tomo.Gold, textSize = 20.sp)
        }
    }
    if (mixing != null || mixed != null) return@SheetFrame
    if (performances.possible && (hasMusic || live.kept.isNotEmpty())) {
        Line("Play it live", 16.sp, 700, color = Tomo.QuietText)
        SoftButton("Record a performance", onPerform, Modifier.fillMaxWidth(), fill = Tomo.Record, spoken = "Record a performance")
        Notice("Keeps your mutes, Tape Stop and slider moves.", Modifier.fillMaxWidth())
        live.kept.forEach { PerformanceRow(it, performances, live, onSend, big = false) }
    }
    if (!somethingToSave) return@SheetFrame
    Line("Keep it in Tomo", 16.sp, 700, color = Tomo.QuietText)
    NameField(name, { name = it }, "Name of this jam", { jams.save(name) })
    ButtonRow(Modifier.fillMaxWidth()) {
        SoftButton(if (ui.busy == "Saving") "Saving" else "Save", { if (ui.busy == null) jams.save(name) }, Modifier.weight(1f), glyph = Glyph.SAVE, spoken = "Save this jam")
        if (ui.open != null) SoftButton("Save as new", { if (ui.busy == null) jams.save(name, asNew = true) }, Modifier.weight(1f))
    }
    ui.message?.let { Notice(it, Modifier.fillMaxWidth()) }
}

/** One he has made: hear it, send it, or let it go. */
@Composable
private fun PerformanceRow(it: Performance, performances: Performances, live: PerformancesUi, onSend: (ExportedWav) -> Unit, big: Boolean) = Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(6.dp)) {
    val name = performances.nameOf(it)
    val playing = live.playing == it.id
    var asked by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
        Pressable({ performances.hear(it.id) }, spoken = if (playing) "Stop $name" else "Hear $name") { GlyphIcon(if (playing) Glyph.STOP else Glyph.PLAY, 22.dp, Tomo.Gold, Tomo.Panel) }
        Column(Modifier.weight(1f)) {
            Line(name.removePrefix("Performance from "), 17.sp, 700)
            Line("%d:%02d, %d MB".format(it.seconds / 60, it.seconds % 60, maxOf(1, it.bytes / 1_000_000)), 14.sp, 500, color = Tomo.QuietText)
        }
        if (!big) Pressable({ performances.send(it, onSend) }, spoken = "Send $name") { GlyphIcon(Glyph.SHARE, 20.dp, if (live.sending == it.id) Tomo.QuietText else Tomo.Text, Tomo.Panel) }
        Pressable({ asked = !asked }, spoken = "Delete $name") { GlyphIcon(Glyph.CLOSE, 16.dp, Tomo.QuietText, Tomo.Panel) }
    }
    if (big) SoftButton(if (live.sending == it.id) "One moment" else "Send this performance", { performances.send(it, onSend) }, Modifier.fillMaxWidth().height(LocalSizes.current.tall(64.dp)), fill = Tomo.Gold, glyph = Glyph.SHARE)
    if (asked) HoldButton("Hold to delete it for good", { asked = false; performances.delete(it.id) }, Modifier.fillMaxWidth())
}
