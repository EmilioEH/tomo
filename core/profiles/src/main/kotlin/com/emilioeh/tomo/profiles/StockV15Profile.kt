package com.emilioeh.tomo.profiles

import com.emilioeh.tomo.contracts.ButtonSpec
import com.emilioeh.tomo.contracts.FirmwareId
import com.emilioeh.tomo.contracts.FirmwareProfile
import com.emilioeh.tomo.contracts.KeyStyle
import com.emilioeh.tomo.contracts.PlaySurface

internal val stockV15Profile = FirmwareProfile(
    id = FirmwareId.STOCK_V15,
    displayName = "Stock V15",
    keyStyle = KeyStyle.PIANO,
    playSurface = PlaySurface.SCALE_AND_DRUMS,
    pages = knobControlsFor(FirmwareId.STOCK_V15).pageNames(),
    knobs = knobControlsFor(FirmwareId.STOCK_V15).asSpecs(),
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
