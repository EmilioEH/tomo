package com.emilioeh.tomo.fxsample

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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.emilioeh.tomo.audio.sampler.HOME_NOTE
import com.emilioeh.tomo.audio.sampler.SLOTS
import com.emilioeh.tomo.audio.sampler.SampleEdits
import com.emilioeh.tomo.audio.sampler.Sound
import com.emilioeh.tomo.audio.sampler.noteWord
import com.emilioeh.tomo.contracts.SampleMode
import com.emilioeh.tomo.ui.parts.Choice
import com.emilioeh.tomo.ui.parts.Choices
import com.emilioeh.tomo.ui.parts.HoldButton
import com.emilioeh.tomo.ui.parts.Pressable
import com.emilioeh.tomo.ui.parts.SoftButton
import com.emilioeh.tomo.ui.parts.Switch
import com.emilioeh.tomo.ui.parts.fingers
import com.emilioeh.tomo.ui.parts.pretendFinger
import com.emilioeh.tomo.ui.theme.Glyph
import com.emilioeh.tomo.ui.theme.GlyphIcon
import com.emilioeh.tomo.ui.theme.Line
import com.emilioeh.tomo.ui.theme.LocalGrain
import com.emilioeh.tomo.ui.theme.Side
import com.emilioeh.tomo.ui.theme.Tomo
import com.emilioeh.tomo.ui.theme.bar
import com.emilioeh.tomo.ui.theme.drawWord
import com.emilioeh.tomo.ui.theme.glyph
import com.emilioeh.tomo.ui.theme.lozenge
import com.emilioeh.tomo.ui.theme.mix
import com.emilioeh.tomo.ui.theme.oneLine
import com.emilioeh.tomo.ui.theme.pebble
import com.emilioeh.tomo.ui.theme.pick
import com.emilioeh.tomo.ui.theme.print
import com.emilioeh.tomo.ui.theme.words
import java.util.Locale
import kotlin.math.abs

/** What the Sound page cannot do by itself, because Android has to ask him something first. */
class SoundActions(val onMic: () -> Unit = {}, val onApp: () -> Unit = {}, val onFile: () -> Unit = {}, val onKeysPlaySounds: (Boolean) -> Unit = {}, val onRename: () -> Unit = {})

/** His sounds, or the chosen one over piano keys. Without room for [all] of them it is eight at a time. */
@Composable
fun SoundsToPlay(page: SoundPage, all: Boolean, modifier: Modifier) {
    if (page.ui.keys && page.ui.sound != null) SoundKeys(page, modifier.fillMaxWidth())
    else SoundPads(page.ui, page.model::choose, page::down, page::up, 4, if (all) SLOTS else 8, modifier.fillMaxWidth(), first = if (page.ui.secondEight && !all) 8 else 0, onEmpty = page.actions.onMic)
}

/** What the big area shows: pads, eight at a time or [all], or keys. */
@Composable
private fun PadsOrKeys(page: SoundPage, all: Boolean, modifier: Modifier) {
    val model = page.model
    if (all) return Choices(listOf(Choice("Pads"), Choice("Keys")), if (page.ui.keys) 1 else 0, { model.setKeys(it == 1) }, modifier.width(122.dp), color = Tomo.Sounds, tall = 48.dp, textSize = 15.sp)
    Choices(
        listOf(Choice("1-8", spoken = "Pads 1 to 8"), Choice("9-16", spoken = "Pads 9 to 16"), Choice("Keys")),
        if (page.ui.keys && page.ui.sound != null) 2 else if (page.ui.secondEight) 1 else 0,
        { if (it == 2) model.setKeys(true) else model.showEight(it == 1) }, modifier.width(186.dp), color = Tomo.Sounds, tall = 48.dp, textSize = 15.sp,
    )
}

