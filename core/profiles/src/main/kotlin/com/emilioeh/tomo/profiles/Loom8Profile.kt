package com.emilioeh.tomo.profiles

import com.emilioeh.tomo.contracts.ButtonSpec
import com.emilioeh.tomo.contracts.FirmwareId
import com.emilioeh.tomo.contracts.FirmwareProfile
import com.emilioeh.tomo.contracts.KeyStyle
import com.emilioeh.tomo.contracts.PlaySurface

internal val loom8Profile = FirmwareProfile(
    id = FirmwareId.LOOM8,
    displayName = "LOOM-8",
    keyStyle = KeyStyle.PIANO,
    playSurface = PlaySurface.THROWS_AND_SCENES,
    pages = knobControlsFor(FirmwareId.LOOM8).pageNames(),
    knobs = knobControlsFor(FirmwareId.LOOM8).asSpecs(),
    buttons = listOf(
        ButtonSpec("FX", "Effects"),
        ButtonSpec("SEL", "More"),
        ButtonSpec("ENV", "Envelope"),
        ButtonSpec("LFO", "Movement"),
        ButtonSpec("EDIT", "Sound edit"),
        ButtonSpec("GLO", "Mixer"),
        ButtonSpec("HOME", "Scenes"),
        ButtonSpec("SAVE", "Save"),
        ButtonSpec("ARP", "Arp"),
        ButtonSpec("SEQ", "Steps"),
        ButtonSpec("PLAY", "Play / Stop"),
        ButtonSpec("REC", "Record"),
        ButtonSpec("OCT-", "Octave down"),
        ButtonSpec("OCT+", "Octave up"),
        ButtonSpec("MASTER", "Volume"),
        ButtonSpec("SELECT", "Next page"),
        ButtonSpec("PRESETS", "Sound"),
        ButtonSpec("ALGORITHM", "Track"),
    ),
    whiteKeyLabels = standardPianoWhiteKeys,
    blackKeyLabels = standardPianoBlackKeys,
    hasScreenReader = true,
    canPlayPhoneAudio = false,
    hasKeyLights = false,
    tips = mapOf(
        "USB AUDIO" to "Press GLO, then SEL, open SETTINGS and set USB AUDIO to Stereo, or Tomo cannot record it.",
    ),
)
