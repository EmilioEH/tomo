package com.emilioeh.tomo.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.emilioeh.tomo.Catches
import com.emilioeh.tomo.play.Scale
import com.emilioeh.tomo.play.spoken
import com.emilioeh.tomo.tape.TapePage
import com.emilioeh.tomo.tape.dim
import com.emilioeh.tomo.ui.parts.PLAY_GROWS
import com.emilioeh.tomo.ui.parts.PLAY_LIGHTS
import com.emilioeh.tomo.ui.parts.Pressable
import com.emilioeh.tomo.ui.parts.SunOrMoon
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
import com.emilioeh.tomo.ui.theme.print
import com.emilioeh.tomo.ui.theme.words
import kotlin.math.ceil

/** What counts for the whole song, at the foot of every page: play, record, what the song is, and the mixer. */
@Composable
fun JamBar(page: TapePage, layout: Layout, modifier: Modifier = Modifier) {
    val model = page.model
    val moves by model.sound.moves.state.collectAsState()
    val catches = page.ui.catches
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
        if (wide) Spacer(Modifier.weight(1f))
        SongButton(page, if (wide) Modifier.size(236.dp, tall) else Modifier.weight(1f).height(tall))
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

/** What the song is, in one line. A tap opens it. */
@Composable
private fun SongButton(page: TapePage, modifier: Modifier) {
    val on = page.ui.setsSong
    val key = page.groove.key
    val bpm = page.ui.bpm
    Button({ if (on) page.model.closeOver() else page.model.openSong() }, if (on) "Close the song's setup" else "Set up the song: ${key.spoken}, $bpm beats a minute" + if (page.ui.metronome) ", metronome on" else "", modifier, on) {
        Row(Modifier.padding(horizontal = 4.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
            SunOrMoon(key.scale == Scale.MINOR, LocalSizes.current.glyph(34.dp), if (on) Tomo.Ink else Tomo.Gold)
            Column(Modifier.weight(1f, fill = false)) {
                Line("Song", 17.sp, 700, color = if (on) Tomo.Ink else Tomo.Text)
                Line("${key.name}, $bpm BPM", 13.sp, 600, color = if (on) Tomo.Ink else Tomo.QuietText)
            }
        }
    }
}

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
