package com.emilioeh.tomo.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.emilioeh.tomo.audio.groove.KitPad
import com.emilioeh.tomo.contracts.DrumVoice
import com.emilioeh.tomo.fxsample.MySound
import com.emilioeh.tomo.groove.DrumOf
import com.emilioeh.tomo.groove.KitUi
import com.emilioeh.tomo.tape.TapePage
import com.emilioeh.tomo.tape.dim
import com.emilioeh.tomo.Sheet
import com.emilioeh.tomo.ui.parts.ButtonRow
import com.emilioeh.tomo.groove.drumsFor
import com.emilioeh.tomo.ui.parts.Choice
import com.emilioeh.tomo.ui.parts.Choices
import com.emilioeh.tomo.ui.parts.Pressable
import com.emilioeh.tomo.ui.parts.SoftButton
import com.emilioeh.tomo.ui.parts.StringSlider
import com.emilioeh.tomo.ui.theme.Line
import com.emilioeh.tomo.ui.theme.LocalGrain
import com.emilioeh.tomo.ui.theme.LocalSizes
import com.emilioeh.tomo.ui.theme.Side
import com.emilioeh.tomo.ui.theme.Tomo
import com.emilioeh.tomo.ui.theme.fitsHeight
import com.emilioeh.tomo.ui.theme.pebble
import com.emilioeh.tomo.ui.theme.print

/** What is said on the four buttons: what lies there now. */
private fun KitPad.word(own: String?): String = title ?: own ?: "Your sound"

/**
 * His own kit, drum by drum. On top the four drums, below them everything that can take the place of the one he picked: that drum of
 * every kit and his own sounds. A tap puts it in, and he hears it with the song.
 */
@Composable
fun KitPanel(page: TapePage, ui: KitUi, sounds: List<MySound?>, modifier: Modifier = Modifier) = Column(modifier, Arrangement.spacedBy(8.dp)) {
    val model = page.model.kit
    val color = page.color
    val part = page.part
    val now = page.groove.of(part)
    val drum = ui.drum
    val pads = remember(now.own, now.sound) { page.model.groove.kitOf(now)?.pads ?: DrumVoice.entries.map { KitPad(now.sound, it) } }
    val names = DrumVoice.entries.map { voice -> pads[voice.ordinal].word(now.own?.pads?.firstOrNull { it.drum == voice }?.sample?.name) }
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        Line(if (now.isHisKit) now.soundName else "Start with ${now.sound.title}", 20.sp, 800, Modifier.weight(1f).padding(start = 4.dp), color)
        SoftButton("All kits", model::close, Modifier.width(88.dp).height(48.dp), textSize = 15.sp, spoken = "Back to all kits")
    }
    Choices(names.map { Choice(it, spoken = "Change $it") }, drum.ordinal, { model.choose(DrumVoice.entries[it]) }, Modifier.fillMaxWidth(), color = color)
    val pad = pads[drum.ordinal]
    val word = names[drum.ordinal]
    val all = drumsFor(drum)
    val his = sounds.withIndex().filter { it.value != null }
    val state = rememberLazyGridState()
    // Two sounds of his can be the same recording. Then it is the one with the name.
    val lies = his.filter { pad.isOf(it.value!!) }.let { same -> same.firstOrNull { it.value!!.name == word } ?: same.firstOrNull() }
    val here = all.indexOfFirst { pad.isOf(it) }.takeIf { it >= 0 } ?: (all.size + his.indexOf(lies).coerceAtLeast(0))
    BoxWithConstraints(Modifier.fillMaxWidth().weight(1f)) {
        val inRow = if (maxWidth > 600.dp) 5 else 3
        LaunchedEffect(drum) { state.scrollToItem((here / inRow * inRow - inRow).coerceAtLeast(0)) }
        LazyVerticalGrid(GridCells.Fixed(inRow), Modifier.fillMaxSize(), state) {
            items(all.size) { i ->
                val drumOf = all[i]
                Place(drumOf.kit.title, drumOf.word.takeIf { it != all[0].word }, i, pad.isOf(drumOf) || ui.opening == drumOf, color, "${drumOf.word} from ${drumOf.kit.title}") { model.pick(drumOf) }
            }
            items(his.size) { i ->
                val (slot, sound) = his[i]
                Place(sound!!.name, null, all.size + i, his[i] == lies, Tomo.Sounds, "Your sound ${sound.name}", his = true) { model.pick(slot) }
            }
        }
    }
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
        Line("Loudness", 15.sp, 600, Modifier.padding(start = 4.dp), Tomo.QuietText)
        StringSlider((ui.loudness[drum] ?: 1f) / 2, { model.setLoudness(drum, it * 2) }, "Loudness of $word", Modifier.weight(1f), color = color)
    }
    val worth = now.isHisKit && page.model.own.worthKeeping(part)
    ButtonRow(Modifier.fillMaxWidth()) {
        SoftButton("Start over", { model.startOver(page.model::plainDrums) }, Modifier.weight(1f).height(LocalSizes.current.tall(52.dp)).dim(!now.isHisKit), textSize = 15.sp, spoken = "All drums from ${now.sound.title} again")
        SoftButton(if (now.isHisKit && !worth) "Kept" else "Keep my kit", { if (worth) page.model.open(Sheet.KEEP_SOUND) }, Modifier.weight(1f).height(LocalSizes.current.tall(52.dp)).dim(!worth), fill = if (worth) Tomo.Gold else Tomo.Control, textSize = 15.sp, spoken = if (worth) "Keep my kit, for any song" else null)
    }
}

/** As it is now. Once he changes his sound, the one in the kit is another one. */
private fun KitPad.isOf(his: MySound) = sample?.let { it.sound.isLike(his.edits.sound) && it.start == his.edits.start && it.end == his.edits.end && it.reversed == his.edits.reversed && it.pitchCents == his.edits.pitchCents } == true

private fun KitPad.isOf(drum: DrumOf) = sample == null && kit == drum.kit && from == drum.from

/** One thing that can lie on the pad. [what] says it where it is not what the drum is mostly called. */
@Composable
private fun Place(name: String, what: String?, i: Int, on: Boolean, color: Color, spoken: String, his: Boolean = false, onPick: () -> Unit) {
    val grain = LocalGrain.current
    val filled = on
    Pressable(onPick, Modifier.fillMaxWidth().height(LocalSizes.current.tall(66.dp).coerceAtLeast(56.dp)).semantics { selected = on }, spoken = spoken) {
        Spacer(Modifier.matchParentSize().drawWithCache {
            val shape = pebble(if (i % 2 == 0) Side.LEFT else Side.RIGHT, i * 5f + 2, size.width / 2, size.height / 2, size.width - 10.dp.toPx(), size.height - 8.dp.toPx())
            val edge = Stroke(4.dp.toPx())
            onDrawBehind {
                if (on) drawPath(shape, Tomo.Text, style = edge)
                print(shape, if (filled) color else Tomo.Control, grain.takeIf { filled })
            }
        })
        Column(Modifier.fillMaxHeight().fitsHeight(6.dp).padding(horizontal = 12.dp), Arrangement.Center, Alignment.CenterHorizontally) {
            val ink = if (filled) Tomo.Ink else if (his) color else Tomo.Text
            Line(name, 16.sp, 800, color = ink)
            if (what != null) Line(what, 13.sp, 600, color = if (filled) Tomo.Ink else Tomo.QuietText)
        }
    }
}
