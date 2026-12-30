package com.emilioeh.tomo.profiles

import com.emilioeh.tomo.contracts.ButtonSpec
import com.emilioeh.tomo.contracts.FirmwareId
import com.emilioeh.tomo.contracts.FirmwareProfile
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
        "Sample keys" to "Pick track 1 on the FM-1 to play your sounds from its keys: each track's keys have their own channel.",
        "Filter" to "Cutoff and Resonance only change sounds that have a filter of their own.",
        "ROUT" to "Set GLO > SYSTEM > ROUT to CH1-4 for separate tracks, or SEL for the active track.",
        "CLK" to "Set GLO > GLOBAL > CLK to USB so Melodee follows Tomo; INT sends clock even while stopped.",
        "USB VOLUME" to "Hold HOME to adjust USB VOLUME for phone audio return; MASTER does not change it.",
    ),
)
