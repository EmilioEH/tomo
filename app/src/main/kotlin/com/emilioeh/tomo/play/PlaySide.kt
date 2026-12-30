package com.emilioeh.tomo.play

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.emilioeh.tomo.contracts.GroovePart
import com.emilioeh.tomo.fxsample.SoundPads
import com.emilioeh.tomo.groove.PartPad
import com.emilioeh.tomo.tape.BarStrip
import com.emilioeh.tomo.tape.TapePage
import com.emilioeh.tomo.ui.parts.Choice
import com.emilioeh.tomo.ui.parts.Choices
import com.emilioeh.tomo.ui.theme.Line
import com.emilioeh.tomo.ui.theme.Tomo

/** What lies under the chords when there is no room beside them. */
enum class Under(val word: String) { STRINGS("Strings"), PARTS("Groove"), SOUNDS("Sounds"), DRUMS("Drums") }

/** Beside Play on the open screen: the four parts in small, and four things to tap below them. */
@Composable
fun PlaySide(page: PlayPage, tape: TapePage, onRecordSound: () -> Unit, modifier: Modifier = Modifier) = Column(modifier) {
    GrooveHeading(tape)
    SmallParts(tape, 2, Modifier.weight(332f).padding(top = 8.dp), Tomo.Panel)
    SideSounds(page, tape, onRecordSound, 2, Modifier.weight(236f).padding(top = 10.dp))
}

/** The same in a row, for an open screen held upright. */
@Composable
fun PlaySideRow(page: PlayPage, tape: TapePage, onRecordSound: () -> Unit, modifier: Modifier = Modifier) = Row(modifier, Arrangement.spacedBy(22.dp)) {
    Column(Modifier.weight(1.15f)) {
        GrooveHeading(tape)
        SmallParts(tape, 4, Modifier.weight(1f).padding(top = 8.dp), Tomo.Night)
    }
    SideSounds(page, tape, onRecordSound, 2, Modifier.weight(1f))
}

@Composable
private fun GrooveHeading(tape: TapePage) = Column {
    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), Arrangement.SpaceBetween, Alignment.Bottom) {
        Line("Groove", 23.sp, 800, Modifier.semantics { heading() })
        Line("${tape.tape.now.loopBars} bars", 15.sp, 600, color = Tomo.QuietText)
    }
    BarStrip(tape.tape.now, tape.time, tape.hot, Modifier.fillMaxWidth().padding(horizontal = 4.dp).padding(top = 8.dp).height(11.dp))
}

@Composable
fun SmallParts(tape: TapePage, columns: Int, modifier: Modifier, behind: Color) = Column(modifier) {
    GroovePart.entries.chunked(columns).forEach { row ->
        Row(Modifier.weight(1f)) {
            row.forEach { part -> PartPad(part, tape.groove, tape.tape, tape.ui.fm1Ready, tape.time, { tape.parts.tapSmall(part) }, null, Modifier.weight(1f).fillMaxSize(), behind = behind, wordSize = 14.sp) }
        }
    }
}

/** His own sounds, and the phone's drums while no FM-1 brings its own. */
@Composable
private fun SideSounds(page: PlayPage, tape: TapePage, onRecordSound: () -> Unit, columns: Int, modifier: Modifier) = Column(modifier) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val drums = !page.fm1
    val more = tape.sound.sounds.drop(4).any { it != null }
    if (drums || more) {
        val names = buildList { add("Sounds"); if (more) add("More"); if (drums) add("Drums") }
        val now = tab.coerceAtMost(names.lastIndex)
        Choices(names.map { Choice(it) }, now, { tab = it }, Modifier.fillMaxWidth(), color = if (names[now] == "Drums") Tomo.Violet else Tomo.Coral, tall = 38.dp, textSize = 14.sp)
        Spacer(Modifier.height(6.dp))
        if (names[now] == "Drums") DrumPads(page, columns, Modifier.weight(1f)) else MySounds(tape, onRecordSound, columns, if (names[now] == "More") 4 else 0, Modifier.weight(1f))
    } else {
        Line("Your sounds", 19.sp, 800, Modifier.padding(start = 4.dp, bottom = 6.dp).semantics { heading() })
        MySounds(tape, onRecordSound, columns, 0, Modifier.weight(1f))
    }
}

@Composable
private fun MySounds(tape: TapePage, onRecordSound: () -> Unit, columns: Int, first: Int, modifier: Modifier) =
    SoundPads(tape.sound, tape.model.sound, columns, 4, modifier.fillMaxWidth(), first, onRecordSound, 18.sp, 11.dp, showChosen = false)

/** Folded: one of them at a time, where the strings are. */
@Composable
fun UnderChords(page: PlayPage, tape: TapePage, under: Under, onRecordSound: () -> Unit, modifier: Modifier) = Box(modifier.fillMaxWidth()) {
    when (under) {
        Under.STRINGS -> Unit
        Under.PARTS -> Column {
            BarStrip(tape.tape.now, tape.time, tape.hot, Modifier.fillMaxWidth().padding(horizontal = 4.dp).height(11.dp))
            SmallParts(tape, 4, Modifier.weight(1f).padding(top = 6.dp), Tomo.Night)
        }
        Under.SOUNDS -> SoundPads(tape.sound, tape.model.sound, 4, 8, Modifier.fillMaxSize(), 0, onRecordSound, 17.sp, 10.dp, showChosen = false)
        Under.DRUMS -> DrumPads(page, 4, Modifier.fillMaxSize())
    }
}
