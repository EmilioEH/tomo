package com.emilioeh.tomo.tape

import com.emilioeh.tomo.ui.theme.LocalSizes
import com.emilioeh.tomo.audio.tape.LoopState
import com.emilioeh.tomo.groove.shown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.emilioeh.tomo.TomoModel
import com.emilioeh.tomo.TomoUi
import com.emilioeh.tomo.audio.fx.FxKnob
import com.emilioeh.tomo.audio.tape.TapeSnapshot
import com.emilioeh.tomo.contracts.GroovePart
import com.emilioeh.tomo.fxsample.SoundUi
import com.emilioeh.tomo.groove.GrooveUi
import com.emilioeh.tomo.ui.parts.Choice
import com.emilioeh.tomo.ui.parts.Choices
import com.emilioeh.tomo.ui.parts.Pressable
import com.emilioeh.tomo.ui.parts.SongTime
import com.emilioeh.tomo.ui.parts.StringSlider
import com.emilioeh.tomo.ui.parts.fingers
import com.emilioeh.tomo.ui.theme.Glyph
import com.emilioeh.tomo.ui.theme.GlyphIcon
import com.emilioeh.tomo.ui.theme.Line
import com.emilioeh.tomo.ui.theme.LocalGrain
import com.emilioeh.tomo.ui.theme.Side
import com.emilioeh.tomo.ui.theme.Tomo
import com.emilioeh.tomo.ui.theme.bar
import com.emilioeh.tomo.ui.theme.lozenge
import com.emilioeh.tomo.ui.theme.pebble
import com.emilioeh.tomo.ui.theme.print

/** Everything the Groove page shows. */
class TapePage(val model: TomoModel, val ui: TomoUi, val tape: TapeUi, val groove: GrooveUi, val sound: SoundUi, val time: SongTime) {
    val loops get() = model.tape
    val parts get() = model.groove
    val part get() = GroovePart.entries[tape.chosen]
    /** Which of the first five the chosen one is like, and what it is called and drawn with. */
    val kind get() = groove.kind(part)
    val color get() = groove.color(part)
    val name get() = groove.name(part)
    private val loop get() = tape.loop

    /** What he plays is being kept right now. */
    val recording get() = groove.recording || tape.now.loops.any { it.state == LoopState.RECORDING || it.state == LoopState.WAITING }

    /** The chosen part holds a recording, which has no notes to change. */
    val holdsSound get() = loop.bars > 0

    /** A part has notes or a recording. */
    fun has(part: GroovePart) = tape.now.loops[part.ordinal].bars > 0 || groove.shown(part).hasNotes

    val canUndo get() = if (holdsSound || !groove.of(part).book.canUndo) loop.canUndo else true
    fun undo() = if (holdsSound || (!groove.of(part).book.canUndo && loop.canUndo)) loops.undo() else parts.undo()
    fun erase() = if (holdsSound) loops.erase() else parts.erase()

    /** There is something to play right now. */
    val canPlay get() = GroovePart.entries.any(::has)

    /** There is something to hear, save or share. */
    val hasMusic get() = tape.now.hasLoops || groove.hasAnyNotes
}

/** The loops slow down like a cassette under a thumb, for as long as he holds it. */
@Composable
fun TapeStopButton(page: TapePage, modifier: Modifier, small: Boolean = false) {
    val held = page.tape.now.braking
    val down = remember { booleanArrayOf(false) }
    val air = LocalSizes.current.air
    val grain = LocalGrain.current
    val fill = if (held) Tomo.Gold else Tomo.Control
    val ink = if (held) Tomo.Ink else Tomo.Text
    Box(
        modifier
            .fingers(
                onTouch = { _, _, _ -> if (!down[0]) { down[0] = true; page.loops.tapeStop(true) } },
                onUp = { down[0] = false; page.loops.tapeStop(false) },
            )
            .semantics(mergeDescendants = true) {
                role = Role.Button
                contentDescription = "Tape Stop. Hold to slow it down"
                stateDescription = if (held) "Slowing down" else "Off"
                onClick { page.loops.tapeStop(!held); true }
            }
            .drawWithCache {
                val shape = lozenge(0f, air.toPx(), size.width, size.height - 2 * air.toPx())
                onDrawBehind { print(shape, fill, grain.takeIf { held }) }
            },
        Alignment.Center,
    ) {
        Column(Modifier.padding(horizontal = if (small) 8.dp else 14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(horizontalArrangement = Arrangement.spacedBy(if (small) 5.dp else 9.dp), verticalAlignment = Alignment.CenterVertically) {
                GlyphIcon(Glyph.TAPE, if (small) 20.dp else 29.dp, ink, fill)
                Line("Tape Stop", if (small) 15.sp else 20.sp, 700, Modifier.weight(1f, fill = false), ink)
            }
            if (!small) Line("Hold to slow it down", 14.sp, 500, color = if (held) Tomo.Ink else Tomo.QuietText)
        }
    }
}

/** There is something going round that he can drag. */
val TapePage.canPull get() = tape.now.playing && canPlay && !recording

/**
 * Drags the music like tape: his finger moves it on, slows it down, stops it or runs it backwards. Letting go jumps back
 * in on the beat. [beats] is how much of the music lies across the whole width.
 */
fun Modifier.dragsTape(page: TapePage, beats: Int): Modifier = composed {
    // Which finger has it, where that came down, and whether it holds the tape.
    val finger = remember { longArrayOf(NOBODY) }
    val from = remember { floatArrayOf(0f) }
    fingers(
        onTouch = { one, at, size ->
            if (finger[0] == NOBODY && page.canPull) {
                finger[0] = one
                from[0] = at.x
                page.loops.pull(0.0)
            } else if (finger[0] == one) {
                page.loops.pull((at.x - from[0]) / size.width.coerceAtLeast(1) * beats.toDouble())
            }
        },
        onUp = { one ->
            if (finger[0] == one) {
                finger[0] = NOBODY
                page.loops.letGoOfTape()
            }
        },
    )
}

private const val NOBODY = Long.MIN_VALUE

/** One stripe for each bar, filling up as the music goes. */
@Composable
fun BarStrip(now: TapeSnapshot, time: SongTime, hot: Color, modifier: Modifier = Modifier, gap: Dp = 6.dp, empty: Color = Tomo.Control) {
    val grain = LocalGrain.current
    Spacer(
        modifier.semantics { contentDescription = "${now.loopBars} bars" }.drawBehind {
            val between = if (now.loopBars > 8) gap.toPx() / 2 else gap.toPx()
            val w = (size.width - between * (now.loopBars - 1)) / now.loopBars
            val r = size.height / 2
            val at = now.beatsIn(time.tape.doubleValue)?.let { if (it < 0) null else (it / 4).mod(now.loopBars.toDouble()) }
            for (i in 0 until now.loopBars) {
                val x = i * (w + between)
                bar(empty, x, 0f, w, size.height, r)
                val full = if (at == null) 0f else (at - i).toFloat().coerceIn(0f, 1f)
                if (full > 0) {
                    bar(hot, x, 0f, maxOf(size.height, w * full), size.height, r)
                    if (grain != null) drawRoundRect(grain, androidx.compose.ui.geometry.Offset(x, 0f), androidx.compose.ui.geometry.Size(maxOf(size.height, w * full), size.height), androidx.compose.ui.geometry.CornerRadius(r, r), alpha = .12f, blendMode = androidx.compose.ui.graphics.BlendMode.Overlay)
                }
            }
        },
    )
}
