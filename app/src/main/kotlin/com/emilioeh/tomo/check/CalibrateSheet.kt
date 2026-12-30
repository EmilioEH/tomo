package com.emilioeh.tomo.check

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.emilioeh.tomo.TomoModel
import com.emilioeh.tomo.TomoUi
import com.emilioeh.tomo.routeName
import com.emilioeh.tomo.signedMs
import com.emilioeh.tomo.ui.Notice
import com.emilioeh.tomo.ui.SheetFrame
import com.emilioeh.tomo.ui.parts.ButtonRow
import com.emilioeh.tomo.ui.parts.SoftButton
import com.emilioeh.tomo.ui.theme.Line
import com.emilioeh.tomo.ui.theme.Tomo

@Composable
fun CalibrateSheet(
    ui: TomoUi,
    onTap: (Long) -> Unit,
    onSave: (Int) -> Unit,
    onReset: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val route = ui.activeRoute
    val currentTrim = ui.trimMsFor(route)
    SheetFrame("Calibrate delay", onClose, modifier) {
        Line("${routeName(route)}: ${signedMs(currentTrim)}", 18.sp, 700)
        Line(
            "Tap along with the click ${TomoModel.CALIBRATION_TAPS} times so loops land right on the beat.",
            15.sp,
            500,
            color = Tomo.QuietText,
        )
        SoftButton(
            label = "Tap with the click",
            onClick = { onTap(System.nanoTime()) },
            modifier = Modifier.fillMaxWidth().height(84.dp),
            fill = Tomo.hot(ui.fm1Ready),
            textSize = 20.sp,
        )
        ui.calibrationMessage?.let { Notice(it) }
        ButtonRow(Modifier.fillMaxWidth()) {
            ui.calibrationResultMs?.let { measured ->
                SoftButton("Save ${signedMs(measured)}", { onSave(measured) }, Modifier.weight(1f), fill = Tomo.Mint)
            }
            SoftButton("Reset to default", onReset, Modifier.weight(1f))
        }
    }
}
