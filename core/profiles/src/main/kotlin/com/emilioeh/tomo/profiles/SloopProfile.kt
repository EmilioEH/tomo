package com.emilioeh.tomo.profiles

import com.emilioeh.tomo.contracts.ButtonSpec
import com.emilioeh.tomo.contracts.FirmwareId
import com.emilioeh.tomo.contracts.FirmwareProfile
import com.emilioeh.tomo.contracts.KeyStyle
import com.emilioeh.tomo.contracts.KnobSpec
import com.emilioeh.tomo.contracts.PlaySurface

internal val sloopProfile = FirmwareProfile(
    id = FirmwareId.SLOOP,
    displayName = "SLOOP",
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
        ButtonSpec("GLO", "MIDI & Settings"),
        ButtonSpec("PLAY", "Play / Stop"),
    ),
    whiteKeyLabels = standardPianoWhiteKeys,
    blackKeyLabels = standardPianoBlackKeys,
    hasScreenReader = false,
    canPlayPhoneAudio = false,
    hasKeyLights = false,
    tips = mapOf(
        "CLOCK" to "GLO > MIDI 3 > CLOCK = OUT sends clock even while stopped.",
        "UC25HQ80" to "If version is unknown, SLOOP older than 2.8.5 saves to RAM only on UC25HQ80.",
    ),
)