/** What can be done with the chosen sound. */
@Composable
fun SoundEditor(page: SoundPage, modifier: Modifier, waveTall: Dp, allPads: Boolean) = Column(modifier, Arrangement.spacedBy(9.dp)) {
    val model = page.model
    val sound = page.ui.sound
    if (page.ui.filled.isNotEmpty()) Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        Line("${page.ui.filled.size} new pads from your recording", 15.sp, 600, Modifier.weight(1f).padding(start = 4.dp), Tomo.QuietText)
        SoftButton("Undo", model::undoSplit, Modifier.width(84.dp).height(48.dp), textSize = 15.sp, spoken = "Take the pieces off their pads again")
    }
    if (sound == null) {
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            EmptyWords(Modifier.weight(1f))
            if (!allPads) PadsOrKeys(page, false, Modifier)
        }
    } else {
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            Pressable(page.actions.onRename, Modifier.weight(1f), spoken = "${sound.name}, ${sound.edits.seconds.inWords()}. Rename") {
                Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                    Line(sound.name, 20.sp, 800, Modifier.weight(1f, fill = false), Tomo.Sounds)
                    Line(sound.edits.seconds.inWords(), 14.sp, 500, color = Tomo.QuietText)
                }
            }
            SoftButton("Split", model::startSplit, Modifier.width(66.dp).height(48.dp), textSize = 15.sp, spoken = "Split it over several pads")
            PadsOrKeys(page, allPads, Modifier)
        }
        TrimWave(sound, page.ui.chosen, model::trim, Modifier.fillMaxWidth().height(waveTall))
        Choices(listOf(Choice("Play once"), Choice("Repeat"), Choice("While held")), MODES.indexOf(sound.edits.mode), { model.setMode(MODES[it]) }, Modifier.fillMaxWidth())
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
            SoftButton("Backwards", { model.setBackwards(!sound.edits.reversed) }, Modifier.weight(1f).height(48.dp), on = sound.edits.reversed, textSize = 15.sp)
            // The keys play it at its own pitch, or as it was recorded.
            sound.note?.let { note -> SoftButton("In tune: ${noteWord(note)}", { model.setInTune(!sound.inTune) }, Modifier.weight(1.1f).height(48.dp), on = sound.inTune, textSize = 15.sp, spoken = "Keys in tune. This sound is ${noteWord(note)}") }
            SoftButton("Louder", { model.setLouder(!sound.edits.normalized) }, Modifier.weight(1f).height(48.dp), on = sound.edits.normalized, textSize = 15.sp)
            HoldButton("Hold to erase", model::erase, Modifier.weight(1.1f).height(48.dp), textSize = 14.sp)
        }
        if (page.ui.keys && sound.note == null) Line("No clear note in it, so the keys play it as recorded.", 14.sp, 500, Modifier.padding(start = 4.dp), Tomo.QuietText)
    }
    if (page.fm1Ready) KeysSwitch(page.strums, page.keysPlaySounds, sound != null, page.actions.onKeysPlaySounds)
}

private val MODES = listOf(SampleMode.ONE_SHOT, SampleMode.LOOP, SampleMode.GATE)
private fun Float.inWords() = String.format(Locale.US, "%.1f seconds", this)

@Composable
private fun EmptyWords(modifier: Modifier) = Column(modifier.padding(vertical = 8.dp), Arrangement.spacedBy(4.dp)) {
    Line("This one is empty", 19.sp, 800)
    Line("Tap its plus to record from the mic.", 15.sp, 500, color = Tomo.QuietText)
    Line("The first four are pads under your drums, too.", 15.sp, 500, color = Tomo.QuietText)
}

/** [count] of his sounds, starting at [first]. An empty one can be tapped to fill it. */
@Composable
fun SoundPads(
    ui: SoundUi,
    onChoose: (slot: Int) -> Unit,
    onDown: (finger: Long, slot: Int) -> Unit,
    onUp: (finger: Long) -> Unit,
    columns: Int,
    count: Int,
    modifier: Modifier = Modifier,
    first: Int = 0,
    onEmpty: () -> Unit,
    labelSize: TextUnit = 17.sp,
    gap: Dp = 12.dp,
    showChosen: Boolean = true,
) {
    val rows = (count + columns - 1) / columns
    val grain = LocalGrain.current
    val measurer = rememberTextMeasurer()
    val on = remember { mutableMapOf<Long, Int>() }
    val names = (0 until count).map { ui.sounds[first + it]?.name }
    fun touch(finger: Long, slot: Int) {
        onChoose(slot)
        if (ui.sounds[slot] == null) onEmpty() else onDown(finger, slot)
    }
    Box(
        modifier
            .fingers(
                onTouch = { finger, at, size ->
                    if (finger !in on) {
                        val i = (at.y / size.height * rows).toInt().coerceIn(0, rows - 1) * columns + (at.x / size.width * columns).toInt().coerceIn(0, columns - 1)
                        on[finger] = i
                        if (i < count) touch(finger, first + i)
                    }
                },
                onUp = { finger -> if (on.remove(finger) != null) onUp(finger) },
            )
            .drawWithCache {
                val cw = size.width / columns
                val ch = size.height / rows
                val w = cw - gap.toPx()
                val h = ch - gap.toPx()
                val shapes = names.indices.map { i -> pebble(if (i % 2 == 0) Side.LEFT else Side.RIGHT, (first + i) * 4f + 2, cw * (i % columns + .5f), ch * (i / columns + .5f), w, h) }
                val style = words(labelSize, 700, Tomo.Ink)
                val labels = names.map { name -> name?.let { measurer.oneLine(it, style, w * .84f) } }
                val dots = Stroke(2.1.dp.toPx(), cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(1f, 6.2.dp.toPx())))
                onDrawBehind {
                    names.indices.forEach { i ->
                        val slot = first + i
                        val middle = Offset(cw * (i % columns + .5f), ch * (i / columns + .5f))
                        val label = labels[i]
                        if (showChosen && slot == ui.chosen) scale(1 + 12.dp.toPx() / w, 1 + 12.dp.toPx() / h, middle) {
                            if (label != null) drawPath(shapes[i], Tomo.Text) else drawPath(shapes[i], Tomo.Control)
                        }
                        if (label == null) {
                            drawPath(shapes[i], mix(Tomo.QuietText, Tomo.Panel, .5f), style = dots)
                            glyph(Glyph.PLUS, middle.x, middle.y, 17.dp.toPx(), Tomo.QuietText, Tomo.Panel)
                        } else {
                            val down = slot in ui.pressed && !ui.keys
                            val s = if (down) 1.06f else 1f
                            scale(s, s, middle) { print(shapes[i], if (down) mix(Tomo.Sounds, Color.White, .16f) else Tomo.Sounds, grain) }
                            drawWord(label, middle.x, middle.y)
                        }
                    }
                }
            },
    ) {
        Column {
            for (row in 0 until rows) Row(Modifier.weight(1f)) {
                for (column in 0 until columns) {
                    val i = row * columns + column
                    if (i >= count) { Spacer(Modifier.weight(1f)); continue }
                    val slot = first + i
                    val name = names[i]
                    Box(
                        Modifier.weight(1f).fillMaxHeight().semantics {
                            role = Role.Button
                            contentDescription = name ?: "Empty sound ${slot + 1}, tap to record"
                            if (slot in ui.pressed) stateDescription = "Playing"
                            onClick { touch(pretendFinger(slot), slot); onUp(pretendFinger(slot)); true }
                        },
                    )
                }
            }
        }
    }
}

