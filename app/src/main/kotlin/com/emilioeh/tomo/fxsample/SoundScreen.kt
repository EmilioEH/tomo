package com.emilioeh.tomo.fxsample

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.emilioeh.tomo.ui.Layout
import com.emilioeh.tomo.ui.Tip
import com.emilioeh.tomo.ui.parts.Choice
import com.emilioeh.tomo.ui.parts.Choices
import com.emilioeh.tomo.ui.parts.SoftButton
import com.emilioeh.tomo.ui.theme.Glyph
import com.emilioeh.tomo.ui.theme.LocalGrain
import com.emilioeh.tomo.ui.theme.Side
import com.emilioeh.tomo.ui.theme.Tomo
import com.emilioeh.tomo.ui.theme.bar
import com.emilioeh.tomo.ui.theme.drawWord
import com.emilioeh.tomo.ui.theme.mix
import com.emilioeh.tomo.ui.theme.oneLine
import com.emilioeh.tomo.ui.theme.pebble
import com.emilioeh.tomo.ui.theme.print
import com.emilioeh.tomo.ui.theme.words

class SoundPage(
    val model: SoundModel,
    val ui: SoundUi,
    val fm1Ready: Boolean,
    /** The FM-1's keys strum (FoMni-1) instead of playing one note each. */
    val strums: Boolean,
    val keysPlaySounds: Boolean,
    val actions: SoundActions,
    val onXy: () -> Unit,
    val onMore: () -> Unit,
)

/** Folded, or on its side: effects or sounds, one at a time. On the open screen the two lie next to each other. */
@Composable
fun SoundScreen(page: SoundPage, layout: Layout, modifier: Modifier = Modifier) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val tabs: @Composable (Modifier) -> Unit = { m -> Choices(listOf(Choice("Effects", Glyph.MIX), Choice("Your sounds", Glyph.PADS)), tab, { tab = it }, m, tall = 46.dp, textSize = 17.sp) }
    when (layout) {
        Layout.UNFOLDED -> EffectsPane(page, heading = true, modifier.padding(horizontal = 6.dp))
        Layout.COVER -> Column(modifier.fillMaxSize().padding(horizontal = 8.dp)) {
            tabs(Modifier.fillMaxWidth())
            if (tab == 0) EffectsPane(page, heading = false, Modifier.weight(1f).padding(top = 10.dp)) else SoundsPane(page, Modifier.weight(1f).padding(top = 10.dp))
        }
        Layout.COVER_SIDEWAYS -> Column(modifier.fillMaxSize().padding(horizontal = 8.dp).verticalScroll(rememberScrollState())) {
            tabs(Modifier.widthIn(max = 420.dp).fillMaxWidth())
            if (tab == 0) EffectsPane(page, heading = false, Modifier.height(600.dp).padding(top = 10.dp)) else SoundsPane(page, Modifier.height(640.dp).padding(top = 10.dp))
        }
    }
}

@Composable
private fun EffectsPane(page: SoundPage, heading: Boolean, modifier: Modifier) = Effects(page.model, page.ui, page.fm1Ready, page.onXy, page.onMore, heading, modifier)

/** Also the right half of the open screen. */
@Composable
fun SoundsPane(page: SoundPage, modifier: Modifier = Modifier) = Column(modifier) {
    page.ui.message?.let { Said(it) { page.model.say(null) } }
    if (page.ui.opening) Said("Opening your file") {}
    Sounds(page.model, page.ui, page.fm1Ready, page.strums, page.keysPlaySounds, page.actions)
}

@Composable
private fun Said(text: String, onTap: () -> Unit) = Tip(text, Modifier.padding(bottom = 10.dp), onClose = onTap)

/** Recording fills the whole page: one big shape and two buttons. */
@Composable
fun CatchingScreen(catching: Catching, onKeep: () -> Unit, onThrowAway: () -> Unit, modifier: Modifier = Modifier, bars: PaddingValues = PaddingValues(0.dp)) = Column(
    modifier.fillMaxSize().padding(bars).padding(16.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
) {
    val grain = LocalGrain.current
    val measurer = rememberTextMeasurer()
    val clock = "%d:%02d".format(catching.seconds.toInt() / 60, catching.seconds.toInt() % 60)
    Spacer(
        Modifier.weight(1f).fillMaxWidth().drawWithCache {
            val z = minOf(size.height / 370, size.width / 400)
            val cx = size.width / 2
            val cy = size.height / 2
            val shapes = (3 downTo 0).map { i -> pebble(Side.LEFT, 7f + i, cx, cy, (290 + i * 32) * z, (296 + i * 24) * z) }
            val style = words((50 * z / density / fontScale).sp, 900, Tomo.Ink)
            onDrawBehind {
                // The rings outside answer to how loud it is right now.
                val loud = (catching.wave.lastOrNull() ?: 0f).coerceIn(0f, 1f)
                shapes.forEachIndexed { at, shape ->
                    val i = 3 - at
                    if (i == 0) print(shape, Tomo.Coral, grain) else print(shape, mix(Tomo.Coral, Tomo.Night, .58f + i * .11f - .12f * loud), grain, much = .1f)
                }
                val most = catching.wave.maxOrNull()?.coerceAtLeast(.05f) ?: 1f
                catching.wave.forEachIndexed { i, v ->
                    val h = (10 + 88 * v / most) * z
                    bar(Tomo.Ink, cx + (-96 + i * 12 - 3) * z, cy - 44 * z - h / 2, 6.6f * z, h, 3.3f * z)
                }
                drawWord(measurer.oneLine(clock, style, size.width), cx, cy + 50 * z)
            }
        },
    )
    Text("Recording from ${catching.from.words}", Modifier.semantics { heading() }, style = words(22.sp, 800), textAlign = TextAlign.Center)
    val under = catching.silenceWords() ?: if (catching.from == SoundFrom.APP) "Play something in the other app, then come back. 30 seconds at most." else "The loops are quiet for now. 30 seconds at most."
    Text(under, Modifier.padding(top = 4.dp, bottom = 20.dp), style = words(16.sp, 500, Tomo.QuietText), textAlign = TextAlign.Center)
    Row(Modifier.widthIn(max = 420.dp).fillMaxWidth(), Arrangement.spacedBy(16.dp)) {
        SoftButton("Keep it", onKeep, Modifier.weight(1.7f).height(84.dp), fill = Tomo.Text, glyph = Glyph.STOP, textSize = 24.sp, glyphSize = 25.dp)
        SoftButton("Throw away", onThrowAway, Modifier.weight(1f).height(84.dp), textSize = 17.sp)
    }
}
