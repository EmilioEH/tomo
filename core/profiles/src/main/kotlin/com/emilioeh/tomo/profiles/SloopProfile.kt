package com.emilioeh.tomo.profiles

import com.emilioeh.tomo.contracts.ButtonSpec
import com.emilioeh.tomo.contracts.FirmwareId
import com.emilioeh.tomo.contracts.FirmwareProfile
import com.emilioeh.tomo.contracts.KeyStyle
import com.emilioeh.tomo.contracts.PlaySurface

internal val sloopProfile = FirmwareProfile(
    id = FirmwareId.SLOOP,
    displayName = "SLOOP",
    keyStyle = KeyStyle.PIANO,
    playSurface = PlaySurface.SCALE_AND_DRUMS,
    pages = knobControlsFor(FirmwareId.SLOOP).pageNames(),
    knobs = knobControlsFor(FirmwareId.SLOOP).asSpecs(),
    buttons = listOf(
        ButtonSpec("FX", "Effects"),
        ButtonSpec("SEL", "Key & chords"),
        ButtonSpec("ENV", "Envelope"),
        ButtonSpec("LFO", "Movement"),
        ButtonSpec("EDIT", "Sound edit"),
        ButtonSpec("GLO", "Settings"),
        ButtonSpec("HOME", "Tracks"),
        ButtonSpec("SAVE", "Song & save"),
        ButtonSpec("ARP", "Arp"),
        ButtonSpec("SEQ", "Steps"),
        ButtonSpec("PLAY", "Play / Stop"),
        ButtonSpec("REC", "Record"),
        ButtonSpec("OCT-", "Octave down"),
        ButtonSpec("OCT+", "Octave up"),
        ButtonSpec("MASTER", "Volume"),
        ButtonSpec("SELECT", "Tempo"),
        ButtonSpec("PRESETS", "Sound"),
        ButtonSpec("ALGORITHM", "Track"),
    ),
    whiteKeyLabels = standardPianoWhiteKeys,
    blackKeyLabels = standardPianoBlackKeys,
    hasScreenReader = false,
    canPlayPhoneAudio = false,
    hasKeyLights = false,
    tips = mapOf(
        "CLOCK" to "GLO > MIDI 3 > CLOCK = OUT sends clock even while stopped.",
        "Version" to "Tomo cannot see which SLOOP this is. Before 2.8.5, a UC25HQ80 chip forgets what you save when it turns off.",
    ),
)
