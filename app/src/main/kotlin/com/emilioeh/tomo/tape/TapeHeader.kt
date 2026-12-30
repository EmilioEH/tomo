package com.emilioeh.tomo.tape

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.emilioeh.tomo.ClockMode
import com.emilioeh.tomo.TomoUi
import com.emilioeh.tomo.audio.tape.RecordSource
import com.emilioeh.tomo.contracts.FirmwareId
import com.emilioeh.tomo.contracts.LinkState
import com.emilioeh.tomo.ui.Notice
import com.emilioeh.tomo.ui.parts.ChoiceItem
import com.emilioeh.tomo.ui.parts.SegmentedChoice
import com.emilioeh.tomo.ui.parts.SoftButton
import com.emilioeh.tomo.ui.theme.Glyph
import com.emilioeh.tomo.ui.theme.Line
import com.emilioeh.tomo.ui.theme.Tomo

private val BAR_OPTIONS = listOf(2, 4, 8, 16)
private val SOURCE_OPTIONS = listOf(
    RecordSource.FM1_AND_SAMPLER to "Both",
    RecordSource.SAMPLER_ONLY to "Phone",
    RecordSource.FM1_ONLY to "FM-1",
)

@Composable
fun TapeHeader(
    ui: TomoUi,
    compact: Boolean,
    onLoopBars: (Int) -> Unit,
    onSource: (RecordSource) -> Unit,
    onClockMode: (ClockMode) -> Unit,
    onSyncBarOne: () -> Unit,
    onOpenSessions: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = Tomo.hot(ui.fm1Ready)
    val melodeeClkTip = (ui.link as? LinkState.Ready)
        ?.takeIf { it.profile.id == FirmwareId.MELODEE }
        ?.profile?.tips?.get("CLK")

    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(if (compact) 6.dp else 8.dp)) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SegmentedChoice(
                items = BAR_OPTIONS.map { ChoiceItem("$it", spoken = "$it bars") },
                selectedIndex = BAR_OPTIONS.indexOf(ui.tape.loopBars).coerceAtLeast(1),
                onSelect = { onLoopBars(BAR_OPTIONS[it]) },
                color = accent,
                modifier = Modifier.weight(1f),
            )
            SoftButton(
                label = if (compact) "Jams" else "Save / Jams",
                onClick = onOpenSessions,
                glyph = Glyph.SAVE,
                textSize = 15.sp,
                spoken = "Save or open jams",
            )
        }

        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (!compact) Line("Record from", 14.sp, 500, color = Tomo.QuietText)
            SegmentedChoice(
                items = SOURCE_OPTIONS.map { (_, label) -> ChoiceItem(label, spoken = "Record from $label") },
                selectedIndex = SOURCE_OPTIONS.indexOfFirst { it.first == ui.tape.source }.coerceAtLeast(0),
                onSelect = { onSource(SOURCE_OPTIONS[it].first) },
                color = when (ui.tape.source) {
                    RecordSource.FM1_AND_SAMPLER -> accent
                    RecordSource.SAMPLER_ONLY -> Tomo.Coral
                    RecordSource.FM1_ONLY -> Tomo.Mint
                },
                modifier = Modifier.weight(1f),
                textSize = 14.sp,
            )
            SegmentedChoice(
                items = listOf(
                    ChoiceItem("INT", spoken = "Tomo keeps time"),
                    ChoiceItem("FOLLOW", spoken = "Follow FM-1 clock"),
                ),
                selectedIndex = if (ui.clockMode == ClockMode.INT) 0 else 1,
                onSelect = { onClockMode(if (it == 0) ClockMode.INT else ClockMode.FOLLOW) },
                color = Tomo.Violet,
                modifier = Modifier.weight(0.75f),
                textSize = 14.sp,
            )
        }

        if (ui.clockMode == ClockMode.FOLLOW) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SoftButton(
                    label = "Sync Bar 1",
                    onClick = onSyncBarOne,
                    fill = Tomo.Mint,
                    textSize = 15.sp,
                    spoken = "Sync Bar 1 to FM-1",
                )
                Line(
                    if (ui.externalClockSeen) "Hearing FM-1 clock" else "Waiting for FM-1 clock",
                    14.sp,
                    500,
                    color = Tomo.QuietText,
                )
            }
        }

        if (melodeeClkTip != null) {
            Notice(melodeeClkTip, Modifier.padding(horizontal = 4.dp))
        }
    }
}
