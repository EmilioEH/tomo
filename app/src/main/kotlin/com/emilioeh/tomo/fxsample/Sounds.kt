package com.emilioeh.tomo.fxsample

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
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

/** Eight of his own sounds, and what can be done with the chosen one. Where it is too low for all of that, it scrolls. */
@Composable
fun Sounds(model: SoundModel, ui: SoundUi, fm1Ready: Boolean, strums: Boolean, keysPlaySounds: Boolean, actions: SoundActions, modifier: Modifier = Modifier) = BoxWithConstraints(modifier.fillMaxSize()) {
    val low = maxHeight < 560.dp && ui.sound != null
    Column(if (low) Modifier.verticalScroll(rememberScrollState()) else Modifier) { SoundsIn(if (low) Modifier.height(176.dp) else Modifier.weight(1f), model, ui, fm1Ready, strums, keysPlaySounds, actions) }
}

@Composable
private fun SoundsIn(high: Modifier, model: SoundModel, ui: SoundUi, fm1Ready: Boolean, strums: Boolean, keysPlaySounds: Boolean, actions: SoundActions) {
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
        Line("Your sounds", 23.sp, 800, Modifier.weight(1f).semantics { heading() })
        Line("New from", 15.sp, 600, Modifier.padding(end = 4.dp), Tomo.QuietText)
        FromButton(0, Glyph.MIC, "Mic", "Record from the mic", actions.onMic)
        FromButton(1, Glyph.PADS, "App", "Record from another app", actions.onApp)
        FromButton(2, Glyph.FILE, "File", "Take a sound from a file", actions.onFile)
    }
    Spacer(Modifier.height(10.dp))
    if (ui.keys && ui.sound != null) SoundKeys(model, ui, high.fillMaxWidth()) else SoundPads(ui, model, 4, 8, high.fillMaxWidth(), onEmpty = actions.onMic)
    val sound = ui.sound
    if (ui.keys && sound != null) TuneRow(sound, model::setInTune, Modifier.padding(top = 8.dp))
    Column(Modifier.padding(top = 6.dp), Arrangement.spacedBy(10.dp)) {
        if (sound == null) {
            EmptyWords()
        } else {
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                Pressable(actions.onRename, Modifier.weight(1f), spoken = "${sound.name}, ${sound.edits.seconds.inWords()}. Rename") {
                    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                        Line(sound.name, 19.sp, 800, Modifier.weight(1f, fill = false))
                        Line(sound.edits.seconds.inWords(), 14.sp, 500, color = Tomo.QuietText)
                    }
                }
                Choices(listOf(Choice("Pads", Glyph.PADS), Choice("Keys", Glyph.KEYS)), if (ui.keys) 1 else 0, { model.setKeys(it == 1) }, Modifier.width(170.dp), color = Tomo.Sounds, tall = 40.dp, textSize = 15.sp)
            }
            TrimWave(sound, model::trim, Modifier.fillMaxWidth().height(98.dp))
            Choices(listOf(Choice("Play once"), Choice("Repeat"), Choice("While held")), MODES.indexOf(sound.edits.mode), { model.setMode(MODES[it]) }, Modifier.fillMaxWidth())
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) {
                SoftButton("Backwards", { model.setBackwards(!sound.edits.reversed) }, Modifier.weight(1f).height(48.dp), on = sound.edits.reversed, textSize = 15.sp)
                SoftButton("Louder", { model.setLouder(!sound.edits.normalized) }, Modifier.weight(1f).height(48.dp), on = sound.edits.normalized, textSize = 15.sp)
                HoldButton("Hold to erase", model::erase, Modifier.weight(1.1f).height(48.dp), textSize = 14.sp)
            }
        }
        if (fm1Ready) KeysSwitch(strums, keysPlaySounds, sound != null, actions.onKeysPlaySounds)
    }
}

/** Under the keys: which note it is, and whether the keys go by that. */
@Composable
private fun TuneRow(sound: MySound, onTune: (Boolean) -> Unit, modifier: Modifier) {
    val note = sound.note
    if (note == null) return Line("No clear note in it, so the keys play it as recorded.", 14.sp, 500, modifier.padding(start = 4.dp), Tomo.QuietText)
    Pressable({ onTune(!sound.inTune) }, modifier.fillMaxWidth().height(48.dp), spoken = "Keys in tune. This sound is ${noteWord(note)}", state = if (sound.inTune) "On" else "Off") {
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Line("This sound is ${noteWord(note)}", 17.sp, 700, Modifier.weight(1f))
            Line("Keys in tune", 15.sp, 600, color = Tomo.QuietText)
            Switch(sound.inTune, Modifier.size(54.dp, 30.dp))
        }
    }
}

private val MODES = listOf(SampleMode.ONE_SHOT, SampleMode.LOOP, SampleMode.GATE)
private fun Float.inWords() = String.format(Locale.US, "%.1f seconds", this)

