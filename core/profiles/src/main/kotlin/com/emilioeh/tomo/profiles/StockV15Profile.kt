package com.emilioeh.tomo.profiles

import com.emilioeh.tomo.contracts.ButtonSpec
import com.emilioeh.tomo.contracts.FirmwareId
import com.emilioeh.tomo.contracts.FirmwareProfile
import com.emilioeh.tomo.contracts.KeyStyle
import com.emilioeh.tomo.contracts.KnobSpec
import com.emilioeh.tomo.contracts.PlaySurface

internal val stockV15Profile = FirmwareProfile(
    id = FirmwareId.STOCK_V15,
    displayName = "Stock V15",
    keyStyle = KeyStyle.PIANO,
    playSurface = PlaySurface.SCALE_AND_DRUMS,
    pages = listOf("HOME"),
    knobs = listOf(
        KnobSpec("filter_on", "HOME", 0, "Filter On/Off", live = false),
        KnobSpec("filter_type", "HOME", 1, "Filter Type", live = false),
        KnobSpec("filter_cutoff", "HOME", 2, "Filter Cutoff", live = false),
        KnobSpec("filter_q", "HOME", 3, "Filter Q", live = false),
    ),
    buttons = listOf(
        ButtonSpec("HOME", "Preset"),
        ButtonSpec("FX", "Effects"),
        ButtonSpec("GLO", "Global"),
        ButtonSpec("PLAY", "Play / Stop"),
    ),
    whiteKeyLabels = standardPianoWhiteKeys,
    blackKeyLabels = standardPianoBlackKeys,
    hasScreenReader = false,
    canPlayPhoneAudio = false,
    hasKeyLights = false,
    tips = mapOf(
        "FX CCs" to "Stock V15 maps its 24 FX parameters to CC 0 through CC 23.",
    ),
)
