package com.emilioeh.tomo.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.emilioeh.tomo.groove.LONGEST_NAME
import com.emilioeh.tomo.play.name
import com.emilioeh.tomo.tape.TapePage
import com.emilioeh.tomo.ui.parts.Pressable
import com.emilioeh.tomo.ui.parts.SoftButton
import com.emilioeh.tomo.ui.theme.Glyph
import com.emilioeh.tomo.ui.theme.GlyphIcon
import com.emilioeh.tomo.ui.theme.Line
import com.emilioeh.tomo.ui.theme.LocalSizes
import com.emilioeh.tomo.ui.theme.Tomo

/** Under which name he keeps it. One that he changed can take the place of the old one, and that is said plainly. */
@Composable
fun KeepSoundSheet(page: TapePage, onClose: () -> Unit, modifier: Modifier = Modifier) {
    val own = page.model.own
    val old = remember { own.keptOne(page.groove.of(page.part).own) }
    val kit = remember { page.groove.of(page.part).isHisKit }
    SheetFrame(if (old != null) "Save your changes" else if (kit) "Save this kit" else "Save this sound", onClose, modifier) {
        if (old != null) {
            Quiet("Change ${old.name} for every new song, or keep this as another one? Songs that use ${old.name} already stay as they are.")
            SoftButton("Change ${old.name}", { own.keep(page.part, old.name, over = true); onClose() }, Modifier.fillMaxWidth(), fill = Tomo.Gold)
        }
        var name by remember { mutableStateOf(own.usualName(page.part)) }
        val done = { own.keep(page.part, name); onClose() }
        RenameField(name, { name = it }, if (kit) "Name of the kit" else "Name of the sound", done, focused = old == null)
        if (name.trim().length > LONGEST_NAME) Quiet("Tomo keeps the first $LONGEST_NAME letters.")
        SoftButton(if (old == null) "Save it" else "Save a new one", done, Modifier.fillMaxWidth(), fill = if (old == null) Tomo.Gold else Tomo.Control)
        Quiet(if (kit) "How you shaped it and its distortion are kept too." else "Its distortion is kept too.")
    }
}

/** Another name for one that he keeps. */
@Composable
fun RenameKeptSheet(page: TapePage, onClose: () -> Unit, modifier: Modifier = Modifier) = SheetFrame("Name this sound", onClose, modifier) {
    val kept = remember { page.model.own.keptOne(page.groove.of(page.part).own) }
    var name by remember { mutableStateOf(kept?.name.orEmpty()) }
    val done = { kept?.let { page.model.own.rename(it.id, name) }; onClose() }
    RenameField(name, { name = it }, "Name of the sound", done)
    if (name.trim().length > LONGEST_NAME) Quiet("Tomo keeps the first $LONGEST_NAME letters.")
    SoftButton("Save", done, Modifier.fillMaxWidth(), fill = Tomo.Gold)
}

/** A name with a pen beside it: a tap changes it. [after] is what else he should know, in small words. */
@Composable
fun NameToChange(name: String, color: Color, size: TextUnit, onChange: () -> Unit, modifier: Modifier = Modifier, after: String? = null) =
    Pressable(onChange, modifier, spoken = listOfNotNull(name, after).joinToString(", ") + ". Rename") {
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            Line(name, size, 800, Modifier.weight(1f, fill = false), color)
            GlyphIcon(Glyph.PEN, LocalSizes.current.glyph(17.dp), Tomo.QuietText)
            if (after != null) Line(after, 14.sp, 500, color = Tomo.QuietText)
        }
    }
