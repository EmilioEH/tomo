package com.emilioeh.tomo.fm1

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.emilioeh.tomo.TomoUi
import com.emilioeh.tomo.contracts.FirmwareProfile
import com.emilioeh.tomo.contracts.Fm1Readout
import com.emilioeh.tomo.contracts.KeyStyle
import com.emilioeh.tomo.contracts.KnobSpec
import com.emilioeh.tomo.contracts.LinkState
import com.emilioeh.tomo.play.CHORD_PADS
import com.emilioeh.tomo.play.PlayModel
import com.emilioeh.tomo.play.PlayState
import com.emilioeh.tomo.play.name
import com.emilioeh.tomo.play.spoken
import com.emilioeh.tomo.play.spokenNote
import com.emilioeh.tomo.ui.Layout
import com.emilioeh.tomo.ui.parts.BeatDots
import com.emilioeh.tomo.ui.parts.Choice
import com.emilioeh.tomo.ui.parts.Choices
import com.emilioeh.tomo.ui.parts.PadLook
import com.emilioeh.tomo.ui.parts.PebbleGrid
import com.emilioeh.tomo.ui.parts.SoftButton
import com.emilioeh.tomo.ui.parts.SongTime
import com.emilioeh.tomo.ui.theme.Glyph
import com.emilioeh.tomo.ui.theme.GlyphIcon
import com.emilioeh.tomo.ui.theme.Line
import com.emilioeh.tomo.ui.theme.LocalGrain
import com.emilioeh.tomo.ui.theme.Side
import com.emilioeh.tomo.ui.theme.Tomo
import com.emilioeh.tomo.ui.theme.iconPair
import com.emilioeh.tomo.ui.theme.mix
import com.emilioeh.tomo.ui.theme.print
import com.emilioeh.tomo.ui.theme.toPaths
import com.emilioeh.tomo.ui.theme.words

/** The colors of the FM-1 itself. */
object Face {
    val Body = Color(0xFF1B2B3A)
    val Button = Color(0xFF263C49)
    val Print = Color(0xFF9FC4BF)
    val Screen = Color(0xFF0E0C16)
}

class Fm1Page(
    val ui: TomoUi,
    val readout: Fm1Readout,
    val play: PlayModel,
    val state: PlayState,
    /** Where he put the knobs from here, by id. */
    val knobs: Map<String, Float>,
    val onKnob: (id: String, place: Float) -> Unit,
    val time: SongTime,
    val onPlayWithout: () -> Unit,
    val onDevice: () -> Unit,
)

@Composable
fun Fm1Screen(page: Fm1Page, layout: Layout, modifier: Modifier = Modifier) {
    val profile = page.ui.profile
    if (profile == null) NoFm1(page, layout, modifier) else {
        var bank by rememberSaveable(profile.id) { mutableIntStateOf(0) }
        val banks = profile.pages.filter { name -> profile.knobs.any { it.page == name } }
        val now = bank.coerceIn(0, maxOf(0, banks.lastIndex))
        val look = Look(page, profile, banks, now) { bank = it }
        when (layout) {
            Layout.UNFOLDED -> Open(look, modifier)
            Layout.COVER -> Folded(look, modifier)
            Layout.COVER_SIDEWAYS -> Column(modifier.fillMaxSize().verticalScroll(rememberScrollState())) { Folded(look, Modifier.height(660.dp)) }
        }
    }
}

private class Look(val page: Fm1Page, val profile: FirmwareProfile, val banks: List<String>, val bank: Int, val onBank: (Int) -> Unit) {
    val live = profile.knobs.any { it.live }

    /** FoMni-1's pages go by the button that opens them, so their own name is that button's job. */
    fun bankName(name: String) = profile.buttons.firstOrNull { it.printed == name }?.role ?: name
    val knobs: List<KnobSpec> get() = banks.getOrNull(bank)?.let { name -> profile.knobs.filter { it.page == name }.sortedBy { it.slot } }.orEmpty()
    fun jobOf(printed: String) = profile.buttons.firstOrNull { it.printed == printed }?.role.orEmpty()

