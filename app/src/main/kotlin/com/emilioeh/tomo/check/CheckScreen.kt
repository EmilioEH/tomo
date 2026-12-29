package com.emilioeh.tomo.check

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.emilioeh.tomo.PlayedSoFar
import com.emilioeh.tomo.contracts.OutputRoute
import com.emilioeh.tomo.data.audio.CaptureOwner
import com.emilioeh.tomo.data.audio.DelayCheck
import com.emilioeh.tomo.data.audio.LongRunCheck
import com.emilioeh.tomo.ui.parts.Pressable
import com.emilioeh.tomo.ui.theme.Glyph
import com.emilioeh.tomo.ui.theme.GlyphIcon
import com.emilioeh.tomo.ui.theme.Tomo
import kotlin.math.roundToInt

@Composable
fun CheckScreen(
    state: CheckState,
    onCheckPhone: () -> Unit,
    /** Null while the FM-1 cannot be checked. */
    onCheckFm1: (() -> Unit)?,
    onStop: () -> Unit,
    onShare: () -> Unit,
    onWindowSize: (widthDp: Int, heightDp: Int) -> Unit = { _, _ -> },
    onBack: (() -> Unit)? = null,
) = Surface(Modifier.fillMaxSize()) {
    BoxWithConstraints {
        val width = maxWidth.value.roundToInt()
        val height = maxHeight.value.roundToInt()
        LaunchedEffect(width, height) { onWindowSize(width, height) }

        Column(
            Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (onBack != null) {
                    Pressable(onBack, Modifier.offset(x = (-12).dp), spoken = "Back to playing") { GlyphIcon(Glyph.BACK, 22.dp, Tomo.Text, Tomo.Night) }
                }
                Text("Check my setup", Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineMedium)
            }
            state.played?.let { Played(it) }
            state.problem?.let { Text(it, color = MaterialTheme.colorScheme.primary) }
            if (onCheckFm1 == null) {
                PhoneCard(state, onCheckPhone, onStop)
            } else if (width >= UNFOLDED_DP) {
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    PhoneCard(state, onCheckPhone, onStop, Modifier.weight(1f))
                    Fm1Card(state, onCheckFm1, onStop, Modifier.weight(1f))
                }
            } else {
                PhoneCard(state, onCheckPhone, onStop)
                Fm1Card(state, onCheckFm1, onStop)
            }
            if (state.somethingToShare) {
                OutlinedButton(onShare, Modifier.fillMaxWidth().heightIn(min = 56.dp), enabled = state.step == CheckStep.READY) {
                    Text("Share results")
                }
                Quiet("Sends numbers and the FM-1's firmware name. Nothing about you.")
            }
        }
    }
}

@Composable
private fun Played(played: PlayedSoFar) {
    val minutes = played.seconds / 60
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Fact("Played since you opened Tomo", if (minutes == 1) "1 minute" else "$minutes minutes")
        Fact("Gaps in the sound", "${played.gaps}")
    }
}

@Composable
private fun PhoneCard(state: CheckState, onCheck: () -> Unit, onStop: () -> Unit, modifier: Modifier = Modifier) =
    CheckCard("Phone sound", modifier) {
        when (state.step) {
            CheckStep.CLICKS -> Busy("Listening to 20 clicks. Keep the room quiet and the volume up.", null, onStop)
            CheckStep.TONE -> Busy(
                "A quiet tone plays for 10 minutes. Fold and unfold your phone a few times, and listen: does it ever crackle or stop?",
                state.phone.longRun,
                onStop,
            )
            else -> {
                Quiet("Tomo clicks and listens for itself, then plays a quiet tone for 10 minutes. You can stop any time. No FM-1 needed.")
                Go("Check phone sound", onCheck, state.step == CheckStep.READY, ButtonDefaults.buttonColors())
            }
        }
        state.phone.speakerToMic?.let { Delay("From speaker to mic", it) }
        state.phone.longRun?.let { Run(it) }
    }

