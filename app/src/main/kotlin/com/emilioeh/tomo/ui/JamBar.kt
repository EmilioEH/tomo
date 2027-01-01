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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.emilioeh.tomo.Catches
import com.emilioeh.tomo.Sheet
import com.emilioeh.tomo.play.Scale
import com.emilioeh.tomo.play.spoken
import com.emilioeh.tomo.tape.TapePage
import com.emilioeh.tomo.tape.dim
import com.emilioeh.tomo.ui.parts.BeatDots
import com.emilioeh.tomo.ui.parts.Pressable
import com.emilioeh.tomo.ui.parts.PLAY_GROWS
import com.emilioeh.tomo.ui.parts.PLAY_LIGHTS
import com.emilioeh.tomo.ui.parts.squeeze
import com.emilioeh.tomo.ui.parts.touchedAt
import com.emilioeh.tomo.ui.theme.Glyph
import com.emilioeh.tomo.ui.theme.GlyphIcon
import com.emilioeh.tomo.ui.theme.Line
import com.emilioeh.tomo.ui.theme.LocalGrain
import com.emilioeh.tomo.ui.theme.LocalLessMotion
import com.emilioeh.tomo.ui.theme.LocalSizes
import com.emilioeh.tomo.ui.theme.Side
import com.emilioeh.tomo.ui.theme.Tomo
import com.emilioeh.tomo.ui.theme.bar
import com.emilioeh.tomo.ui.theme.disc
import com.emilioeh.tomo.ui.theme.drawWord
import com.emilioeh.tomo.ui.theme.fitsHeight
import com.emilioeh.tomo.ui.theme.glyph
import com.emilioeh.tomo.ui.theme.lozenge
import com.emilioeh.tomo.ui.theme.mix
import com.emilioeh.tomo.ui.theme.oneLine
import com.emilioeh.tomo.ui.theme.pebble
import com.emilioeh.tomo.ui.theme.pick
import com.emilioeh.tomo.ui.theme.print
import com.emilioeh.tomo.ui.theme.words
import com.emilioeh.tomo.ui.words.LocalSay
import com.emilioeh.tomo.ui.words.peeks
import com.emilioeh.tomo.ui.words.rememberPeek
import kotlin.math.ceil

/** The chords to follow, and which one it is now. */
class ChordRow(val names: List<String>, val now: State<Int>, val spoken: String, /** Jazz: more of them, with longer names. */ val long: Boolean = false, /** What all of them together are called. */ val path: String = "", /** What each one feels like, where that is what he reads. */ val felt: List<String> = names)

