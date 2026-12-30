package com.emilioeh.tomo.fxsample

import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.unit.TextUnit
import com.emilioeh.tomo.audio.groove.PartSound
import com.emilioeh.tomo.contracts.PartPlayer
import com.emilioeh.tomo.groove.color
import com.emilioeh.tomo.groove.word
import com.emilioeh.tomo.tape.TapePage
import com.emilioeh.tomo.tape.TapeStopButton
import com.emilioeh.tomo.tape.dim
import com.emilioeh.tomo.ui.parts.Pressable
import com.emilioeh.tomo.ui.theme.Line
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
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
    val jam: TapePage,
)

/** Folded, one thing at a time: the chosen part's sound, the effects on everything, or his own sounds. */
@Composable
fun SoundHead(page: SoundPage, wide: Boolean, tab: Int, onTab: (Int) -> Unit, modifier: Modifier = Modifier) {
    val part = page.jam.part
    if (!wide) {
        Choices(listOf(Choice(part.word), Choice("Effects"), Choice("Your sounds")), tab, onTab, modifier, color = listOf(part.color, Tomo.Gold, Tomo.Sounds)[tab], tall = 50.dp, textSize = 15.sp)
        return
    }
    Row(modifier.height(50.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Line(part.word, 25.sp, 800, Modifier.weight(1f).semantics { heading() })
        PlayerRow(page.jam, Modifier.width(236.dp), small = true)
    }
}

@Composable
fun SoundScreen(page: SoundPage, layout: Layout, tab: Int, modifier: Modifier = Modifier) {
    val scroll = if (layout == Layout.COVER_SIDEWAYS) Modifier.verticalScroll(rememberScrollState()) else Modifier
    val pane: @Composable (Modifier) -> Unit = { m ->
        when (tab) {
            0 -> PartSoundPane(page.jam, m)
            1 -> EffectsPane(page, m)
            else -> SoundsPane(page, m)
        }
    }
    when (layout) {
        Layout.UNFOLDED -> Column(modifier.fillMaxSize().padding(horizontal = 6.dp)) {
            Voices(page.jam, Modifier.fillMaxWidth().padding(start = 30.dp).height(66.dp), 16.sp)
            NotYet(page.jam, Modifier.padding(start = 34.dp))
            if (page.jam.groove.of(page.jam.part).sound == PartSound.WURLITZER) Line(CREDIT, 14.sp, 500, Modifier.padding(start = 34.dp), Tomo.QuietText)
            Effects(page.model, page.ui, page.onXy, page.onMore, Modifier.weight(1f).padding(top = 12.dp)) { TapeStopButton(page.jam, Modifier.width(206.dp).height(50.dp), small = true) }
        }
        Layout.COVER -> pane(modifier.fillMaxSize().padding(horizontal = 6.dp))
        Layout.COVER_SIDEWAYS -> Column(modifier.fillMaxSize().padding(horizontal = 6.dp).then(scroll)) { pane(Modifier.height(if (tab == 0) 300.dp else 560.dp)) }
    }
}

/** What the chosen part sounds like, and who plays it. */
@Composable
private fun PartSoundPane(jam: TapePage, modifier: Modifier) = Column(modifier) {
    val part = jam.part
    Line("What ${part.word} sounds like", 20.sp, 800, Modifier.padding(start = 4.dp, top = 6.dp).semantics { heading() })
    Line(
        when {
            jam.groove.isOnFm1(part) -> "Track ${jam.groove.fm1Channels[part]} on the FM-1, whatever sound is on it."
            else -> "Tap one. The jam plays on."
        },
        15.sp, 500, Modifier.padding(start = 4.dp, bottom = 12.dp), Tomo.QuietText,
    )
    VoiceShelf(jam, Modifier.fillMaxWidth().weight(1f))
    Line("Who plays it", 20.sp, 800, Modifier.padding(start = 4.dp, bottom = 8.dp).semantics { heading() })
    PlayerRow(jam, Modifier.fillMaxWidth())
    NotYet(jam, Modifier.padding(start = 4.dp, top = 6.dp))
}

/** All sounds of the chosen part, by where they come from. The jam plays on while he tries them. */
@Composable
private fun VoiceShelf(jam: TapePage, modifier: Modifier) {
    val part = jam.part
    val scroll = key(part) { rememberScrollState() }
    Column(modifier.verticalScroll(scroll)) {
        var i = 0
        for ((family, sounds) in PartSound.of(part).groupBy { it.family }) {
            Line(family.title, 15.sp, 700, Modifier.padding(start = 6.dp, top = if (i == 0) 0.dp else 8.dp, bottom = 4.dp).semantics { heading() }, Tomo.QuietText)
            for (three in sounds.chunked(3)) {
                Row(Modifier.fillMaxWidth().height(64.dp)) {
                    for (sound in three) Voice(jam, sound, i++, Modifier.weight(1f).fillMaxHeight(), 17.sp)
                    repeat(3 - three.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        if (PartSound.WURLITZER.part == part) Line(CREDIT, 14.sp, 500, Modifier.padding(horizontal = 6.dp).padding(bottom = 14.dp), Tomo.QuietText)
    }
}

/** The one source that asks for it. All of them are in assets/instruments-credits.txt. */
private const val CREDIT = "Wurlitzer: Greg Sullivan, CC BY 3.0, changed"

/** The same sounds in one row that he can push sideways. */
@Composable
private fun Voices(jam: TapePage, modifier: Modifier, size: TextUnit) = BoxWithConstraints(modifier) {
    val sounds = PartSound.of(jam.part)
    val each = if (sounds.size > 3) maxWidth / 3.3f else maxWidth / 3
    val now = sounds.indexOf(jam.groove.of(jam.part).sound)
    val row = key(jam.part) { rememberLazyListState(initialFirstVisibleItemIndex = (now - 1).coerceAtLeast(0)) }
    LazyRow(Modifier.fillMaxSize(), row) {
        itemsIndexed(sounds) { i, sound -> Voice(jam, sound, i, Modifier.width(each).fillMaxHeight(), size) }
    }
}

@Composable
private fun Voice(jam: TapePage, sound: PartSound, i: Int, modifier: Modifier, size: TextUnit) {
    val grain = LocalGrain.current
    val part = jam.part
    val on = sound == jam.groove.of(part).sound
    val color = if (jam.groove.isOnFm1(part)) mix(part.color, Tomo.Night, .45f) else part.color
    Pressable({ jam.model.setPartSound(sound) }, modifier.semantics { selected = on }, spoken = sound.title) {
        Spacer(Modifier.matchParentSize().drawWithCache {
            val shape = pebble(if (i % 2 == 0) Side.LEFT else Side.RIGHT, i * 5f + 2, this.size.width / 2, this.size.height / 2, this.size.width - 11.dp.toPx(), this.size.height - 6.dp.toPx())
            onDrawBehind { print(shape, if (on) color else Tomo.Control, grain.takeIf { on }) }
        })
        Column(Modifier.padding(horizontal = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            sound.title.inTwo().forEach { Line(it, size, 800, color = if (on) Tomo.Ink else Tomo.Text) }
        }
    }
}

/** On two lines at most. */
private fun String.inTwo(): List<String> = split(" ").let { if (it.size > 2) listOf(it.dropLast(1).joinToString(" "), it.last()) else it }

/** The phone or the FM-1. The FM-1 can only play parts on firmwares that tell them apart. */
@Composable
private fun PlayerRow(jam: TapePage, modifier: Modifier, small: Boolean = false) = Row(modifier, Arrangement.spacedBy(6.dp)) {
    val part = jam.part
    val wanted = jam.groove.of(part).player
    val can = part in jam.groove.fm1Channels
    val fit = Modifier.weight(1f).height(if (small) 48.dp else 54.dp)
    val size = if (small) 15.sp else 17.sp
    val glyph = if (small) 17.dp else 20.dp
    val other = if (can || wanted == PartPlayer.FM1 || small) "FM-1" else if (jam.ui.fm1Ready) "Not this FM-1" else "Not plugged in"
    SoftButton("Phone", { jam.parts.setPlayer(part, PartPlayer.PHONE) }, fit, on = wanted == PartPlayer.PHONE, glyph = Glyph.PHONE, textSize = size, glyphSize = glyph, spoken = "The phone plays ${part.word}")
    SoftButton(
        other, { if (can) jam.parts.setPlayer(part, PartPlayer.FM1) }, fit.dim(!can && wanted != PartPlayer.FM1),
        on = wanted == PartPlayer.FM1, fill = if (wanted == PartPlayer.FM1) Tomo.Mint else Tomo.Control, glyph = Glyph.FM, textSize = size, glyphSize = glyph, spoken = "The FM-1 plays ${part.word}",
    )
}

/** He wants the FM-1 to play it, but it cannot right now. */
@Composable
private fun NotYet(jam: TapePage, modifier: Modifier) {
    if (jam.groove.of(jam.part).player != PartPlayer.FM1 || jam.part in jam.groove.fm1Channels) return
    Line(if (jam.ui.fm1Ready) "${jam.ui.profile?.displayName} has no separate parts, so the phone plays it." else "The phone plays it until the FM-1 is plugged in.", 14.sp, 500, modifier, Tomo.QuietText)
}

@Composable
private fun EffectsPane(page: SoundPage, modifier: Modifier) = Column(modifier) {
    Effects(page.model, page.ui, page.onXy, page.onMore, Modifier.weight(1f))
    TapeStopButton(page.jam, Modifier.fillMaxWidth().padding(top = 8.dp).height(62.dp))
}

/** Also the right half of the open screen. */
@Composable
fun SoundsPane(page: SoundPage, modifier: Modifier = Modifier) = Column(modifier) {
    page.ui.message?.let { Said(it) { page.model.say(null) } }
    if (page.ui.opening) Said("Opening your file") {}
    Sounds(page.model, page.ui, page.fm1Ready, page.strums, page.keysPlaySounds, page.actions, Modifier.weight(1f))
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