@Composable
private fun EmptyWords() = Column(Modifier.padding(vertical = 14.dp), Arrangement.spacedBy(4.dp)) {
    Line("This one is empty", 19.sp, 800)
    Line("Tap its plus to record from the mic.", 15.sp, 500, color = Tomo.QuietText)
    Line("The first four are pads under your drums, too.", 15.sp, 500, color = Tomo.QuietText)
}

@Composable
private fun FromButton(i: Int, glyph: Glyph, word: String, spoken: String, onClick: () -> Unit) {
    val grain = LocalGrain.current
    val fill = if (i == 0) Tomo.Sounds else Tomo.Control
    val ink = if (i == 0) Tomo.Ink else Tomo.Text
    Pressable(onClick, Modifier.size(56.dp, 60.dp), spoken = spoken) {
        Spacer(
            Modifier.matchParentSize().drawWithCache {
                val shape = pebble(if (i % 2 == 0) Side.LEFT else Side.RIGHT, i * 3f + 1, size.width / 2, size.height / 2, size.width, size.height)
                onDrawBehind { print(shape, fill, grain.takeIf { i == 0 }) }
            },
        )
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
            GlyphIcon(glyph, 19.dp, ink, fill)
            Line(word, 13.sp, 700, color = ink)
        }
    }
}

/** [count] of his sounds, starting at [first]. An empty one can be tapped to fill it. */
@Composable
fun SoundPads(
    ui: SoundUi,
    model: SoundModel,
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
        model.choose(slot)
        if (ui.sounds[slot] == null) onEmpty() else model.down(finger, slot)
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
                onUp = { finger -> if (on.remove(finger) != null) model.up(finger) },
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
                            onClick { touch(pretendFinger(slot), slot); model.up(pretendFinger(slot)); true }
                        },
                    )
                }
            }
        }
    }
}

/** The chosen sound over piano keys, from the G below to the B above. The dot is on C. */
@Composable
private fun SoundKeys(model: SoundModel, ui: SoundUi, modifier: Modifier) {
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
                        model.down(finger, slot, note)
                    }
                },
                onUp = { finger -> if (on.remove(finger) != null) model.up(finger) },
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
fun TrimWave(sound: MySound, onTrim: (Float, Float) -> Unit, modifier: Modifier = Modifier) {
    val edits = sound.edits
    val frames = edits.sound.frames.toFloat()
    val a = edits.start / frames
    val b = edits.end / frames
    val held = remember { mutableMapOf<Long, Boolean>() } // finger to: is it the start
    val wave = remember(edits.sound) { waveOf(edits.sound) }
    Spacer(
        modifier
            .fingers(
                onTouch = { finger, at, size ->
                    val r = size.height * .13f
                    val x = ((at.x - r) / (size.width - 2 * r)).coerceIn(0f, 1f)
                    val isStart = held.getOrPut(finger) { abs(x - a) < abs(x - b) || (a == b && x < a) }
                    if (isStart) onTrim(minOf(x, b), b) else onTrim(a, maxOf(x, a))
                },
                onUp = { held -= it },
            )
            .semantics {
                contentDescription = "Start and end of ${sound.name}"
                stateDescription = "From ${(edits.start / 48_000f).inWords()} to ${(edits.end / 48_000f).inWords()}"
            }
            .drawWithCache {
                val r = size.height * .13f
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

private fun waveOf(sound: Sound): FloatArray {
    val wave = sound.wave(52)
    val most = wave.max().coerceAtLeast(.01f)
    return FloatArray(wave.size) { wave[it] / most }
}

@Composable
private fun KeysSwitch(strums: Boolean, on: Boolean, ready: Boolean, onSwitch: (Boolean) -> Unit) = Pressable(
    { if (ready || on) onSwitch(!on) },
    Modifier.fillMaxWidth().heightIn(min = 68.dp),
    spoken = if (strums) "Strum it on the FM-1" else "Play it on the FM-1's keys",
    state = if (on) "On" else "Off",
) {
    Spacer(Modifier.matchParentSize().drawWithCache { val shape = lozenge(0f, 0f, size.width, size.height); onDrawBehind { drawPath(shape, Tomo.Control) } })
    Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 8.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        GlyphIcon(Glyph.FM, 32.dp, if (on) Tomo.Mint else Tomo.QuietText, Tomo.Control)
        Column(Modifier.weight(1f)) {
            Line(if (strums) "Strum it on the FM-1" else "Play it on the FM-1's keys", 17.sp, 700)
            Line(if (strums) "The white keys play this sound" else "The FM-1 still sounds too. Turn it down there.", 14.sp, 500, color = Tomo.QuietText)
        }
        Switch(on, Modifier.size(54.dp, 30.dp))
    }
}
