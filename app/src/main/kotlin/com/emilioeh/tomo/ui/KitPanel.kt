package com.emilioeh.tomo.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import com.emilioeh.tomo.audio.groove.PartSound
import com.emilioeh.tomo.contracts.DrumVoice
import com.emilioeh.tomo.fxsample.MySound
import com.emilioeh.tomo.groove.DrumOf
import com.emilioeh.tomo.groove.KitModel
import com.emilioeh.tomo.groove.KitUi
import com.emilioeh.tomo.groove.OwnKit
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
 * every kit and his own sounds. A tap puts it in, and he hears it with the song. [kit] is null as long as it is all of [base].
 */
@Composable
fun KitPanel(model: KitModel, ui: KitUi, kit: OwnKit?, base: PartSound, sounds: List<MySound?>, color: Color, onRename: () -> Unit, modifier: Modifier = Modifier) = Column(modifier, Arrangement.spacedBy(8.dp)) {
    val drum = ui.drum
    val pads = kit?.kit?.pads ?: DrumVoice.entries.map { KitPad(base, it) }
    val names = DrumVoice.entries.map { voice -> pads[voice.ordinal].word(kit?.own?.pads?.firstOrNull { it.drum == voice }?.sample?.name) }
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        if (kit != null) {
            NameToChange(kit.name, color, 20.sp, onRename, Modifier.weight(1f))
            SoftButton("Copy", model::copy, Modifier.width(66.dp).height(48.dp), textSize = 15.sp, spoken = "Make a copy of ${kit.name}")
        } else Line("From ${base.title}", 20.sp, 800, Modifier.weight(1f).padding(start = 4.dp), color)
        SoftButton("All kits", model::close, Modifier.width(88.dp).height(48.dp), textSize = 15.sp, spoken = "Back to all kits")
    }
    Choices(names.map { Choice(it, spoken = "Change $it") }, drum.ordinal, { model.choose(DrumVoice.entries[it]) }, Modifier.fillMaxWidth(), color = color)
    val now = pads[drum.ordinal]
    val word = names[drum.ordinal]
    val all = drumsFor(drum)
    val his = sounds.withIndex().filter { it.value != null }
    val state = rememberLazyGridState()
    LaunchedEffect(drum) { state.scrollToItem((all.indexOfFirst { now.isOf(it) } / PER_ROW * PER_ROW - PER_ROW).coerceAtLeast(0)) }
    LazyVerticalGrid(GridCells.Fixed(PER_ROW), Modifier.fillMaxWidth().weight(1f), state) {
        items(all.size) { i ->
            val drumOf = all[i]
            Place(drumOf.kit.title, drumOf.word.takeIf { it != all[0].word }, i, now.isOf(drumOf) || ui.opening == drumOf, color, "${drumOf.word} from ${drumOf.kit.title}") { model.pick(drumOf) }
        }
        items(his.size) { i ->
            val (slot, sound) = his[i]
            val lies = now.sample?.let { it.sound === sound!!.edits.sound && it.start == sound.edits.start && it.end == sound.edits.end } == true
            Place(sound!!.name, null, all.size + i, lies, Tomo.Sounds, "Your sound ${sound.name}", his = true) { model.pick(slot) }
        }
    }
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
        Line("Loudness", 15.sp, 600, Modifier.padding(start = 4.dp), Tomo.QuietText)
        StringSlider((ui.loudness[drum] ?: 1f) / 2, { model.setLoudness(drum, it * 2) }, "Loudness of $word", Modifier.weight(1f), color = color)
    }
}

private const val PER_ROW = 3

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
