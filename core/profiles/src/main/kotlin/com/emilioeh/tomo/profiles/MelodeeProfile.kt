package com.emilioeh.tomo.profiles

import com.emilioeh.tomo.contracts.ButtonSpec
import com.emilioeh.tomo.contracts.FirmwareId
import com.emilioeh.tomo.contracts.FirmwareProfile
import com.emilioeh.tomo.contracts.GroovePart
import com.emilioeh.tomo.contracts.KeyStyle
import com.emilioeh.tomo.contracts.PlaySurface

internal val melodeeProfile = FirmwareProfile(
    id = FirmwareId.MELODEE,
    displayName = "Melodee",
    keyStyle = KeyStyle.PIANO,
    playSurface = PlaySurface.SCALE_AND_DRUMS,
    pages = knobControlsFor(FirmwareId.MELODEE).pageNames(),
    knobs = knobControlsFor(FirmwareId.MELODEE).asSpecs(),
    buttons = listOf(
        ButtonSpec("FX", "Effects"),
        ButtonSpec("SEL", "Scale"),
        ButtonSpec("ENV", "Envelope"),
        ButtonSpec("LFO", "Movement"),
        ButtonSpec("EDIT", "Sound edit"),
        ButtonSpec("GLO", "Settings"),
        ButtonSpec("HOME", "Stage"),
        ButtonSpec("SAVE", "Save"),
        ButtonSpec("ARP", "Arp"),
        ButtonSpec("SEQ", "Patterns"),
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
    canPlayPhoneAudio = true,
    hasKeyLights = false,
    tips = mapOf(
        "Drums" to "Tomo's drum pads play track 4 on the FM-1. Give it a DRUM sound, and keep ROUT on CH1-4.",
        "Sample keys" to "Pick track 1 on the FM-1. Then its keys play your sounds.",
        "Filter" to "Cutoff and Resonance only change sounds that have a filter of their own.",
        "ROUT" to "On the FM-1, set GLO > SYSTEM > ROUT to CH1-4, so each track plays its own part.",
        "CLK" to "On the FM-1, set GLO > GLOBAL > CLK to USB. Then its beat follows your loops.",
        "USB VOLUME" to "Hold HOME on the FM-1 to set how loud Tomo is there. MASTER does not change it.",
    ),
    partChannels = mapOf(
        GroovePart.RHYTHM to 1,
        GroovePart.BASS to 2,
        GroovePart.LEAD to 3,
        GroovePart.DRUMS to 4,
    ),
)
