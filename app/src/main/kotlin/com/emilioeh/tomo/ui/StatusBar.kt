package com.emilioeh.tomo.ui

import com.emilioeh.tomo.ui.theme.fitsHeight
import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.layout.RowScope
import com.emilioeh.tomo.ui.theme.LocalSizes
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.draw.drawBehind
import com.emilioeh.tomo.ui.theme.lozenge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.emilioeh.tomo.TomoUi
import com.emilioeh.tomo.contracts.LinkState
import com.emilioeh.tomo.play.Key
import com.emilioeh.tomo.ui.parts.BeatDots
import com.emilioeh.tomo.ui.parts.Pressable
import com.emilioeh.tomo.ui.parts.SoftButton
import com.emilioeh.tomo.ui.theme.Glyph
import com.emilioeh.tomo.ui.theme.GlyphIcon
import com.emilioeh.tomo.ui.theme.Line
import com.emilioeh.tomo.ui.theme.Tomo

/** The FM-1 link in a name and a second line. */
fun LinkState.inWords(narrow: Boolean): Pair<String, String> = when (this) {
    LinkState.Unplugged -> "No FM-1" to if (narrow) "On your phone" else "Playing on your phone"
    is LinkState.Connecting -> "Plugging in" to if (narrow) "One moment" else "Asking who it is"
    is LinkState.AskWhichFirmware -> "Which FM-1?" to "Tap to choose"
    is LinkState.Ready -> profile.displayName to "Plugged in"
    is LinkState.Failed -> "FM-1 trouble" to "Tap to see why"
}

class StatusActions(val onDevice: () -> Unit, val onTempo: () -> Unit, val onKey: () -> Unit, val onChords: () -> Unit, val onKidLock: () -> Unit, val onKeysOff: () -> Unit, val onSetup: () -> Unit, val onFm1: () -> Unit, val onBack: () -> Unit)

/**
 * Folded, beside Tomo: the way to the FM-1's page, or back to Play from any other page, and one button for all that he
 * sets once: the key, the tempo and the rest of [SetupSheet]. [more] is what else the page needs at the very top.
 */
@Composable
fun TopRow(ui: TomoUi, key: Key, chords: ChordRow?, beat: State<Float>, actions: StatusActions, modifier: Modifier = Modifier, named: Boolean = true, more: @Composable RowScope.() -> Unit = {}) {
    val (name, below) = ui.link.inWords(narrow = true)
    Row((if (named) modifier.fillMaxWidth() else modifier).height(48.dp), Arrangement.spacedBy(4.dp), Alignment.CenterVertically) {
        if (named) {
            val here = ui.link is LinkState.Ready
            if (ui.page == Page.PLAY) SoftButton("", if (ui.link is LinkState.AskWhichFirmware) actions.onDevice else actions.onFm1, Modifier.size(48.dp), fill = if (here) Tomo.Mint else Tomo.Control, glyph = Glyph.FM, glyphSize = 22.dp, spoken = "$name. $below. Open the FM-1's page")
            else SoftButton("Play", actions.onBack, Modifier.width(84.dp).height(48.dp), glyph = Glyph.BACK, textSize = 16.sp, glyphSize = 14.dp, spoken = "Back to Play")
        }
        // The Sound page has the switch itself.
        if (ui.keysPlaySounds && !(named && ui.page == Page.SOUND)) KeysBadge(actions.onKeysOff, Modifier.width(48.dp), small = true)
        SetupButton(ui, key, chords, beat, actions.onSetup, if (named) Modifier.weight(1f) else Modifier.width(118.dp))
        more()
    }
}

