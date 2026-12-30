package com.emilioeh.tomo.tape

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.emilioeh.tomo.audio.tape.RecordSource
import com.emilioeh.tomo.ui.parts.Pressable
import com.emilioeh.tomo.ui.theme.Line
import com.emilioeh.tomo.ui.theme.LocalGrain
import com.emilioeh.tomo.ui.theme.PairOutline
import com.emilioeh.tomo.ui.theme.Side
import com.emilioeh.tomo.ui.theme.Tomo
import com.emilioeh.tomo.ui.theme.iconOutline
import com.emilioeh.tomo.ui.theme.mix
import com.emilioeh.tomo.ui.theme.pebble
import com.emilioeh.tomo.ui.theme.print
import com.emilioeh.tomo.ui.theme.toPath
import com.emilioeh.tomo.ui.theme.toPaths

/** Nothing to do there right now. It can still be read. */
internal fun Modifier.dim(on: Boolean): Modifier = if (on) alpha(.45f) else this

/** Which sounds end up in a recording. */
@Composable
fun SourceRow(source: RecordSource, onSource: (RecordSource) -> Unit, behind: Color) = Row(Modifier.fillMaxWidth()) {
    listOf(Triple(RecordSource.FM1_AND_SAMPLER, "Both", Maker.BOTH), Triple(RecordSource.SAMPLER_ONLY, "Phone", Maker.PHONE), Triple(RecordSource.FM1_ONLY, "FM-1", Maker.FM1)).forEach { (which, word, maker) ->
        val on = which == source
        val grain = LocalGrain.current
        Pressable({ onSource(which) }, Modifier.weight(1f).height(96.dp).semantics { selected = on }, spoken = word) {
            Spacer(
                Modifier.matchParentSize().drawWithCache {
                    val back = pebble(Side.LEFT, 2f, size.width / 2, size.height / 2, minOf(size.width, 78.dp.toPx()), size.height)
                    val z = 58.dp.toPx()
                    val shift = if (maker == Maker.BOTH) 0f else if (maker == Maker.PHONE) 29 * z / 256 else -29 * z / 256
                    fun shape(side: Side) = iconOutline(side, Float.NaN).moved { x, y -> size.width / 2 + shift + (x - 128) * z / 256 to size.height * .38f + (y - 128) * z / 256 }
                    fun ink(color: Color) = if (on) color else mix(color, behind, .35f)
                    val pair = PairOutline(shape(Side.LEFT), shape(Side.RIGHT))
                    val both = if (maker == Maker.BOTH) pair.toPaths() else null
                    val one = if (maker == Maker.PHONE) pair.left.toPath() else pair.right.toPath()
                    onDrawBehind {
                        if (on) drawPath(back, Tomo.Control)
                        if (both != null) print(both, ink(Tomo.Coral), ink(Tomo.Mint), ink(Tomo.Gold), grain) else print(one, ink(if (maker == Maker.PHONE) Tomo.Coral else Tomo.Mint), grain)
                    }
                },
            )
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Spacer(Modifier.size(58.dp))
                Line(word, 15.sp, 700, color = if (on) Tomo.Text else Tomo.QuietText)
            }
        }
    }
}
