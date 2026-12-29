package com.emilioeh.tomo.profiles

import com.emilioeh.tomo.contracts.ButtonSpec
import com.emilioeh.tomo.contracts.FirmwareId
import com.emilioeh.tomo.contracts.FirmwareProfile
import com.emilioeh.tomo.contracts.KeyStyle
import com.emilioeh.tomo.contracts.KnobSpec
import com.emilioeh.tomo.contracts.PlaySurface

internal val orbitProfile = FirmwareProfile(
    id = FirmwareId.ORBIT,
    displayName = "ORBIT",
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
