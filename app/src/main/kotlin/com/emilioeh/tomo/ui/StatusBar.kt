package com.emilioeh.tomo.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.emilioeh.tomo.TomoUi
import com.emilioeh.tomo.contracts.LinkState
import com.emilioeh.tomo.contracts.OutputRoute
import com.emilioeh.tomo.ui.parts.BeatDots
import com.emilioeh.tomo.play.Key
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

class StatusActions(val onDevice: () -> Unit, val onTempo: () -> Unit, val onKey: () -> Unit, val onKidLock: () -> Unit, val onKeysOff: () -> Unit)

/** Folded, beside Tomo: what is plugged in, the key, the tempo and Kid Lock. */
@Composable
fun TopRow(ui: TomoUi, key: Key, beat: State<Float>, actions: StatusActions, modifier: Modifier = Modifier, named: Boolean = true) {
    val (name, below) = ui.link.inWords(narrow = true)
    Row((if (named) modifier.fillMaxWidth() else modifier).height(50.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
        if (named) Pressable(actions.onDevice, Modifier.weight(1f), spoken = "$name. $below") {
            // A long name takes two short lines.
            val lines = if (name.length > 8 && ' ' in name) listOf(name.substringBeforeLast(' '), name.substringAfterLast(' ')) else listOf(name)
            Column(Modifier.fillMaxWidth()) { lines.forEach { Line(it, 15.sp, 700) } }
        }
        if (ui.keysPlaySounds) KeysBadge(actions.onKeysOff, Modifier.width(88.dp), small = true) else KeyButton(key, actions.onKey, Modifier.width(88.dp))
        TempoButton(ui, beat, actions.onTempo, big = false)
        Pressable(actions.onKidLock, Modifier.width(62.dp), spoken = "Kid Lock") {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                GlyphIcon(Glyph.LOCK, 20.dp, Tomo.QuietText)
                Line("Kid Lock", 13.sp, 700, color = Tomo.QuietText)
            }
        }
    }
}

/** Unfolded, at the end of the bar: the key and the tempo, which are the whole jam's too. */
@Composable
fun BarStatus(ui: TomoUi, key: Key, beat: State<Float>, actions: StatusActions) {
    if (ui.keysPlaySounds) KeysBadge(actions.onKeysOff, Modifier.width(112.dp), small = true) else KeyButton(key, actions.onKey, Modifier.width(112.dp), glyph = true)
    TempoButton(ui, beat, actions.onTempo, big = true)
}

@Composable
private fun KeyButton(key: Key, onClick: () -> Unit, modifier: Modifier, glyph: Boolean = false) =
    SoftButton(key.name, onClick, modifier.height(48.dp), glyph = Glyph.NOTE.takeIf { glyph }, textSize = 15.sp, glyphSize = 16.dp, spoken = "Key: ${key.spoken}")

@Composable
private fun TempoButton(ui: TomoUi, beat: State<Float>, onClick: () -> Unit, big: Boolean) =
    Pressable(onClick, spoken = "Tempo ${ui.bpm} beats a minute" + if (ui.metronome) ", metronome on" else "") {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column {
                Line("${ui.bpm}", if (big) 28.sp else 24.sp, 800, Modifier.width(if (big) 54.dp else 44.dp))
                if (big) Line("a minute", 13.sp, 500, Modifier.width(54.dp), Tomo.QuietText)
            }
            BeatDots(beat, Tomo.Gold, Modifier.size(if (big) 84.dp else 76.dp, if (big) 25.dp else 22.dp), if (big) Tomo.Line else Tomo.Control)
        }
    }

/** Shows on every page that the FM-1's keys play his sounds now. One tap ends it. */
@Composable
private fun KeysBadge(onOff: () -> Unit, modifier: Modifier, small: Boolean = false) = SoftButton(
    if (small) "" else "Keys play your sound", onOff, modifier.height(48.dp),
    fill = Tomo.Mint, glyph = Glyph.KEYS, textSize = 15.sp, glyphSize = 19.dp, spoken = "The FM-1's keys play your sound. Stop that",
)
