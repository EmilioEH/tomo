package com.emilioeh.tomo.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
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
import com.emilioeh.tomo.contracts.OutputRoute
import com.emilioeh.tomo.ui.parts.BeatDots
import com.emilioeh.tomo.ui.parts.Closeness
import com.emilioeh.tomo.ui.parts.LinkLight
import com.emilioeh.tomo.ui.parts.Pressable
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

fun LinkState.closeness(): Closeness = when (this) {
    LinkState.Unplugged, is LinkState.Failed -> Closeness.APART
    is LinkState.Connecting, is LinkState.AskWhichFirmware -> Closeness.TOUCHING
    is LinkState.Ready -> Closeness.TOGETHER
}

private fun OutputRoute?.inWords(): Pair<String, String> = when (this) {
    null, OutputRoute.SPEAKER -> "Phone" to "speaker"
    OutputRoute.FM1_RETURN -> "FM-1" to "speaker"
    OutputRoute.BLUETOOTH -> "Bluetooth" to "speaker"
    OutputRoute.OTHER -> "Head-" to "phones"
}

class StatusActions(val onDevice: () -> Unit, val onTempo: () -> Unit, val onKidLock: () -> Unit)

/** Unfolded: name, where the sound comes out, tempo and beat. The link light and Kid Lock are in the rail. */
@Composable
fun WideStatusBar(ui: TomoUi, beat: State<Float>, actions: StatusActions, modifier: Modifier = Modifier) {
    val (name, below) = ui.link.inWords(narrow = false)
    Row(modifier.fillMaxWidth().height(76.dp), verticalAlignment = Alignment.CenterVertically) {
        Pressable(actions.onDevice, Modifier.weight(1f), spoken = "$name. $below") {
            TwoLines(name, below, 20.sp, 14.sp, Modifier.fillMaxWidth())
        }
        val (from, kind) = ui.route.inWords()
        Row(Modifier.padding(start = 10.dp, end = 34.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            GlyphIcon(Glyph.SOUND, 19.dp, Tomo.QuietText)
            TwoLines(from, kind, 14.sp, 14.sp)
        }
        TempoButton(ui, beat, actions.onTempo, big = true)
    }
}

/** Cover Screen: everything in one row. */
@Composable
fun NarrowStatusBar(ui: TomoUi, beat: State<Float>, actions: StatusActions, modifier: Modifier = Modifier) {
    val (name, below) = ui.link.inWords(narrow = true)
    Row(modifier.fillMaxWidth().height(64.dp), verticalAlignment = Alignment.CenterVertically) {
        Pressable(actions.onDevice, Modifier.weight(1f), spoken = "$name. $below") {
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                LinkLight(ui.link.closeness(), beat, Modifier.padding(start = 6.dp).size(60.dp, 54.dp))
                TwoLines(name, below, 17.sp, 13.sp, Modifier.weight(1f))
            }
        }
        TempoButton(ui, beat, actions.onTempo, big = false)
        Pressable(actions.onKidLock, Modifier.padding(start = 6.dp).width(66.dp), spoken = "Kid Lock") {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                GlyphIcon(Glyph.LOCK, 20.dp, Tomo.QuietText)
                Line("Kid Lock", 13.sp, 700, color = Tomo.QuietText)
            }
        }
    }
}

@Composable
private fun TempoButton(ui: TomoUi, beat: State<Float>, onClick: () -> Unit, big: Boolean) =
    Pressable(onClick, spoken = "Tempo ${ui.bpm} beats a minute" + if (ui.metronome) ", metronome on" else "") {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column {
                Line("${ui.bpm}", if (big) 30.sp else 26.sp, 800, Modifier.width(if (big) 96.dp else 50.dp))
                if (big) Line("beats a minute", 13.sp, 500, Modifier.width(96.dp), Tomo.QuietText)
            }
            Spacer(Modifier.width(if (big) 10.dp else 4.dp))
            BeatDots(beat, Tomo.hot(ui.fm1Ready), Modifier.size(if (big) 96.dp else 88.dp, if (big) 26.dp else 23.dp))
        }
    }

@Composable
private fun TwoLines(top: String, below: String, topSize: androidx.compose.ui.unit.TextUnit, belowSize: androidx.compose.ui.unit.TextUnit, modifier: Modifier = Modifier) =
    Column(modifier) {
        Line(top, topSize, 700)
        Line(below, belowSize, 500, color = Tomo.QuietText)
    }

/** Shown only when he would hear nothing. */
@Composable
fun SoundProblem(text: String, onTap: (() -> Unit)?, modifier: Modifier = Modifier) = Box(modifier) {
    Pressable(onTap ?: {}, Modifier.fillMaxWidth()) {
        Notice(text)
    }
}
