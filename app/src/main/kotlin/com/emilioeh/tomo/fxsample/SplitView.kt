package com.emilioeh.tomo.fxsample

import com.emilioeh.tomo.ui.parts.touchedAt
import com.emilioeh.tomo.ui.theme.Glyph
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.emilioeh.tomo.ui.parts.Choice
import com.emilioeh.tomo.ui.parts.Choices
import com.emilioeh.tomo.ui.parts.SoftButton
import com.emilioeh.tomo.ui.parts.fingers
import com.emilioeh.tomo.ui.theme.Line
import com.emilioeh.tomo.ui.theme.Tomo
import com.emilioeh.tomo.ui.theme.bar
import com.emilioeh.tomo.ui.theme.drawWord
import com.emilioeh.tomo.ui.theme.mix
import com.emilioeh.tomo.ui.theme.oneLine
import com.emilioeh.tomo.ui.theme.pick
import com.emilioeh.tomo.ui.theme.words
import kotlin.math.abs

private val WAYS = listOf(0, 2, 4, 8)

/** One recording, cut into pieces that each get a pad. He hears every piece before anything lands anywhere. */
@Composable
fun SplitView(page: SoundPage, split: Split, modifier: Modifier = Modifier) = Column(modifier, Arrangement.spacedBy(9.dp)) {
    val model = page.model
    val count = split.cuts.size + 1
    Row(Modifier.fillMaxWidth().padding(start = 4.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        Line("Split ${split.name}", 20.sp, 800, Modifier.weight(1f).semantics { heading() }, Tomo.Sounds)
        SoftButton("Never mind", model::closeSplit, Modifier.width(118.dp).height(48.dp), textSize = 15.sp)
    }
    Choices(
        WAYS.map { if (it == 0) Choice("By sound", spoken = "One piece for each sound") else Choice("$it", spoken = "$it even pieces") } + Choice("Tap", spoken = "Tap the cuts while it plays"),
        if (split.tapping) WAYS.size else WAYS.indexOf(split.way), { if (it < WAYS.size) model.cutBy(WAYS[it]) else model.startTapping() }, Modifier.fillMaxWidth(), color = Tomo.Chosen,
    )
    SplitWave(split, model::hearPiece, model::moveCut, Modifier.weight(1f).heightIn(min = 120.dp).fillMaxWidth())
    if (split.tapping) {
        val touched = remember { longArrayOf(0) }
        SoftButton(
            if (split.tapFrom == null) "Tap to play it" else "Tap at each new sound", { model.tapCut(touched[0].takeIf { it != 0L } ?: page.jam.model.phone.nanos); touched[0] = 0 }, Modifier.fillMaxWidth().height(150.dp).touchedAt { touched[0] = it },
            fill = Tomo.Sounds, glyph = if (split.tapFrom == null) Glyph.PLAY else null, textSize = 22.sp,
        )
        Line(if (split.tapFrom == null) "Then tap again whenever something new begins." else "It stops by itself. You can still move every cut.", 15.sp, 500, Modifier.padding(start = 4.dp), Tomo.QuietText)
        return@Column
    }
    Line(
        when {
            count == 1 && split.way == 0 -> "Tomo hears one sound in it. Cut it yourself, or pick 2, 4 or 8."
            else -> "Tap a piece to hear it. Drag a line to move a cut."
        },
        15.sp, 500, Modifier.padding(start = 4.dp), Tomo.QuietText,
    )
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
        SoftButton("Cut it in two", { model.cutPiece(split.picked) }, Modifier.weight(1f).height(50.dp), textSize = 16.sp, spoken = "Cut piece ${split.letter(split.picked)} in two")
        SoftButton("Join with next", { model.joinPiece(split.picked) }, Modifier.weight(1f).height(50.dp), textSize = 16.sp, spoken = "Join piece ${split.letter(split.picked)} with the next one")
    }
    SoftButton(
        when {
            count == 1 -> "Nothing to split yet"
            split.sent < count -> "Put the first ${split.sent} on pads"
            else -> "Put $count pieces on empty pads"
        },
        model::sendPieces, Modifier.fillMaxWidth().height(58.dp), fill = if (count == 1) Tomo.Control else Tomo.Sounds, textSize = 18.sp,
    )
    Line(
        if (split.sent < count) "Only ${split.room} pads are empty. ${split.name} stays on its own pad." else "${split.name} stays on its pad, whole.",
        14.sp, 500, Modifier.padding(start = 4.dp), Tomo.QuietText,
    )
}

