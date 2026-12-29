package com.emilioeh.tomo.profiles

import com.emilioeh.tomo.contracts.ButtonSpec
import com.emilioeh.tomo.contracts.FirmwareId
import com.emilioeh.tomo.contracts.FirmwareProfile
import com.emilioeh.tomo.contracts.KeyStyle
import com.emilioeh.tomo.contracts.KnobSpec
import com.emilioeh.tomo.contracts.PlaySurface

internal val stockV16Profile = FirmwareProfile(
    id = FirmwareId.STOCK_V16,
    displayName = "Stock V16",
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
