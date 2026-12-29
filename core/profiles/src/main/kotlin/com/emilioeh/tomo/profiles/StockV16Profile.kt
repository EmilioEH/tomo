package com.emilioeh.tomo.profiles

import com.emilioeh.tomo.contracts.ButtonSpec
import com.emilioeh.tomo.contracts.FirmwareId
import com.emilioeh.tomo.contracts.FirmwareProfile
import com.emilioeh.tomo.contracts.KeyStyle
import com.emilioeh.tomo.contracts.PlaySurface

internal val stockV16Profile = FirmwareProfile(
    id = FirmwareId.STOCK_V16,
    displayName = "Stock V16",
    keyStyle = KeyStyle.PIANO,
    playSurface = PlaySurface.SCALE_AND_DRUMS,
    pages = knobControlsFor(FirmwareId.STOCK_V16).pageNames(),
    knobs = knobControlsFor(FirmwareId.STOCK_V16).asSpecs(),
    buttons = listOf(
        ButtonSpec("HOME", "Preset"),
        ButtonSpec("FX", "Effects"),
        ButtonSpec("GLO", "Global & USB"),
        ButtonSpec("PLAY", "Play / Stop"),
    ),
    whiteKeyLabels = standardPianoWhiteKeys,
    blackKeyLabels = standardPianoBlackKeys,
    hasScreenReader = false,
    canPlayPhoneAudio = true,
    hasKeyLights = true,
    tips = mapOf(
        "USB Loopback" to "Turn USB Loopback off before enabling FM-1 Headphone Return to prevent feedback.",
        "CC 7" to "CC 7 changes system volume on Stock V16, so Tomo leaves it out of knob controls.",
    ),
)
