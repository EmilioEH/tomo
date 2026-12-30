package com.emilioeh.tomo.ui

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.emilioeh.tomo.audio.tape.EVERYTHING
import com.emilioeh.tomo.audio.tape.HIS_SOUNDS
import com.emilioeh.tomo.contracts.GroovePart
import com.emilioeh.tomo.groove.color
import com.emilioeh.tomo.groove.word
import com.emilioeh.tomo.tape.TapePage
import com.emilioeh.tomo.ui.parts.SoftButton
import com.emilioeh.tomo.ui.parts.TallSlider
import com.emilioeh.tomo.ui.theme.Glyph
import com.emilioeh.tomo.ui.theme.Line
import com.emilioeh.tomo.ui.theme.Tomo
import com.emilioeh.tomo.ui.theme.lozenge
import com.emilioeh.tomo.ui.theme.mix
import kotlin.math.abs

/** Everything that sounds, side by side. It lies over any page, and the bar under it stays. */
@Composable
fun Mixer(page: TapePage, wide: Boolean, modifier: Modifier = Modifier) {
    val model = page.model
    val now = page.tape.now
    val levels = page.ui.levels
    val only = now.only
    Column(
        modifier.fillMaxSize()
            .drawBehind { drawRoundRect(Tomo.Panel, cornerRadius = CornerRadius(34.dp.toPx())) }
            .pointerInput(Unit) { detectTapGestures { } } // the page under it is not there right now
            .padding(horizontal = 10.dp, vertical = 12.dp),
    ) {
        if (wide) MixerHead(page, Modifier.fillMaxWidth().padding(start = 36.dp))
        Row(Modifier.fillMaxWidth().weight(1f).padding(top = if (wide) 8.dp else 0.dp)) {
            for (part in GroovePart.entries) {
                val loop = now.loops[part.ordinal]
                Strip(
                    part.word, part.color, loop.volume, { model.setPartVolume(part, it) }, wide,
                    quiet = now.isQuiet(part.ordinal), muted = loop.muted, onMute = { page.parts.setMuted(part, !loop.muted) },
                    only = only == part.ordinal, onOnly = { model.setOnly(part.ordinal) }, fm1 = page.groove.isOnFm1(part), Modifier.weight(1f),
                )
            }
            Strip(
                if (wide) "Your sounds" else "Yours", Tomo.Sounds, levels.sounds, { model.setLevels(levels.copy(sounds = it)) }, wide,
                quiet = levels.soundsMuted || only !in setOf(EVERYTHING, HIS_SOUNDS, GroovePart.DRUMS.ordinal), muted = levels.soundsMuted, onMute = { model.setLevels(levels.copy(soundsMuted = !levels.soundsMuted)) },
                only = only == HIS_SOUNDS, onOnly = { model.setOnly(HIS_SOUNDS) }, fm1 = false, Modifier.weight(1f), spoken = "Your sounds",
            )
            Strip("All", Tomo.Gold, levels.whole, { model.setLevels(levels.copy(whole = it)) }, wide, false, false, null, false, null, false, Modifier.weight(1f), spoken = "The whole jam")
        }
    }
}

/** Folded, this stands beside Tomo like the head of any page. */
@Composable
fun MixerHead(page: TapePage, modifier: Modifier = Modifier) = Row(modifier.height(50.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
    val only = page.tape.now.only
    Line("Mixer", 25.sp, 800, Modifier.semantics { heading() })
    Line(if (only == EVERYTHING) "How loud each one is" else "Only ${nameOf(only)}", 15.sp, 500, Modifier.weight(1f), Tomo.QuietText)
    SoftButton("Done", { page.model.showMixer(false) }, Modifier.width(86.dp).height(48.dp), textSize = 16.sp)
}

private fun nameOf(what: Int) = GroovePart.entries.getOrNull(what)?.word ?: "your sounds"

@Composable
private fun Strip(
    name: String,
    color: Color,
    value: Float,
    onValue: (Float) -> Unit,
    wide: Boolean,
    quiet: Boolean,
    muted: Boolean,
    onMute: (() -> Unit)?,
    only: Boolean,
    onOnly: (() -> Unit)?,
    fm1: Boolean,
    modifier: Modifier,
    spoken: String = name,
) = Column(
    modifier.fillMaxHeight().padding(horizontal = 3.dp).drawBehind { if (onMute == null) drawRoundRect(mix(Tomo.Control, Tomo.Line, .3f), cornerRadius = CornerRadius(26.dp.toPx())) }.padding(vertical = 8.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
) {
    // The engine answers a moment later, so the slider shows the finger until then.
    var moving by remember { mutableStateOf<Float?>(null) }
    if (moving != null && abs(moving!! - value) < .004f) moving = null
    Box(Modifier.height(26.dp), Alignment.Center) {
        if (fm1) Line("FM-1", 13.sp, 800, Modifier.drawBehind { drawPath(lozenge(-9.dp.toPx(), -3.dp.toPx(), size.width + 18.dp.toPx(), size.height + 6.dp.toPx()), Tomo.Mint) }, Tomo.Ink)
    }
    TallSlider(moving ?: value, { moving = it; onValue(it) }, "Loudness of $spoken", Modifier.fillMaxWidth().widthIn(max = 72.dp).weight(1f), if (quiet) mix(color, Tomo.Panel, .62f) else color, if (wide) 46.dp else 38.dp)
    Line(name, if (wide) 18.sp else 16.sp, 800, Modifier.padding(vertical = 8.dp), if (quiet) Tomo.QuietText else Tomo.Text)
    if (onMute == null || onOnly == null) {
        Column(Modifier.height(102.dp), Arrangement.spacedBy(1.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
            Line("Whole", 14.sp, 600, color = Tomo.QuietText)
            Line("jam", 14.sp, 600, color = Tomo.QuietText)
        }
        return@Column
    }
    val fit = Modifier.widthIn(max = 112.dp).fillMaxWidth().height(48.dp)
    SoftButton(if (wide) (if (muted) "Muted" else "Mute") else "", onMute, fit, on = muted, glyph = if (muted) Glyph.MUTE else Glyph.SOUND, glyphSize = 18.dp, textSize = 15.sp, spoken = "Mute $spoken")
    Spacer(Modifier.height(6.dp))
    SoftButton(if (wide) "Only this" else "Only", onOnly, fit, on = only, fill = if (only) color else Tomo.Control, textSize = 15.sp, spoken = "Hear only $spoken")
}
