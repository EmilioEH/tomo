package com.emilioeh.tomo.profiles

import com.emilioeh.tomo.contracts.ButtonSpec
import com.emilioeh.tomo.contracts.FirmwareId
import com.emilioeh.tomo.contracts.FirmwareProfile
import com.emilioeh.tomo.contracts.KeyStyle
import com.emilioeh.tomo.contracts.KnobSpec
import com.emilioeh.tomo.contracts.PlaySurface

internal val fm1OpenProfile = FirmwareProfile(
    id = FirmwareId.FM1_OPEN,
    displayName = "FM1 Open",
    keyStyle = KeyStyle.PIANO,
    playSurface = PlaySurface.SCALE_AND_DRUMS,
    pages = listOf("HOME"),
    knobs = listOf(
        KnobSpec("level", "HOME", 0, "Track Level", live = false),
        KnobSpec("pan", "HOME", 1, "Pan", live = false),
        KnobSpec("expr", "HOME", 2, "Expression", live = false),
        KnobSpec("reverb", "HOME", 3, "Reverb Send", live = false),
    ),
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
        "Audio" to "FM1 Open supports duplex USB audio so it can play phone headphone return.",
    ),
)