/** What counts for the whole jam, at the foot of every page: play, record, key, progression, tempo and the mixer. */
@Composable
fun JamBar(page: TapePage, chords: ChordRow?, layout: Layout, modifier: Modifier = Modifier) {
    val model = page.model
    val moves by model.sound.moves.state.collectAsState()
    val catches = page.ui.catches(beside = layout == Layout.UNFOLDED)
    val less = LocalLessMotion.current
    val countingIn by remember(page) { derivedStateOf { page.tape.now.playing && page.time.beats.doubleValue < page.tape.now.zeroBeat } }
    val wide = layout == Layout.UNFOLDED
    Row(
        modifier.fillMaxWidth().height(if (wide) 64.dp else 54.dp).drawBehind { drawRoundRect(Tomo.Bar, cornerRadius = CornerRadius((if (wide) 28 else 22).dp.toPx())) }.padding(horizontal = if (wide) 8.dp else 4.dp),
        Arrangement.spacedBy(if (wide) 10.dp else 5.dp), Alignment.CenterVertically,
    ) {
        val tall = if (wide) 56.dp else 50.dp
        val each = Modifier.size(if (wide) 80.dp else 58.dp, tall)
        PlayButton(page, less, each)
        RecordButton(page, catches, moves.recording, countingIn, less, each)
        val key = page.groove.key
        val say = LocalSay.current
        val onKey = rememberPeek()
        Button({ model.open(Sheet.KEY) }, "Key: ${key.spoken}", Modifier.size(if (wide) 104.dp else 62.dp, tall).peeks(onKey)) {
            Line(onKey.say(say.mood(key.scale), key.rootName), 18.sp, 800)
            Line(onKey.say("in ${key.rootName}", if (key.scale == Scale.MINOR) "minor" else "major"), 13.sp, 600, color = Tomo.QuietText)
        }
        val onPath = rememberPeek()
        Button({ model.open(Sheet.CHORDS) }, "Progression: ${chords?.spoken ?: "none"}", Modifier.weight(1f).height(tall).peeks(onPath)) {
            if (chords == null) {
                Line(onPath.say("Path", "Progression"), 15.sp, 700)
                if (say.friendly && !onPath.open) Line("no chords yet", 13.sp, 600, color = Tomo.QuietText)
            }
            else if (!say.friendly || onPath.open || chords.long) Chords(chords, chords.names, wide)
            // Words need more room than letters. Where there is none, its name says enough, and the picks go along.
            else if (wide) Chords(chords, chords.felt, wide = true)
            else {
                Line(chords.path, 16.sp, 700)
                PathPicks(chords, Modifier.size(52.dp, 12.dp))
            }
        }
        val onTempo = rememberPeek()
        Button({ model.open(Sheet.TEMPO) }, "Tempo ${page.ui.bpm} beats a minute" + if (page.ui.metronome) ", metronome on" else "", Modifier.size(if (wide) 104.dp else 62.dp, tall).peeks(onTempo)) {
            Line(onTempo.say(say.tempo(page.ui.bpm), "${page.ui.bpm}"), 18.sp, 800)
            if (say.friendly && !onTempo.open) Line("${page.ui.bpm}", 13.sp, 600, color = Tomo.QuietText)
            else BeatDots(page.time.beat, Tomo.Gold, Modifier.size(if (wide) 56.dp else 44.dp, 12.dp), Tomo.Line)
        }
        val on = page.ui.mixer
        Button({ model.showMixer(!on) }, if (on) "Close the mixer" else "Open the mixer", Modifier.size(if (wide) 104.dp else 60.dp, tall), on) {
            val ink = if (on) Tomo.Ink else Tomo.Text
            GlyphIcon(Glyph.SLIDERS, if (wide) 21.dp else 17.dp, ink, if (on) Tomo.Chosen else Tomo.Control)
            Line("Mixer", 14.sp, 700, color = ink)
        }
    }
}

@Composable
private fun Button(onClick: () -> Unit, spoken: String, modifier: Modifier, on: Boolean = false, content: @Composable () -> Unit) {
    val air = LocalSizes.current.air
    Pressable(onClick, modifier.semantics { selected = on }.drawBehind { drawPath(lozenge(0f, air.toPx(), size.width, size.height - 2 * air.toPx()), if (on) Tomo.Chosen else mix(Tomo.Line, Tomo.Bar, .45f)) }, spoken) {
        Column(Modifier.fitsHeight(air + 2.dp).padding(horizontal = 6.dp), Arrangement.spacedBy(1.dp), Alignment.CenterHorizontally) { content() }
    }
}

/** The four that matter now, the one he hears in gold. Of more than four, or of long names where it is narrow, it shows this one and what comes next. */
@Composable
private fun Chords(row: ChordRow, names: List<String>, wide: Boolean) = Row(Modifier.fillMaxWidth().padding(horizontal = if (wide) 10.dp else 0.dp), verticalAlignment = Alignment.CenterVertically) {
    val now = row.now.value
    val many = if (row.long && !wide) 2 else 4
    val at = now.coerceAtLeast(0)
    val shown = if (row.long && !wide) listOf(at, (at + 1) % row.names.size).distinct() else (at / many * many until minOf(at / many * many + many, row.names.size)).toList()
    val size: TextUnit = if (wide) 19.sp else 16.sp
    for (i in shown) Box(Modifier.weight(1f), Alignment.Center) { Line(names[i], size, if (i == now) 800 else 600, color = if (i == now) Tomo.Gold else Tomo.Text) }
}

