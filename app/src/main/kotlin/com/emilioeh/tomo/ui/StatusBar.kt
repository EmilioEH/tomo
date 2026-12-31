package com.emilioeh.tomo.ui

import androidx.compose.foundation.layout.padding
import androidx.compose.ui.draw.drawBehind
import com.emilioeh.tomo.ui.theme.lozenge
import androidx.compose.foundation.layout.Arrangement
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

class StatusActions(val onDevice: () -> Unit, val onTempo: () -> Unit, val onKey: () -> Unit, val onKidLock: () -> Unit, val onKeysOff: () -> Unit, val onSetup: () -> Unit, val onFm1: () -> Unit, val onBack: () -> Unit)

/**
 * Folded, beside Tomo. Left is the way to the FM-1's page, or back to Play from any other page. Right is one button for
 * all that he sets once: the key, the tempo and the rest of [SetupSheet].
 */
@Composable
fun TopRow(ui: TomoUi, key: Key, beat: State<Float>, actions: StatusActions, modifier: Modifier = Modifier, named: Boolean = true) {
    val (name, below) = ui.link.inWords(narrow = true)
    Row((if (named) modifier.fillMaxWidth() else modifier).height(50.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
        val half = if (named) Modifier.weight(1f) else Modifier.width(132.dp)
        if (named) {
            if (ui.page == Page.PLAY) SoftButton(name, if (ui.link is LinkState.AskWhichFirmware) actions.onDevice else actions.onFm1, half.height(48.dp), glyph = Glyph.FM, textSize = 14.sp, glyphSize = 19.dp, spoken = "$name. $below. Open the FM-1's page")
            else SoftButton("Play", actions.onBack, half.height(48.dp), glyph = Glyph.BACK, textSize = 16.sp, glyphSize = 16.dp, spoken = "Back to Play")
        }
        if (ui.keysPlaySounds) KeysBadge(actions.onKeysOff, Modifier.width(48.dp), small = true)
        SetupButton(ui, key, beat, actions.onSetup, half)
    }
}

@Composable
private fun SetupButton(ui: TomoUi, key: Key, beat: State<Float>, onClick: () -> Unit, modifier: Modifier) = Pressable(
    onClick, modifier.height(48.dp).drawBehind { drawPath(lozenge(0f, 0f, size.width, size.height), Tomo.Control) },
    spoken = "Setup: ${key.spoken}, ${ui.bpm} beats a minute" + if (ui.metronome) ", metronome on" else "",
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Line("${key.name}, ${ui.bpm}", 15.sp, 700, Modifier.padding(horizontal = 8.dp))
        BeatDots(beat, Tomo.Gold, Modifier.size(52.dp, 13.dp), Tomo.Line)
    }
}

/** Unfolded, beside the page: the key and the tempo, which are the whole jam's. */
@Composable
fun RailStatus(ui: TomoUi, key: Key, beat: State<Float>, actions: StatusActions) = Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
    if (ui.keysPlaySounds) KeysBadge(actions.onKeysOff, Modifier.width(84.dp), small = true) else KeyButton(key, actions.onKey, Modifier.width(88.dp))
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
