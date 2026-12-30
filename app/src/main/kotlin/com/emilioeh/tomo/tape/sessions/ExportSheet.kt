package com.emilioeh.tomo.tape.sessions

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.emilioeh.tomo.TomoUi
import com.emilioeh.tomo.ui.Notice
import com.emilioeh.tomo.ui.SheetFrame
import com.emilioeh.tomo.ui.parts.ButtonRow
import com.emilioeh.tomo.ui.parts.ChoiceItem
import com.emilioeh.tomo.ui.parts.SegmentedChoice
import com.emilioeh.tomo.ui.parts.SoftButton
import com.emilioeh.tomo.ui.theme.Glyph
import com.emilioeh.tomo.ui.theme.Line
import com.emilioeh.tomo.ui.theme.Tomo
import com.emilioeh.tomo.ui.theme.words

private val REPEAT_OPTIONS = listOf(1, 2, 4, 8)

@Composable
fun ExportSheet(
    ui: TomoUi,
    onRepeats: (Int) -> Unit,
    onExport: (String) -> Unit,
    onCancel: () -> Unit,
    onShare: (String) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var title by remember { mutableStateOf("Tomo jam") }
    val export = ui.export
    SheetFrame("Share your jam", onClose, modifier) {
        BasicTextField(
            value = title,
            onValueChange = { title = it.take(48) },
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
                .semantics { contentDescription = "Export title" },
            textStyle = words(16.sp, 600),
            singleLine = true,
            cursorBrush = SolidColor(Tomo.Gold),
            decorationBox = { inner ->
                Box(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .background(Tomo.Control, RoundedCornerShape(18.dp))
                        .padding(horizontal = 14.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    if (title.isEmpty()) Line("Name your file", 16.sp, 500, color = Tomo.QuietText)
                    inner()
                }
            },
        )
        Line("Loop repeats", 15.sp, 700, color = Tomo.QuietText)
        SegmentedChoice(
            items = REPEAT_OPTIONS.map { ChoiceItem("$it", spoken = "$it repeats") },
            selectedIndex = REPEAT_OPTIONS.indexOf(export.repeats).coerceAtLeast(1),
            onSelect = { onRepeats(REPEAT_OPTIONS[it]) },
            color = Tomo.hot(ui.fm1Ready),
            modifier = Modifier.fillMaxWidth(),
        )

        export.error?.let { Notice(it) }
        export.exported?.let { saved ->
            Notice("Saved ${saved.fileName} to Music/Tomo.")
            SoftButton(
                label = "Share WAV",
                onClick = { onShare(saved.contentUri) },
                modifier = Modifier.fillMaxWidth(),
                fill = Tomo.Mint,
                glyph = Glyph.SHARE,
            )
        }

        ButtonRow(Modifier.fillMaxWidth()) {
            if (export.running) {
                SoftButton("Cancel", onCancel, Modifier.weight(1f), fill = Tomo.Coral)
            } else {
                SoftButton(
                    label = "Export WAV",
                    onClick = { onExport(title) },
                    modifier = Modifier.weight(1f),
                    fill = Tomo.hot(ui.fm1Ready),
                    glyph = Glyph.SAVE,
                )
            }
        }
    }
}