    @Composable
    fun Knob(spec: KnobSpec, across: androidx.compose.ui.unit.Dp, size: TextUnit, small: TextUnit, modifier: Modifier) = FaceKnob(
        spec.label, "Knob ${spec.slot + 1}", across, page.knobs[spec.id], if (spec.live) { place -> page.onKnob(spec.id, place) } else null, spec.isSwitch, size, small, modifier,
    )

    val banksWords = when {
        banks.isEmpty() -> null
        live -> "Slide a knob up or down, and the FM-1 follows."
        else -> "What knobs 1 to 4 do now. Turn them on the FM-1."
    }
}

// ---- unfolded: the whole front panel

private val TOP_KNOBS = listOf("MASTER", "SELECT", "PRESETS", "ALGORITHM")
private val BUTTON_ROWS = listOf(listOf("FX", "SEL", "ENV", "LFO", "EDIT", "GLO"), listOf("HOME", "SAVE", "ARP", "SEQ", "PLAY", "REC"))

@Composable
private fun Open(look: Look, modifier: Modifier) = Column(modifier.fillMaxSize().padding(end = 12.dp)) {
    val grain = LocalGrain.current
    Column(
        Modifier.fillMaxWidth().weight(512f).drawWithCache {
            val r = 56.dp.toPx()
            onDrawBehind {
                drawRoundRect(Face.Body, cornerRadius = androidx.compose.ui.geometry.CornerRadius(r, r))
                grain?.let { drawRoundRect(it, cornerRadius = androidx.compose.ui.geometry.CornerRadius(r, r), alpha = .08f, blendMode = androidx.compose.ui.graphics.BlendMode.Overlay) }
            }
        }.padding(start = 40.dp, end = 40.dp, top = 22.dp, bottom = 30.dp),
    ) {
        Row(Modifier.fillMaxWidth().weight(280f), Arrangement.spacedBy(22.dp)) {
            Column(Modifier.weight(158f).fillMaxHeight(), Arrangement.SpaceBetween) {
                TOP_KNOBS.chunked(2).forEach { two ->
                    Row(Modifier.fillMaxWidth()) {
                        two.forEach { FaceKnob(look.jobOf(it).ifEmpty { "Knob" }, it.lowercase().replaceFirstChar(Char::uppercase), 54.dp, null, null, false, 15.sp, 12.sp, Modifier.weight(1f)) }
                    }
                }
                Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(5.dp)) { listOf("OCT-", "OCT+").forEach { FaceButton(it, look.jobOf(it), Modifier.weight(1f).height(50.dp)) } }
            }
            FaceScreen(look, Modifier.weight(202f).fillMaxHeight().padding(vertical = 4.dp))
            Column(Modifier.weight(366f).fillMaxHeight(), Arrangement.SpaceBetween) {
                Row(Modifier.fillMaxWidth()) {
                    look.knobs.forEach { look.Knob(it, 64.dp, 16.sp, 12.sp, Modifier.weight(1f)) }
                    repeat(4 - look.knobs.size) { Spacer(Modifier.weight(1f)) }
                }
                Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    BUTTON_ROWS.forEach { row ->
                        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(6.dp)) { row.forEach { FaceButton(it, look.jobOf(it), Modifier.weight(1f).height(55.dp), on = it == look.banks.getOrNull(look.bank)) } }
                    }
                }
            }
        }
        KeyMap(look.profile, litKeys(look), { finger, key -> look.keyDown(finger, key) }, { finger -> look.keyUp(finger) }, Modifier.fillMaxWidth().padding(top = 16.dp).weight(180f))
    }
    Row(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 2.dp).heightIn(min = 84.dp), Arrangement.spacedBy(20.dp), Alignment.CenterVertically) {
        Column(Modifier.weight(520f), Arrangement.spacedBy(8.dp)) {
            look.banksWords?.let { Line(it, 16.sp, 500, Modifier.padding(start = 4.dp), Tomo.QuietText) }
            BankChoices(look, Modifier.fillMaxWidth(), 17.sp)
        }
        Pill(look, Modifier.weight(306f))
    }
}

