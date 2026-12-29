package com.emilioeh.tomo.profiles

import com.emilioeh.tomo.contracts.ButtonSpec
import com.emilioeh.tomo.contracts.FirmwareId
import com.emilioeh.tomo.contracts.FirmwareProfile
import com.emilioeh.tomo.contracts.KeyStyle
import com.emilioeh.tomo.contracts.PlaySurface

internal val orbitProfile = FirmwareProfile(
    id = FirmwareId.ORBIT,
    displayName = "ORBIT",
    keyStyle = KeyStyle.PIANO,
    playSurface = PlaySurface.SCALE_AND_DRUMS,
    pages = knobControlsFor(FirmwareId.ORBIT).pageNames(),
    knobs = knobControlsFor(FirmwareId.ORBIT).asSpecs(),
    buttons = listOf(
        ButtonSpec("HOME", "Sound page"),
        ButtonSpec("SEQ", "Patterns"),
        ButtonSpec("FX", "Effects"),
        ButtonSpec("GLO", "System & Sync"),
        ButtonSpec("PLAY", "Play / Stop"),
    ),
    whiteKeyLabels = standardPianoWhiteKeys,
    blackKeyLabels = standardPianoBlackKeys,
    hasScreenReader = false,
    canPlayPhoneAudio = false,
    hasKeyLights = false,
    tips = mapOf(
        "SYNC" to "Use GLO > SYSTEM > SYNC = OUT to send MIDI clock from ORBIT.",
    ),
)
