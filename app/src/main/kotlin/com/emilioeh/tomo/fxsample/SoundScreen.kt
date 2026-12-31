package com.emilioeh.tomo.fxsample

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.emilioeh.tomo.audio.sampler.ITS_PAD
import com.emilioeh.tomo.tape.TapePage
import com.emilioeh.tomo.ui.Layout
import com.emilioeh.tomo.ui.Tip
import com.emilioeh.tomo.ui.parts.SoftButton
import com.emilioeh.tomo.ui.theme.Glyph
import com.emilioeh.tomo.ui.theme.Line
import com.emilioeh.tomo.ui.theme.fitsHeight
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
    val jam: TapePage,
) {
    /** While a Samples track is recorded, what he taps here goes into it. */
    fun down(finger: Long, slot: Int, key: Int = ITS_PAD) = jam.parts.tapSound(finger, slot, key, jam.model.phone.nanos)
    fun up(finger: Long) = jam.parts.letGoOfSound(finger, jam.model.phone.nanos)
}

/** Where a new sound comes from. It stands beside Tomo. */
@Composable
fun SoundHead(page: SoundPage, modifier: Modifier = Modifier, /** Which pads there are to play stands here too, where all sixteen have no room. */ closed: Boolean = false) = Row(modifier.height(50.dp), Arrangement.spacedBy(5.dp), Alignment.CenterVertically) {
    if (closed) Column(Modifier.width(30.dp).fitsHeight(5.dp).semantics { heading() }) {
        Line("New", 13.sp, 600, color = Tomo.QuietText)
        Line("from", 13.sp, 600, color = Tomo.QuietText)
    } else Line("New from", 14.sp, 600, Modifier.padding(end = 2.dp).semantics { heading() }, Tomo.QuietText)
    val each = Modifier.weight(1f)
    SoftButton("Mic", page.actions.onMic, each.height(48.dp), fill = Tomo.Sounds, glyph = Glyph.MIC.takeIf { !closed }, textSize = 15.sp, glyphSize = 16.dp, spoken = "Record from the mic")
    SoftButton("App", page.actions.onApp, each.height(48.dp), textSize = 15.sp, spoken = "Record from another app")
    SoftButton("File", page.actions.onFile, each.height(48.dp), textSize = 15.sp, spoken = "Take a sound from a file")
    if (closed && page.ui.split == null) PadsOrKeys(page, all = false, Modifier.width(148.dp))
}

/** Only his own sounds: playing them, and changing the chosen one. On the open screen that lies beside them, in [SoundPanel]. */
@Composable
fun SoundScreen(page: SoundPage, layout: Layout, modifier: Modifier = Modifier) = Column(modifier.fillMaxSize().padding(horizontal = 4.dp).then(if (layout == Layout.COVER_SIDEWAYS) Modifier.verticalScroll(rememberScrollState()) else Modifier)) {
    page.ui.message?.let { Said(it) { page.model.say(null) } }
    if (page.ui.opening) Said("Opening your file") {}
    val split = page.ui.split
    if (split != null && layout != Layout.UNFOLDED) return@Column SplitView(page, split, if (layout == Layout.COVER) Modifier.weight(1f) else Modifier.height(470.dp))
    when (layout) {
        Layout.UNFOLDED -> {
            PadsOrKeys(page, all = true, Modifier.padding(top = 8.dp).align(Alignment.End).width(150.dp))
            SoundsToPlay(page, all = true, Modifier.weight(1f).padding(top = 6.dp))
        }
        Layout.COVER -> {
            SoundsToPlay(page, all = false, Modifier.weight(1f))
            SoundEditor(page, Modifier.fillMaxWidth().padding(top = 8.dp), waveTall = 80.dp)
        }
        Layout.COVER_SIDEWAYS -> {
            PadsOrKeys(page, all = false, Modifier.align(Alignment.End).width(200.dp))
            SoundsToPlay(page, all = false, Modifier.height(190.dp))
            SoundEditor(page, Modifier.fillMaxWidth().padding(top = 8.dp), waveTall = 80.dp)
        }
    }
}

/** The right half of the open screen. */
@Composable
fun SoundPanel(page: SoundPage, modifier: Modifier = Modifier) = BoxWithConstraints(modifier.fillMaxSize()) {
    page.ui.split?.let { return@BoxWithConstraints SplitView(page, it, Modifier.fillMaxSize().padding(vertical = 4.dp)) }
    val wave = (maxHeight - 300.dp).coerceIn(92.dp, 260.dp)
    Column(Modifier.verticalScroll(rememberScrollState())) { SoundEditor(page, Modifier.fillMaxWidth(), wave) }
}

/** The effects on all that the phone plays, in the mixer. [named] says so where nothing else does. */
@Composable
fun EffectsPane(page: SoundPage, modifier: Modifier, named: Boolean = false) = Column(modifier) {
    if (named) Line("Effects on the whole song", 18.sp, 800, Modifier.padding(start = 4.dp, bottom = 8.dp).semantics { heading() }, Tomo.Gold)
    val moves by page.model.moves.state.collectAsState()
    Effects(page.model, page.ui, moves, page.jam.tape.now.playing, page.onXy, page.onMore, Modifier.weight(1f))
}

@Composable
private fun Said(text: String, onTap: () -> Unit) = Tip(text, Modifier.padding(bottom = 10.dp), onClose = onTap)

/** Recording fills the whole page: one big shape and two buttons. */
@Composable
fun CatchingScreen(catching: Catching, onKeep: () -> Unit, onThrowAway: () -> Unit, onStartNow: () -> Unit, modifier: Modifier = Modifier, bars: PaddingValues = PaddingValues(0.dp)) = Column(
    modifier.fillMaxSize().padding(bars).padding(16.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
) {
    val grain = LocalGrain.current
    val measurer = rememberTextMeasurer()
    // Red only once something is kept.
    val color = if (catching.waiting) Tomo.Sounds else Tomo.Record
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
                    if (i == 0) print(shape, color, grain) else print(shape, mix(color, Tomo.Night, .58f + i * .11f - .12f * loud), grain, much = .1f)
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
    Text(if (catching.waiting) "Waiting for the first sound" else "Recording from ${catching.from.words}", Modifier.semantics { heading() }, style = words(22.sp, 800), textAlign = TextAlign.Center)
    val under = catching.silenceWords() ?: if (catching.from == SoundFrom.APP) "Play something in the other app, then come back. 30 seconds at most." else if (catching.waiting) "Play or sing when you're ready. It starts by itself." else "The loops are quiet for now. 30 seconds at most."
    Text(under, Modifier.padding(top = 4.dp, bottom = 20.dp), style = words(16.sp, 500, Tomo.QuietText), textAlign = TextAlign.Center)
    Row(Modifier.widthIn(max = 420.dp).fillMaxWidth(), Arrangement.spacedBy(16.dp)) {
        if (catching.waiting) SoftButton("Start now", onStartNow, Modifier.weight(1.7f).height(84.dp), fill = Tomo.Text, textSize = 24.sp)
        else SoftButton("Keep it", onKeep, Modifier.weight(1.7f).height(84.dp), fill = Tomo.Text, glyph = Glyph.STOP, textSize = 24.sp, glyphSize = 25.dp)
        SoftButton(if (catching.waiting) "Never mind" else "Throw away", onThrowAway, Modifier.weight(1f).height(84.dp), textSize = 17.sp)
    }
}