/** The chosen sound over piano keys, from the G below to the B above. The dot is on C. */
@Composable
private fun SoundKeys(page: SoundPage, modifier: Modifier) {
    val ui = page.ui
    val grain = LocalGrain.current
    val on = remember { mutableMapOf<Long, Int>() }
    val slot = ui.chosen
    Box(
        modifier
            .fingers(
                onTouch = { finger, at, size ->
                    val note = HOME_NOTE - 5 + noteAt(at.x / size.width, at.y / size.height)
                    if (on[finger] != note) {
                        on[finger] = note
                        page.down(finger, slot, note)
                    }
                },
                onUp = { finger -> if (on.remove(finger) != null) page.up(finger) },
            )
            .semantics { contentDescription = "Keys for ${ui.sound?.name}" }
            .drawWithCache {
                val each = size.width / WHITE.size
                val whites = WHITE.indices.map { i -> lozengeTall(each * i + 2.5.dp.toPx(), 0f, each - 5.dp.toPx(), size.height) }
                val blacks = BLACK.map { (after, _) -> lozengeTall(each * (after + 1) - each * .32f, 0f, each * .64f, size.height * .58f) }
                onDrawBehind {
                    WHITE.forEachIndexed { i, step ->
                        val note = HOME_NOTE - 5 + step
                        print(whites[i], if (note in ui.pressed) mix(Tomo.Sounds, Color.White, .22f) else Tomo.Sounds, grain)
                        if (note == HOME_NOTE) drawCircle(Tomo.Ink, 5.dp.toPx(), Offset(each * (i + .5f), size.height * .86f))
                    }
                    BLACK.forEachIndexed { i, (_, step) ->
                        drawPath(blacks[i], Tomo.Panel, style = Stroke(5.dp.toPx()))
                        print(blacks[i], if (HOME_NOTE - 5 + step in ui.pressed) mix(Tomo.Sounds, Tomo.Panel, .1f) else mix(Tomo.Sounds, Tomo.Panel, .55f), grain, much = .1f)
                    }
                }
            },
    )
}

/** G A B C D E F G A B. Steps count from the lowest key, and more keys would be too thin for a finger. */
private val WHITE = listOf(0, 2, 4, 5, 7, 9, 10, 12, 14, 16)

/** After which white key each black one lies, and its step. */
private val BLACK = listOf(0 to 1, 1 to 3, 3 to 6, 4 to 8, 6 to 11, 7 to 13, 8 to 15)

internal fun noteAt(x: Float, y: Float): Int {
    val at = x.coerceIn(0f, .9999f) * WHITE.size
    if (y < .58f) BLACK.firstOrNull { (after, _) -> abs(at - (after + 1)) < .32f }?.let { return it.second }
    return WHITE[at.toInt()]
}

