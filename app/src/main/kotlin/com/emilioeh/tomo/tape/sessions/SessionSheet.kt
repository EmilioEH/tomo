package com.emilioeh.tomo.tape.sessions

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import com.emilioeh.tomo.ui.parts.SoftButton
import com.emilioeh.tomo.ui.parts.TwoStepButton
import com.emilioeh.tomo.ui.theme.Glyph
import com.emilioeh.tomo.ui.theme.Line
import com.emilioeh.tomo.ui.theme.Tomo
import com.emilioeh.tomo.ui.theme.words

@Composable
fun SessionSheet(
    ui: TomoUi,
    onSave: (String) -> Unit,
    onLoad: (String) -> Unit,
    onDelete: (String) -> Unit,
    onCalibrate: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    onExport: (() -> Unit)? = null,
) {
    var jamName by remember { mutableStateOf("") }
    SheetFrame("Jams", onClose, modifier) {
        ui.saveNotice?.let { Notice(it) }
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicTextField(
                value = jamName,
                onValueChange = { jamName = it.take(40) },
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 52.dp)
                    .semantics { contentDescription = "Jam name" },
                textStyle = words(16.sp, 600),
                singleLine = true,
                cursorBrush = SolidColor(Tomo.Gold),
                decorationBox = { inner ->
                    androidx.compose.foundation.layout.Box(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .background(Tomo.Control, RoundedCornerShape(18.dp))
                            .padding(horizontal = 14.dp),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        if (jamName.isEmpty()) Line("Name your jam", 16.sp, 500, color = Tomo.QuietText)
                        inner()
                    }
                },
            )
            SoftButton(
                label = "Save",
                onClick = {
                    onSave(jamName)
                    jamName = ""
                },
                fill = Tomo.hot(ui.fm1Ready),
                glyph = Glyph.SAVE,
                spoken = "Save jam",
            )
        }

        if (ui.savedSessions.isEmpty()) {
            Line("No saved jams yet.", 15.sp, 500, color = Tomo.QuietText)
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ui.savedSessions.forEach { session ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .background(Tomo.Control.copy(alpha = 0.55f), RoundedCornerShape(20.dp))
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Line(session.name, 16.sp, 700, Modifier.weight(1f))
                        SoftButton("Open", { onLoad(session.id); onClose() }, textSize = 14.sp, spoken = "Open ${session.name}")
                        if (!ui.kidLock) {
                            TwoStepButton(
                                label = "Delete",
                                confirmLabel = "Tap again to delete",
                                onConfirm = { onDelete(session.id) },
                                textSize = 14.sp,
                            )
                        }
                    }
                }
            }
        }

        ButtonRow(Modifier.fillMaxWidth()) {
            if (onExport != null) {
                SoftButton("Share WAV", onExport, Modifier.weight(1f), glyph = Glyph.SHARE)
            }
            SoftButton("Calibrate delay", onCalibrate, Modifier.weight(1f))
        }
    }
}