/** What he should know about this FM-1's sound. */
@Composable
private fun Pill(look: Look, modifier: Modifier) {
    val warning = warning(look.profile) ?: return Spacer(modifier)
    Row(
        modifier.background(Tomo.Panel, RoundedCornerShape(42.dp)).padding(horizontal = 24.dp, vertical = 16.dp),
        Arrangement.spacedBy(16.dp),
        Alignment.CenterVertically,
    ) {
        GlyphIcon(Glyph.SOUND, 24.dp, Tomo.Mint, Tomo.Panel)
        Text(warning, Modifier.weight(1f), style = words(15.sp, 700), lineHeight = 20.sp)
    }
}

private fun warning(profile: FirmwareProfile): String? = when {
    "MASTER" in profile.tips -> "Volume also turns down what Tomo records"
    "USB AUDIO" in profile.tips -> "Tomo can only record it with USB AUDIO on Stereo"
    "Drums" in profile.tips -> "Drum pads need a track with a DRUM sound"
    else -> null
}

@Composable
private fun BankChoices(look: Look, modifier: Modifier, size: TextUnit) {
    if (look.banks.size < 2) return
    Choices(look.banks.map { Choice(look.bankName(it), spoken = "${look.bankName(it)} knobs") }, look.bank, look.onBank, modifier, color = Tomo.Mint, tall = 48.dp, textSize = size)
}

/** Only shows what the real button does. Tomo cannot press it. */
@Composable
private fun FaceButton(printed: String, job: String, modifier: Modifier, on: Boolean = false, round: Int = 15) = Column(
    modifier.background(if (on) Tomo.Mint else Face.Button, RoundedCornerShape(round.dp)).padding(horizontal = 2.dp).semantics(mergeDescendants = true) {
        contentDescription = if (job.isEmpty()) "$printed on the FM-1, nothing here" else "$job, $printed on the FM-1"
    },
    Arrangement.Center,
    Alignment.CenterHorizontally,
) {
    val ink = if (on) Tomo.Ink else Tomo.Text
    val parts = if (job.length > 7 && ' ' in job) listOf(job.substringBeforeLast(' '), job.substringAfterLast(' ')) else listOf(job)
    if (job.isNotEmpty()) parts.forEach { Line(it, if (parts.size > 1) 13.sp else 15.sp, 700, color = ink) }
    Line(printed, 11.sp, 500, color = if (on) Tomo.Ink else if (job.isEmpty()) mix(Face.Print, Face.Button, .2f) else Face.Print)
}

/** What the FM-1 is playing, and its own screen where the firmware sends it. */
@Composable
private fun FaceScreen(look: Look, modifier: Modifier) = Column(modifier.background(Face.Screen, RoundedCornerShape(24.dp)).padding(horizontal = 16.dp, vertical = 12.dp)) {
    val readout = look.page.readout
    Line(look.top, 15.sp, 600, Modifier.semantics { heading() }, Face.Print)
    ChordNow(readout.chord, 74.sp, 22.sp, Modifier.weight(1f))
    Line(look.under, 14.sp, 500, color = Face.Print)
    BeatDots(look.page.time.beat, Tomo.Mint, Modifier.padding(top = 10.dp).size(104.dp, 25.dp))
}

private val Look.top: String
    get() {
        val text = page.readout.text.lineSequence().firstOrNull { it.isNotBlank() }?.trim()
        return text ?: if (profile.hasScreenReader) "${banks.getOrNull(bank)?.let(::bankName) ?: profile.displayName} page" else profile.displayName
    }

/** Where the words above come from. */
private val Look.under: String
    get() = when {
        page.readout.text.isNotBlank() -> "Same as on your FM-1"
        page.readout.lastIn.isNotEmpty() -> "It sent ${page.readout.lastIn}"
        page.readout.lastOut.isNotEmpty() -> "Tomo sent ${page.readout.lastOut}"
        else -> "Play something on it"
    }

@Composable
private fun ChordNow(chord: String?, big: TextUnit, small: TextUnit, modifier: Modifier = Modifier) = Row(
    modifier.semantics(mergeDescendants = true) { contentDescription = if (chord == null) "No chord now" else "Chord ${spokenNote(chord)}" },
    Arrangement.spacedBy(8.dp),
    Alignment.CenterVertically,
) {
    if (chord == null) {
        Line("No chord yet", small, 700, color = mix(Face.Print, Face.Screen, .3f))
    } else {
        val root = chord.take(if (chord.getOrNull(1) in listOf('b', '#')) 2 else 1)
        Line(root, big, 800)
        Line(KINDS[chord.drop(root.length)] ?: chord.drop(root.length), small, 700, Modifier.weight(1f, fill = false).padding(top = 18.dp), Face.Print)
    }
}