@Composable
private fun Fm1Card(state: CheckState, onCheck: () -> Unit, onStop: () -> Unit, modifier: Modifier = Modifier) =
    CheckCard("FM-1", modifier) {
        when (state.step) {
            CheckStep.FINDING_FM1 -> Busy("Asking the FM-1 who it is.", null, onStop)
            CheckStep.NOTES -> Busy("Playing 20 notes on the FM-1. Can you hear them?", null, onStop)
            CheckStep.LISTENING_TO_FM1 -> Busy(
                "A quiet tone plays for 10 minutes. It should come from the phone, not from the FM-1. You can stop after a minute.",
                state.fm1.longRun,
                onStop,
            )
            else -> {
                Quiet("Plug the FM-1 into your phone and switch it on. Tomo finds out which firmware it has and plays 20 test notes.")
                Go(
                    "Check FM-1",
                    onCheck,
                    state.step == CheckStep.READY,
                    ButtonDefaults.buttonColors(MaterialTheme.colorScheme.secondary, MaterialTheme.colorScheme.onSecondary),
                )
            }
        }
        if (state.fm1NotFound) {
            News("Tomo can't find an FM-1. Check that the cable is all the way in at both ends and the FM-1 is on. Some cables only charge, so try another one if you have it.")
        }
        state.midi?.let { midi ->
            Fact("Found", listOfNotNull(midi.usbName, midi.fullIdentity ?: midi.shortIdentity).joinToString(", "))
            if (midi.shortIdentity == null) News("It did not say which firmware it has. Unplug it, plug it in again and check once more.")
        }
        state.fm1.noteToFm1Sound?.let { Delay("From note to sound", it) }
        state.fm1.longRun?.let { Run(it) }
    }

@Composable
private fun CheckCard(title: String, modifier: Modifier, content: @Composable () -> Unit) = Card(
    modifier.fillMaxWidth(),
    colors = CardDefaults.cardColors(MaterialTheme.colorScheme.surfaceContainer, MaterialTheme.colorScheme.onSurface),
) {
    Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
        content()
    }
}

@Composable
private fun Go(label: String, onClick: () -> Unit, enabled: Boolean, colors: ButtonColors) =
    Button(onClick, Modifier.fillMaxWidth().heightIn(min = 56.dp), enabled = enabled, colors = colors) { Text(label) }

@Composable
private fun Busy(what: String, run: LongRunCheck?, onStop: () -> Unit) {
    News(what)
    if (run == null) {
        LinearProgressIndicator(Modifier.fillMaxWidth())
    } else {
        LinearProgressIndicator({ run.seconds.toFloat() / run.wantedSeconds }, Modifier.fillMaxWidth())
    }
    OutlinedButton(onStop, Modifier.fillMaxWidth().heightIn(min = 56.dp)) { Text("Stop and keep the results") }
}

@Composable
private fun Delay(label: String, delay: DelayCheck) {
    val measured = delay.measuredMs
    if (measured == null) News(delay.problem ?: "No result.") else Fact(label, "${measured.roundToInt()} ms")
}

@Composable
private fun Run(run: LongRunCheck) {
    Fact("Tone played", "${run.seconds.asClock()} of ${run.wantedSeconds.asClock()}")
    Fact("Gaps in the phone's sound", "${run.outputDropouts}")
    run.route?.let { Fact("The sound came from", it.inWords()) }
    run.mutedReason?.let { News(it) }
    run.inputDropouts?.let { Fact(if (run.listenedTo == CaptureOwner.USB_FM1) "Gaps in the FM-1's sound" else "Gaps in the mic's sound", "$it") }
    run.problem?.let { News(it) }
}

private fun OutputRoute.inWords() = when (this) {
    OutputRoute.SPEAKER -> "the phone"
    OutputRoute.FM1_RETURN -> "the FM-1"
    OutputRoute.BLUETOOTH -> "Bluetooth"
    OutputRoute.OTHER -> "another device"
}

@Composable
private fun Fact(label: String, value: String) = Row(
    Modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
    horizontalArrangement = Arrangement.spacedBy(16.dp),
) {
    Box(Modifier.weight(1f)) { Quiet(label) }
    Text(value, Modifier.weight(1f, fill = false), style = MaterialTheme.typography.bodyLarge)
}

/** Read out loud when it appears. */
@Composable
private fun News(text: String) = Text(text, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = MaterialTheme.typography.bodyLarge)

@Composable
private fun Quiet(text: String) =
    Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)

private const val UNFOLDED_DP = 600
