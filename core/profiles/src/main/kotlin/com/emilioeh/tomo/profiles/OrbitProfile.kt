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
        ButtonSpec("FX", "Effects"),
        ButtonSpec("SEL", "Key & chords"),
        ButtonSpec("ENV", "Envelope"),
        ButtonSpec("LFO", "Movement"),
        ButtonSpec("EDIT", "Sound edit"),
        ButtonSpec("GLO", "Mixer"),
        ButtonSpec("HOME", "Tape"),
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
        "SYNC" to "Use GLO > SYSTEM > SYNC = OUT to send MIDI clock from ORBIT.",
    ),
)