/** One small pick for each chord of the path, the one he hears in gold. */
@Composable
private fun PathPicks(row: ChordRow, modifier: Modifier) = Spacer(modifier.drawBehind {
    val each = size.width / row.names.size
    row.names.indices.forEach { i -> drawPath(pick(each * (i + .5f), size.height * .56f, size.height * if (i == row.now.value) .46f else .36f), if (i == row.now.value) Tomo.Gold else mix(Tomo.Line, Tomo.QuietText, .25f)) }
})

@Composable
internal fun PlayButton(page: TapePage, less: Boolean, modifier: Modifier) {
    val grain = LocalGrain.current
    val playing = page.tape.now.playing
    val can = page.canPlay || playing
    val fill = if (can) Tomo.Gold else Tomo.Line
    val air = LocalSizes.current.air
    Pressable(page.parts::playOrPause, modifier, spoken = if (playing) "Pause the song" else "Play the song", state = if (can) null else "Nothing to play yet") {
        Spacer(Modifier.matchParentSize().drawWithCache {
            val shape = pebble(Side.LEFT, 3f, size.width / 2, size.height / 2, size.width, size.height * .96f - 2 * air.toPx())
            onDrawBehind {
                val beat = if (playing) page.time.pulse.floatValue else 0f
                val s = if (less) 1f else 1 + PLAY_GROWS * beat
                scale(s, s) { print(shape, mix(fill, Color.White, PLAY_LIGHTS * beat), grain.takeIf { can }) }
            }
        })
        GlyphIcon(if (playing) Glyph.PAUSE else Glyph.PLAY, LocalSizes.current.glyph(26.dp), if (can) Tomo.Ink else Tomo.QuietText, fill)
    }
}

/** The only red thing in the app. It keeps what is on the screen, and its picture says what that is: a dot for notes, sliders for moves. */
@Composable
private fun RecordButton(page: TapePage, catches: Catches, moving: Boolean, countingIn: Boolean, less: Boolean, modifier: Modifier) {
    val grain = LocalGrain.current
    val measurer = rememberTextMeasurer()
    val takes = page.recording
    val on = takes || moving
    val sliders = catches == Catches.MOVES
    // In a song the letter would change under his fingers.
    val locked = page.groove.songOn && catches == Catches.NOTES
    val idle = !on && (locked || sliders && !page.canPlay && !page.tape.now.playing)
    val what = if (takes || !moving && !sliders) page.name else "slider moves"
    val air = LocalSizes.current.air
    // He aims with the touch, and the click comes a moment after it.
    val touched = remember { longArrayOf(0) }
    Pressable(
        { page.model.record(catches, touched[0].takeIf { it != 0L } ?: page.model.phone.nanos); touched[0] = 0 }, modifier.dim(idle).touchedAt { touched[0] = it },
        spoken = if (on) "Stop recording $what" else "Record $what", state = if (!idle) null else if (locked) "Off while the parts play in order" else "Nothing to go with yet",
    ) {
        Spacer(Modifier.matchParentSize().drawWithCache {
            val shape = pebble(Side.RIGHT, 5f, size.width / 2, size.height / 2, size.width, size.height * .96f - 2 * air.toPx())
            val count = (1..4).map { measurer.oneLine("$it", words((size.height * .5f / density / fontScale).sp, 900, Tomo.Ink), size.width) }
            val middle = Offset(size.width / 2, size.height / 2)
            val r = size.height * .15f
            onDrawBehind {
                val s = if (less || !on) 0f else squeeze(page.time.beat.floatValue)
                if (on) scale(1.13f + .05f * s, 1.11f + .05f * s) { drawPath(shape, mix(Tomo.Record, Tomo.Bar, .55f)) }
                print(shape, Tomo.Record, grain)
                val left = page.tape.now.zeroBeat - page.time.beats.doubleValue
                when {
                    takes && countingIn && left > 0 -> drawWord(count[ceil(left).toInt().coerceIn(1, 4) - 1], middle.x, middle.y)
                    on -> bar(Tomo.Ink, middle.x - r, middle.y - r, 2 * r, 2 * r, r * .45f)
                    sliders -> glyph(Glyph.SLIDERS, middle.x, middle.y, r * 3.1f, Tomo.Ink, Tomo.Record)
                    else -> disc(Tomo.Ink, middle.x, middle.y, r * 1.1f)
                }
            }
        })
    }
}