private val KINDS = mapOf("" to "major", "m" to "minor", "7" to "seventh", "m7" to "minor 7th", "maj7" to "major 7th", "dim" to "dim", "sus2" to "sus 2", "sus4" to "sus 4", "aug" to "aug")

private fun litKeys(look: Look): Set<Int> {
    val profile = look.profile
    val state = look.page.state
    if (profile.keyStyle == KeyStyle.PIANO) return STEPS_UP.indices.filter { FIRST_KEY + STEPS_UP[it] in state.notes }.toSet()
    val chord = look.page.readout.chord ?: state.chord?.name
    return setOfNotNull(profile.blackKeyLabels.indexOf(chord).takeIf { it >= 0 }?.plus(WHITE_KEYS))
}

private const val FIRST_KEY = PlayModel.LOWEST_NOTE

private fun Look.keyDown(finger: Long, key: Int) {
    if (profile.keyStyle == KeyStyle.PIANO) return page.play.noteDown(finger, FIRST_KEY + STEPS_UP[key])
    if (key < WHITE_KEYS) page.play.strum(finger, key) else chordNamed(profile.blackKeyLabels[key - WHITE_KEYS])?.let { page.play.chordDown(finger, it) }
}

private fun Look.keyUp(finger: Long) {
    page.play.padUp(finger)
    page.play.stringUp(finger)
    page.play.chordUp(finger)
}

// ---- folded: four knobs, eight buttons, four pads

private val COVER_BUTTONS = listOf(listOf("ENV", "LFO", "ARP", "PLAY"), listOf("SELECT", "ALGORITHM", "PRESETS", "MASTER"))

@Composable
private fun Folded(look: Look, modifier: Modifier) = Column(modifier.fillMaxSize().padding(horizontal = 6.dp)) {
    Row(
        Modifier.fillMaxWidth().height(84.dp).background(Face.Body, RoundedCornerShape(42.dp)).padding(horizontal = 26.dp),
        Arrangement.spacedBy(12.dp),
        Alignment.CenterVertically,
    ) {
        ChordNow(look.page.readout.chord, 50.sp, 19.sp, Modifier.weight(1f))
        Column(Modifier.widthIn(max = 176.dp), horizontalAlignment = Alignment.End) {
            Line(look.top, 16.sp, 700, Modifier.semantics { heading() })
            Line(look.under, 13.sp, 500, color = Face.Print)
        }
    }
    Spacer(Modifier.height(10.dp))
    BankChoices(look, Modifier.fillMaxWidth(), 16.sp)
    Row(Modifier.fillMaxWidth().padding(top = 12.dp)) {
        look.knobs.forEach { look.Knob(it, 80.dp, 16.sp, 13.sp, Modifier.weight(1f)) }
        if (look.knobs.isNotEmpty()) repeat(4 - look.knobs.size) { Spacer(Modifier.weight(1f)) }
    }
    Line(if (look.live) "Slide a knob to turn it. The buttons are on the FM-1:" else "Hold or press on the FM-1", 15.sp, 600, Modifier.padding(start = 4.dp, top = 12.dp, bottom = 8.dp), Tomo.QuietText)
    COVER_BUTTONS.forEachIndexed { i, row ->
        Row(Modifier.fillMaxWidth().padding(bottom = 7.dp), Arrangement.spacedBy(7.dp)) {
            row.forEach { FaceButton(it, look.jobOf(it), Modifier.weight(1f).height(56.dp), round = if (i == 0) 17 else 28) }
        }
    }
    QuickPads(look, Modifier.fillMaxWidth().weight(1f).padding(top = 4.dp))
    warning(look.profile)?.let { Line(it, 13.sp, 500, Modifier.padding(start = 4.dp, bottom = 4.dp), Tomo.QuietText) }
}

private val QUICK_CHORDS = listOf(0, 1, 2, 5) // F C G Am