private fun Split.letter(piece: Int) = 'A' + piece

/** The recording with a line at every cut. A finger near a line drags it, and anywhere else it plays the piece. */
@Composable
private fun SplitWave(split: Split, onHear: (Int) -> Unit, onMove: (Int, Int) -> Unit, modifier: Modifier) {
    val now by rememberUpdatedState(split)
    val from = split.whole.start
    val long = split.whole.end - split.whole.start
    val wave = remember(split.whole) { split.whole.sound.wave(96, split.whole.start, split.whole.end).let { all -> val most = all.max().coerceAtLeast(.01f); FloatArray(all.size) { all[it] / most } } }
    val held = remember { mutableMapOf<Long, Int>() } // finger to the cut it drags, or -1
    val measurer = rememberTextMeasurer()
    Box(
        modifier
            .fingers(
                onTouch = { finger, at, size ->
                    val near = size.width * .05f
                    val frame = from + (at.x / size.width).coerceIn(0f, 1f) * long
                    val cut = held.getOrPut(finger) {
                        val closest = now.cuts.indices.minByOrNull { abs(now.cuts[it] - frame) }?.takeIf { abs(now.cuts[it] - frame) / long * size.width < near } ?: -1
                        // The lines can only be dragged by their lower end, so short pieces between them can still be tapped.
                        val low = at.y > size.height * .6f
                        if (closest < 0 || !low) onHear(now.cuts.count { it <= frame })
                        if (low) closest else -1
                    }
                    if (cut >= 0) onMove(cut, frame.toInt())
                },
                onUp = { held -= it },
            )
            .drawWithCache {
                val foot = 15.dp.toPx()
                val tall = size.height - 2 * foot - 4.dp.toPx()
                fun x(frame: Int) = (frame - from).toFloat() / long * size.width
                val edges = listOf(split.whole.start) + split.cuts + split.whole.end
                val gap = 1.5.dp.toPx()
                val names = List(edges.size - 1) { i -> measurer.oneLine("${split.letter(i)}", words(17.sp, 800, if (i == split.picked) Tomo.Text else Tomo.Sounds), 40.dp.toPx()) }
                onDrawBehind {
                    for (i in 0 until edges.size - 1) {
                        val a = x(edges[i]) + gap
                        val b = x(edges[i + 1]) - gap
                        val color = if (i == split.picked) mix(Tomo.Sounds, Tomo.Panel, .62f) else mix(Tomo.Sounds, Tomo.Panel, if (i % 2 == 0) .82f else .9f)
                        drawRoundRect(color, Offset(a, 0f), Size((b - a).coerceAtLeast(1f), tall), CornerRadius(minOf(14.dp.toPx(), (b - a) / 3)))
                    }
                    val each = size.width / wave.size
                    val low = 26.dp.toPx() // the letters are above the wave
                    for (i in wave.indices) {
                        val h = maxOf(each * .6f, (tall - low - 8.dp.toPx()) * wave[i])
                        val middle = each * (i + .5f)
                        val piece = split.cuts.count { x(it) <= middle }
                        bar(if (piece == split.picked) Tomo.Text else Tomo.Sounds, middle - each * .3f, low + (tall - low) / 2 - h / 2, each * .6f, h, each * .3f)
                    }
                    for (i in names.indices) {
                        val a = x(edges[i])
                        val b = x(edges[i + 1])
                        if (b - a > names[i].size.width + 4.dp.toPx()) drawWord(names[i], (a + b) / 2, 15.dp.toPx())
                    }
                    for (cut in split.cuts) {
                        bar(Tomo.Text, x(cut) - 1.4.dp.toPx(), 0f, 2.8.dp.toPx(), tall + 6.dp.toPx(), 1.4.dp.toPx())
                        drawPath(pick(x(cut), tall + 4.dp.toPx() + foot, foot), Tomo.Text)
                    }
                }
            },
    ) {
        Row(Modifier.matchParentSize()) {
            val edges = listOf(split.whole.start) + split.cuts + split.whole.end
            edges.zipWithNext().forEachIndexed { i, (a, b) ->
                Spacer(
                    Modifier.weight((b - a).toFloat().coerceAtLeast(1f)).fillMaxHeight().semantics {
                        role = Role.Button
                        selected = i == split.picked
                        contentDescription = "Piece ${split.letter(i)}, ${(b - a) / 4_800 / 10f} seconds"
                        onClick { onHear(i); true }
                    },
                )
            }
        }
    }
}
