package com.emilioeh.tomo.profiles

import com.emilioeh.tomo.contracts.ButtonSpec
import com.emilioeh.tomo.contracts.FirmwareId
import com.emilioeh.tomo.contracts.FirmwareProfile
import com.emilioeh.tomo.contracts.KeyStyle
import com.emilioeh.tomo.contracts.KnobSpec
import com.emilioeh.tomo.contracts.PlaySurface

internal val melodeeProfile = FirmwareProfile(
    id = FirmwareId.MELODEE,
    displayName = "Melodee",
    keyStyle = KeyStyle.PIANO,
    playSurface = PlaySurface.SCALE_AND_DRUMS,
    pages = listOf("HOME", "ENV", "PLAY"),
    knobs = listOf(
        KnobSpec("cutoff", "HOME", 0, "Filter Cutoff", live = true),
        KnobSpec("resonance", "HOME", 1, "Resonance", live = true),
        KnobSpec("level", "HOME", 2, "Track Level", live = true),
        KnobSpec("pan", "HOME", 3, "Pan", live = true),
        KnobSpec("attack", "ENV", 0, "Attack", live = true),
        KnobSpec("decay", "ENV", 1, "Decay", live = true),
        KnobSpec("sustain", "ENV", 2, "Sustain", live = true),
        KnobSpec("release", "ENV", 3, "Release", live = true),
        KnobSpec("mod", "PLAY", 0, "Mod Wheel", live = true),
        KnobSpec("glide", "PLAY", 1, "Glide", live = true),
        KnobSpec("cutoff_alt", "PLAY", 2, "Brightness", live = true),
        KnobSpec("res_alt", "PLAY", 3, "Filter Q", live = true),
    ),
    buttons = listOf(
        ButtonSpec("HOME", "Track & Sound"),
        ButtonSpec("SEQ", "Patterns & Song"),
        ButtonSpec("FX", "Audio Rack & Punch"),
        ButtonSpec("SEL", "Select Track"),
        ButtonSpec("GLO", "System & Clock"),
        ButtonSpec("PLAY", "Play / Stop"),
        ButtonSpec("REC", "Arm Recording"),
    ),
    whiteKeyLabels = standardPianoWhiteKeys,
    blackKeyLabels = standardPianoBlackKeys,
    hasScreenReader = false,
    canPlayPhoneAudio = true,
    hasKeyLights = false,
    tips = mapOf(
        "ROUT" to "Set GLO > SYSTEM > ROUT to CH1-4 for separate tracks, or SEL for the active track.",
        "CLK" to "Set GLO > GLOBAL > CLK to USB so Melodee follows Tomo; INT sends clock even while stopped.",
        "USB VOLUME" to "Hold HOME to adjust USB VOLUME for phone audio return; MASTER does not change it.",
    ),
)