@Composable
private fun QuickPads(look: Look, modifier: Modifier) {
    val state = look.page.state
    val play = look.page.play
    if (look.profile.keyStyle == KeyStyle.STRUM) {
        val chords = QUICK_CHORDS.map(CHORD_PADS::get)
        PebbleGrid(
            chords.mapIndexed { i, chord -> PadLook(chord.name, chord.spoken, if (i % 2 == 0) Side.LEFT else Side.RIGHT, i + 2f) },
            4, chords.indices.filter { chords[it] == state.chord }.toSet(), Tomo.Coral, true,
            { finger, i -> play.chordDown(finger, chords[i]) }, play::chordUp, modifier, labelSize = 30.sp, gapX = 12.dp,
        )
    } else {
        val pads = listOf(0, 2, 4, 5) // four that sound well one after the other
        PebbleGrid(
            pads.mapIndexed { i, pad -> state.key.label(pad).let { PadLook(it, spokenNote(it), if (i % 2 == 0) Side.LEFT else Side.RIGHT, i + 2f) } },
            4, pads.indices.filter { pads[it] in state.pads }.toSet(), Tomo.Coral, true,
            { finger, i -> play.padDown(finger, pads[i]) }, play::padUp, modifier, labelSize = 30.sp, gapX = 12.dp,
        )
    }
}

// ---- nothing plugged in

@Composable
private fun NoFm1(page: Fm1Page, layout: Layout, modifier: Modifier) = Column(
    modifier.fillMaxSize().let { if (layout == Layout.COVER_SIDEWAYS) it.verticalScroll(rememberScrollState()) else it }.padding(16.dp),
    Arrangement.Center,
    Alignment.CenterHorizontally,
) {
    val grain = LocalGrain.current
    val asking = page.ui.link is LinkState.AskWhichFirmware
    BoxWithConstraints(if (layout == Layout.COVER_SIDEWAYS) Modifier.size(260.dp, 240.dp) else Modifier.weight(1f, fill = false).size(470.dp, 420.dp), Alignment.Center) {
        Spacer(
            Modifier.fillMaxSize().drawWithCache {
                val z = minOf(size.width / 1.7f, size.height)
                fun half(left: Boolean) = iconPair().into(size.width / 2 + (if (left) -.31f else .31f) * z, size.height / 2, z * .94f, z).toPaths().let { if (left) it.left else it.right }
                val phone = half(true)
                val fm1 = half(false)
                onDrawBehind {
                    print(phone, Tomo.Coral, grain)
                    drawPath(fm1, Tomo.Mint, style = Stroke(4.dp.toPx()))
                }
            },
        )
        Row(Modifier.width(minOf(maxWidth / 1.7f, maxHeight) * 1.46f)) {
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Line("Your", 26.sp, 800, color = Tomo.Ink)
                Line("phone", 26.sp, 800, color = Tomo.Ink)
            }
            Column(Modifier.weight(1f), Arrangement.spacedBy(6.dp), Alignment.CenterHorizontally) {
                GlyphIcon(Glyph.FM, 60.dp, Tomo.Mint)
                Line("FM-1", 26.sp, 800, color = Tomo.Mint)
            }
        }
    }
    val (big, small) = when (val link = page.ui.link) {
        is LinkState.Connecting -> "One moment" to "Tomo is asking the FM-1 who it is."
        is LinkState.AskWhichFirmware -> "Which FM-1 is it?" to "Tomo can't tell which firmware this one has."
        is LinkState.Failed -> "Something is wrong" to link.plainReason
        else -> "Plug in your FM-1" to "Use the USB-C cable. Its real buttons show up here."
    }
    Line(big, 34.sp, 800, Modifier.padding(top = 10.dp).semantics { heading() })
    Text(small, Modifier.padding(top = 6.dp, bottom = 22.dp), style = words(18.sp, 500, Tomo.QuietText), textAlign = TextAlign.Center)
    if (asking) SoftButton("Choose", page.onDevice, Modifier.width(230.dp).height(64.dp), fill = Tomo.Mint, textSize = 20.sp)
    else SoftButton("Play without it", page.onPlayWithout, Modifier.width(230.dp).height(64.dp), fill = Tomo.Coral, textSize = 20.sp)
}