@Composable
private fun SetupButton(ui: TomoUi, key: Key, chords: ChordRow?, beat: State<Float>, onClick: () -> Unit, modifier: Modifier) = Pressable(
    onClick, modifier.height(48.dp).buttonBack(LocalSizes.current.air),
    spoken = "Setup: ${key.spoken}, ${ui.bpm} beats a minute" + (if (ui.metronome) ", metronome on" else "") + chords?.let { ", chords ${it.spoken}" }.orEmpty(),
) {
    Column(Modifier.fitsHeight(5.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Line("${key.name}, ${ui.bpm}", 15.sp, 700, Modifier.padding(horizontal = 8.dp))
        if (chords == null) BeatDots(beat, Tomo.Gold, Modifier.size(46.dp, 11.dp), Tomo.Line)
        else ChordNames(chords, 0..3, Modifier.fillMaxWidth().padding(horizontal = 8.dp), 12.sp)
    }
}

private fun Modifier.buttonBack(air: Dp) = drawBehind { drawPath(lozenge(0f, air.toPx(), size.width, size.height - 2 * air.toPx()), Tomo.Control) }

/** The chords to follow, and which one it is now. When they are [long], in number and in name, there is room for this one and mostly the next. */
class ChordRow(val names: List<String>, val now: State<Int>, val spoken: String, val long: Boolean = false)

@Composable
fun ChordNames(row: ChordRow, which: IntRange, modifier: Modifier, size: TextUnit) = Row(modifier, verticalAlignment = Alignment.CenterVertically) {
    val now = row.now.value
    val shown = if (!row.long) which.toList() else {
        val at = now.coerceAtLeast(0)
        val next = (at + 1) % row.names.size
        when {
            which.first > 0 -> listOf(next)
            which.last < 3 || maxOf(row.names[at].length, row.names[next].length) > 6 -> listOf(at)
            else -> listOf(at, next)
        }
    }
    for (i in shown) Box(Modifier.weight(1f), Alignment.Center) { Line(row.names[i], size, if (i == now) 800 else 600, color = if (i == now) Tomo.Gold else Tomo.QuietText) }
}

/** Unfolded, beside the page: the key and the tempo, which are the whole jam's. */
@Composable
fun RailStatus(ui: TomoUi, key: Key, chords: ChordRow?, beat: State<Float>, actions: StatusActions) = Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
    if (ui.keysPlaySounds) KeysBadge(actions.onKeysOff, Modifier.width(84.dp), small = true) else KeyButton(key, actions.onKey, Modifier.width(88.dp))
    if (chords == null) SoftButton("Progression", actions.onChords, Modifier.width(92.dp).height(48.dp), textSize = 12.sp, spoken = "Progression: none")
    else Pressable(actions.onChords, Modifier.size(88.dp, 52.dp).drawBehind { drawPath(lozenge(0f, 0f, size.width, size.height), Tomo.Control) }, spoken = "Progression: ${chords.spoken}") {
        Column(Modifier.padding(horizontal = 12.dp)) {
            ChordNames(chords, 0..1, Modifier.fillMaxWidth(), 15.sp)
            ChordNames(chords, 2..3, Modifier.fillMaxWidth(), 15.sp)
        }
    }
    TempoButton(ui, beat, actions.onTempo)
}

@Composable
private fun KeyButton(key: Key, onClick: () -> Unit, modifier: Modifier) =
    SoftButton(key.name, onClick, modifier.height(48.dp), textSize = 15.sp, spoken = "Key: ${key.spoken}")

@Composable
private fun TempoButton(ui: TomoUi, beat: State<Float>, onClick: () -> Unit) =
    Pressable(onClick, spoken = "Tempo ${ui.bpm} beats a minute" + if (ui.metronome) ", metronome on" else "") {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Line("${ui.bpm}", 23.sp, 800)
            BeatDots(beat, Tomo.Gold, Modifier.size(60.dp, 17.dp), Tomo.Control)
        }
    }

/** Shows on every page that the FM-1's keys play his sounds now. One tap ends it. */
@Composable
private fun KeysBadge(onOff: () -> Unit, modifier: Modifier, small: Boolean = false) = SoftButton(
    if (small) "" else "Keys play your sound", onOff, modifier.height(48.dp),
    fill = Tomo.Mint, glyph = Glyph.KEYS, textSize = 15.sp, glyphSize = 19.dp, spoken = "The FM-1's keys play your sound. Stop that",
)
