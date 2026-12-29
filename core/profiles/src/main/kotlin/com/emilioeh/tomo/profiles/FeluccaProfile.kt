package com.emilioeh.tomo.profiles

import com.emilioeh.tomo.contracts.ButtonSpec
import com.emilioeh.tomo.contracts.FirmwareId
import com.emilioeh.tomo.contracts.FirmwareProfile
import com.emilioeh.tomo.contracts.KeyStyle
import com.emilioeh.tomo.contracts.PlaySurface

internal val feluccaProfile = FirmwareProfile(
    id = FirmwareId.FELUCCA,
    displayName = "Felucca",
    keyStyle = KeyStyle.PIANO,
    playSurface = PlaySurface.SCALE_AND_DRUMS,
    pages = knobControlsFor(FirmwareId.FELUCCA).pageNames(),
    knobs = knobControlsFor(FirmwareId.FELUCCA).asSpecs(),
    buttons = listOf(
        ButtonSpec("HOME", "Sound page"),
        ButtonSpec("SEQ", "Sequencer"),
        ButtonSpec("FX", "Effects"),
        ButtonSpec("GLO", "Settings"),
        ButtonSpec("PLAY", "Play / Stop"),
    ),
    whiteKeyLabels = standardPianoWhiteKeys,
    blackKeyLabels = standardPianoBlackKeys,
    hasScreenReader = false,
    canPlayPhoneAudio = false,
    hasKeyLights = false,
    tips = mapOf(
        "Identity" to "Felucca shares USB name and FM-1_900 identity with SLOOP and ORBIT.",
    ),
)
