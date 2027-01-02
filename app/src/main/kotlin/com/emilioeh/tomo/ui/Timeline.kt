package com.emilioeh.tomo.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.emilioeh.tomo.audio.tape.LoopState
import com.emilioeh.tomo.groove.shown
import com.emilioeh.tomo.play.name
import com.emilioeh.tomo.tape.TapePage
import com.emilioeh.tomo.tape.beatsIn
import com.emilioeh.tomo.tape.dragsTape
import com.emilioeh.tomo.ui.parts.Pressable
import com.emilioeh.tomo.ui.theme.Line
import com.emilioeh.tomo.ui.theme.Tomo
import com.emilioeh.tomo.ui.theme.bar
import com.emilioeh.tomo.ui.theme.drawWord
import com.emilioeh.tomo.ui.theme.fitsHeight
import com.emilioeh.tomo.ui.theme.lozenge
import com.emilioeh.tomo.ui.theme.mix
import com.emilioeh.tomo.ui.theme.oneLine
import com.emilioeh.tomo.ui.theme.words

/** What goes on, in a few words. */
fun TapePage.inWords(countingIn: Boolean, moving: Boolean = false): String {
    val now = tape.now
    val loop = now.loops[part.ordinal]
    return when {
        loop.state == LoopState.NO_ROOM -> "No room. Erase a loop first."
        groove.waiting || loop.state == LoopState.WAITING && loop.firstSeconds != null -> "Play when you're ready"
        recording && countingIn || loop.state == LoopState.WAITING -> "Get ready: $name"
        loop.overdub -> "Adding to $name"
        recording -> "Recording $name"
        moving -> "Keeping slider moves"
        else -> ""
    }
}

/** How many beats lie across it: the whole song, or more when a track of it is longer. It stays the same whichever track is picked. */
private val TapePage.across: Int get() = maxOf(tape.now.loopBars, groove.tracks.maxOfOrNull { if (has(it)) maxOf(tape.now.loops[it.ordinal].bars, groove.shown(it).bars) else 0 } ?: 0) * 4

fun timelineHigh(wide: Boolean) = if (wide) 40.dp else 34.dp

/**
 * Where the music is, over the full width and the same on every page: a line that fills from the first bar to the last, with a mark
 * and a number for each bar. He drags it like tape. While he records a performance, its end ends that.
 */
@Composable
fun Timeline(page: TapePage, wide: Boolean, modifier: Modifier = Modifier, /** Live has its own way to end a recording. */ ends: Boolean = true) {
    val performing = page.model.performances.state.collectAsState().value.running.takeIf { ends }
    val moving = page.model.sound.moves.state.collectAsState().value.recording
    val countingIn by remember(page) { derivedStateOf { page.tape.now.playing && page.time.beats.doubleValue < page.tape.now.zeroBeat } }
    val said = page.inWords(countingIn, moving)
    Row(modifier.fillMaxWidth().height(timelineHigh(wide)), Arrangement.spacedBy(5.dp), Alignment.CenterVertically) {
        Box(Modifier.weight(1f).fillMaxHeight(), Alignment.Center) {
            Progress(page, Modifier.fillMaxSize().dragsTape(page, page.across))
            Box(Modifier.semantics { liveRegion = LiveRegionMode.Polite }) {
                if (said.isNotEmpty()) Box(Modifier.height(22.dp).drawBehind { drawPath(lozenge(0f, 0f, size.width, size.height), if (page.recording || moving) Tomo.Record else Tomo.Gold) }.padding(horizontal = 12.dp), Alignment.Center) {
                    Line(said, 13.sp, 700, Modifier.fitsHeight(1.dp), Tomo.Ink)
                }
            }
        }
        if (performing != null) Pressable(page.model.performances::stop, Modifier.width(if (wide) 116.dp else 92.dp).fillMaxHeight(), spoken = "End the recording") {
            Spacer(Modifier.matchParentSize().drawBehind { drawRoundRect(Tomo.Record, cornerRadius = CornerRadius(13.dp.toPx())) })
            Line("End ${performing / 60}:${"%02d".format(performing % 60)}", 15.sp, 800, Modifier.padding(horizontal = 6.dp), Tomo.Ink)
        }
    }
}

@Composable
private fun Progress(page: TapePage, modifier: Modifier) {
    val tape = page.tape.now
    val beats = page.across
    val bars = beats / 4
    val measurer = rememberTextMeasurer()
    Spacer(modifier.semantics { contentDescription = "$bars ${if (bars == 1) "bar" else "bars"} long" }.drawWithCache {
        val each = size.width / bars
        val shape = Path().apply { addRoundRect(RoundRect(0f, 0f, size.width, size.height, CornerRadius(12.dp.toPx()))) }
        // With many bars only every second or fourth one has room for its number.
        val every = listOf(1, 2, 4, 8).first { each * it >= 22.dp.toPx() }
        val size14 = (minOf(14 * fontScale, 16f) / fontScale).sp
        val numbers = (0 until bars).map { if (it % every == 0) measurer.oneLine("${it + 1}", words(size14, 700, Tomo.QuietText), each * every) else null }
        val line = 1.5.dp.toPx()
        val back = mix(Tomo.Gold, Tomo.Bar, .55f)
        onDrawBehind {
            val since = tape.beatsIn(page.time.tape.doubleValue)
            val at = if (since == null || since < 0) -1f else (since.mod(beats.toDouble()) / beats * size.width).toFloat()
            drawPath(shape, Tomo.Bar)
            if (at >= 0) clipPath(shape) { drawRect(back, Offset.Zero, Size(at, size.height)) }
            for (i in 0 until bars) {
                if (i > 0) bar(mix(Tomo.QuietText, Tomo.Bar, .4f), i * each - line / 2, size.height * .2f, line, size.height * .6f, line / 2)
                numbers[i]?.let { drawWord(it, i * each + 8.dp.toPx() + it.size.width / 2f, size.height / 2, if (at >= i * each) Tomo.Text else Tomo.QuietText) }
            }
            if (at >= 0) bar(Tomo.Gold, (at - line).coerceIn(0f, size.width - 2 * line), 0f, 2 * line, size.height, line)
        }
    })
}
