package com.emilioeh.tomo.profiles

import com.emilioeh.tomo.contracts.ButtonSpec
import com.emilioeh.tomo.contracts.FirmwareId
import com.emilioeh.tomo.contracts.FirmwareProfile
import com.emilioeh.tomo.contracts.KeyStyle
import com.emilioeh.tomo.contracts.PlaySurface

internal val fm1OpenProfile = FirmwareProfile(
    id = FirmwareId.FM1_OPEN,
    displayName = "FM1 Open",
    keyStyle = KeyStyle.PIANO,
    playSurface = PlaySurface.SCALE_AND_DRUMS,
    pages = knobControlsFor(FirmwareId.FM1_OPEN).pageNames(),
    knobs = knobControlsFor(FirmwareId.FM1_OPEN).asSpecs(),
    buttons = listOf(
        ButtonSpec("HOME", "Track page"),
        ButtonSpec("SEQ", "Patterns"),
        ButtonSpec("FX", "Effects"),
        ButtonSpec("GLO", "Global"),
        ButtonSpec("PLAY", "Play / Stop"),
    ),
    whiteKeyLabels = standardPianoWhiteKeys,
    blackKeyLabels = standardPianoBlackKeys,
    hasScreenReader = false,
    canPlayPhoneAudio = true,
    hasKeyLights = false,
    tips = mapOf(
        "SOUND" to "The SOUND knobs only change sounds that have that part, such as a filter.",
        "Audio" to "FM1 Open supports duplex USB audio so it can play phone headphone return.",
    ),
)