private fun lozengeTall(x: Float, y: Float, w: Float, h: Float) = Path().apply {
    addRoundRect(RoundRect(x, y, x + w, y + h, CornerRadius(w * .46f, w * .46f)))
}

/** The sound as a picture, with a pick at each end to pull in what should be left out. */
@Composable
fun TrimWave(sound: MySound, slot: Int, onTrim: (Float, Float) -> Unit, modifier: Modifier = Modifier) {
    val edits = sound.edits
    // A short piece of a long recording fills the picture too, with a little of what is around it. It stays put under his finger.
    var seen by remember(edits.sound, slot) { mutableStateOf(edits.around()) }
    val first = seen.first
    val frames = (seen.last - seen.first).toFloat()
    val a = (edits.start - first) / frames
    val b = (edits.end - first) / frames
    fun trim(from: Float, to: Float) = (first + from * frames).let { start -> onTrim(start / edits.sound.frames, (first + to * frames) / edits.sound.frames) }
    val held = remember { mutableMapOf<Long, Boolean>() } // finger to: is it the start
    val now by rememberUpdatedState(edits)
    val wave = remember(edits.sound, seen) { waveOf(edits.sound, seen) }
    val density = LocalDensity.current.density
    Spacer(
        modifier
            .fingers(
                onTouch = { finger, at, size ->
                    val r = trimHandle(size.height.toFloat(), density)
                    val x = ((at.x - r) / (size.width - 2 * r)).coerceIn(0f, 1f)
                    val isStart = held.getOrPut(finger) { abs(x - a) < abs(x - b) || (a == b && x < a) }
                    if (isStart) trim(minOf(x, b), b) else trim(a, maxOf(x, a))
                },
                onUp = { held -= it; seen = now.around() },
            )
            .semantics {
                contentDescription = "Start and end of ${sound.name}"
                stateDescription = "From ${(edits.start / 48_000f).inWords()} to ${(edits.end / 48_000f).inWords()}"
            }
            .drawWithCache {
                val r = trimHandle(size.height, density)
                val long = size.width - 2 * r
                val tall = size.height - 2 * r - 6.dp.toPx()
                onDrawBehind {
                    val n = wave.size
                    val w = long / n * .6f
                    for (i in 0 until n) {
                        val k = i / (n - 1f)
                        val h = maxOf(w, tall * wave[i])
                        bar(if (k in a..b) Tomo.Sounds else mix(Tomo.Sounds, Tomo.Panel, .72f), r + k * (long - w), tall / 2 - h / 2, w, h, w / 2)
                    }
                    for (k in floatArrayOf(a, b)) {
                        val x = r + long * k
                        bar(Tomo.Text, x - 1.6.dp.toPx(), 0f, 3.2.dp.toPx(), tall + 6.dp.toPx(), 1.6.dp.toPx())
                        drawPath(pick(x, tall + 6.dp.toPx() + r, r), Tomo.Text)
                    }
                }
            },
    )
}

/** As big as a fingertip can see, however tall the picture is. */
private fun trimHandle(tall: Float, density: Float) = minOf(tall * .14f, 15 * density)

/** All of it, or for a small part of a long recording as much again on both sides. */
internal fun SampleEdits.around(): IntRange {
    val long = end - start
    return if (long * 3 >= sound.frames) 0..sound.frames else (start - long / 2).coerceAtLeast(0)..(end + long / 2).coerceAtMost(sound.frames)
}

private fun waveOf(sound: Sound, seen: IntRange): FloatArray {
    val wave = sound.wave(52, seen.first, seen.last)
    val most = wave.max().coerceAtLeast(.01f)
    return FloatArray(wave.size) { wave[it] / most }
}

@Composable
private fun KeysSwitch(strums: Boolean, on: Boolean, ready: Boolean, onSwitch: (Boolean) -> Unit) = Pressable(
    { if (ready || on) onSwitch(!on) },
    Modifier.fillMaxWidth().heightIn(min = 54.dp),
    spoken = if (strums) "Strum it on the FM-1" else "Play it on the FM-1's keys",
    state = if (on) "On" else "Off",
) {
    Spacer(Modifier.matchParentSize().drawWithCache { val shape = lozenge(0f, 0f, size.width, size.height); onDrawBehind { drawPath(shape, Tomo.Control) } })
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 5.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        GlyphIcon(Glyph.FM, 26.dp, if (on) Tomo.Mint else Tomo.QuietText, Tomo.Control)
        Column(Modifier.weight(1f)) {
            Line(if (strums) "Strum it on the FM-1" else "Play it on the FM-1's keys", 16.sp, 700)
            Line(if (strums) "The white keys play this sound" else "The FM-1 still sounds too. Turn it down there.", 14.sp, 500, color = Tomo.QuietText)
        }
        Switch(on, Modifier.size(54.dp, 30.dp))
    }
}
