package com.emilioeh.tomo.profiles

import com.emilioeh.tomo.contracts.ButtonSpec
import com.emilioeh.tomo.contracts.FirmwareId
import com.emilioeh.tomo.contracts.FirmwareProfile
import com.emilioeh.tomo.contracts.KeyStyle
import com.emilioeh.tomo.contracts.KnobSpec
import com.emilioeh.tomo.contracts.PlaySurface

internal val feluccaProfile = FirmwareProfile(
    id = FirmwareId.FELUCCA,
    displayName = "Felucca",
    keyStyle = KeyStyle.PIANO,
    playSurface = PlaySurface.SCALE_AND_DRUMS,
    pages = listOf("HOME"),
    knobs = listOf(
        KnobSpec("cutoff", "HOME", 0, "Filter Cutoff", live = false),
        KnobSpec("resonance", "HOME", 1, "Resonance", live = false),
        KnobSpec("reverb", "HOME", 2, "Reverb Send", live = false),
        KnobSpec("delay", "HOME", 3, "Delay Send", live = false),
    ),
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
