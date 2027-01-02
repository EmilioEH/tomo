package com.emilioeh.tomo.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.emilioeh.tomo.contracts.GroovePart
import com.emilioeh.tomo.groove.color
import com.emilioeh.tomo.groove.word
import com.emilioeh.tomo.play.name
import com.emilioeh.tomo.tape.TapePage
import com.emilioeh.tomo.ui.parts.Pressable
import com.emilioeh.tomo.ui.parts.padShape
import com.emilioeh.tomo.ui.theme.Line
import com.emilioeh.tomo.ui.theme.LocalGrain
import com.emilioeh.tomo.ui.theme.Tomo
import com.emilioeh.tomo.ui.theme.print

@Composable
fun AddHead(page: TapePage, modifier: Modifier = Modifier) = Row(modifier.height(50.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
    Line("Add a track", 23.sp, 800, Modifier.weight(1f).padding(start = 6.dp).semantics { heading() })
    CloseButton(page.model::closeOver)
}

/** What a new track can be. */
@Composable
fun AddTrack(page: TapePage, modifier: Modifier = Modifier) = BoxWithConstraints(modifier.fillMaxSize()) {
    // With big words there is no room for all of it, so then it slides.
    val low = maxHeight < 412.dp || LocalDensity.current.fontScale > 1.5f
    Column(if (low) Modifier.verticalScroll(rememberScrollState()) else Modifier) { Kinds(page, low) }
}

@Composable
private fun ColumnScope.Kinds(page: TapePage, low: Boolean) {
    val left = GroovePart.entries.size - page.groove.tracks.size
    Line("It gets a sound, effects and a volume of its own.", 15.sp, 500, Modifier.padding(horizontal = 4.dp, vertical = 8.dp), Tomo.QuietText)
    val each = Modifier.fillMaxWidth().padding(vertical = 4.dp).then(if (low) Modifier.height(64.dp) else Modifier.weight(1f).heightIn(max = 92.dp))
    for ((kind, what) in KINDS) Kind(kind.word, what, kind.color, "Add ${kind.word}: $what", each) { page.model.addTrack(kind) }
    Kind("A copy of ${page.name}", "with all that is on it", Tomo.Control, "Add a copy of ${page.name}", each) { page.model.copyTrack() }
    Line(if (left == 1) "This is the last one that fits." else "$left more fit.", 14.sp, 500, Modifier.padding(horizontal = 4.dp, vertical = 8.dp), Tomo.QuietText)
}

@Composable
private fun Kind(word: String, what: String, color: Color, spoken: String, modifier: Modifier, onAdd: () -> Unit) = Pressable(onAdd, modifier, spoken = spoken) {
    val grain = LocalGrain.current
    val plain = color == Tomo.Control
    val ink = if (plain) Tomo.Text else Tomo.Ink
    Spacer(Modifier.matchParentSize().drawWithCache {
        val shape = padShape(0f, 0f, size.width, size.height)
        onDrawBehind { print(shape, color, grain.takeIf { !plain }) }
    })
    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
        Line(word, 21.sp, 800, Modifier.weight(1f, fill = false), ink)
        Line(what, 15.sp, 600, color = ink)
    }
}

private val KINDS = listOf(
    GroovePart.DRUMS to "another kit", GroovePart.BASS to "another low line", GroovePart.RHYTHM to "more chords", GroovePart.LEAD to "another melody", GroovePart.SAMPLES to "more of your sounds",
)
