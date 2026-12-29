package com.emilioeh.tomo.profiles

import com.emilioeh.tomo.contracts.ButtonSpec
import com.emilioeh.tomo.contracts.FirmwareId
import com.emilioeh.tomo.contracts.FirmwareProfile
import com.emilioeh.tomo.contracts.KeyStyle
import com.emilioeh.tomo.contracts.KnobSpec
import com.emilioeh.tomo.contracts.PlaySurface

internal val jan3000Profile = FirmwareProfile(
    id = FirmwareId.JAN3000,
    displayName = "JAN3000",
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
        ButtonSpec("SEQ", "Scenes & Chords"),
        ButtonSpec("FX", "FX Tracks"),
        ButtonSpec("GLO", "Settings"),
        ButtonSpec("PLAY", "Play / Stop"),
    ),
    whiteKeyLabels = standardPianoWhiteKeys,
    blackKeyLabels = standardPianoBlackKeys,
    hasScreenReader = false,
    canPlayPhoneAudio = false,
    hasKeyLights = false,
    tips = mapOf(
        "Version" to "Use JAN3000 v0.3-alpha or newer for UC25HQ80 flash support.",
    ),
)
