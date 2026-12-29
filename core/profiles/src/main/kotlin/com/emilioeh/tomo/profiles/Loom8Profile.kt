package com.emilioeh.tomo.profiles

import com.emilioeh.tomo.contracts.ButtonSpec
import com.emilioeh.tomo.contracts.FirmwareId
import com.emilioeh.tomo.contracts.FirmwareProfile
import com.emilioeh.tomo.contracts.KeyStyle
import com.emilioeh.tomo.contracts.KnobSpec
import com.emilioeh.tomo.contracts.PlaySurface

internal val loom8Profile = FirmwareProfile(
    id = FirmwareId.LOOM8,
    displayName = "LOOM-8",
    keyStyle = KeyStyle.PIANO,
    playSurface = PlaySurface.THROWS_AND_SCENES,
    pages = listOf("HOME"),
    knobs = listOf(
        KnobSpec("page_1", "HOME", 0, "Page Knob 1", live = false),
        KnobSpec("page_2", "HOME", 1, "Page Knob 2", live = false),
        KnobSpec("page_3", "HOME", 2, "Page Knob 3", live = false),
        KnobSpec("page_4", "HOME", 3, "Page Knob 4", live = false),
    ),
    buttons = listOf(
        ButtonSpec("HOME", "Track page"),
        ButtonSpec("SEQ", "Patterns"),
        ButtonSpec("FX", "Throws & FX"),
        ButtonSpec("SEL", "Scenes"),
        ButtonSpec("GLO", "USB Audio & Setup"),
        ButtonSpec("PLAY", "Play / Stop"),
    ),
    whiteKeyLabels = standardPianoWhiteKeys,
    blackKeyLabels = standardPianoBlackKeys,
    hasScreenReader = true,
    canPlayPhoneAudio = false,
    hasKeyLights = false,
    tips = mapOf(
        "USB AUDIO" to "Switch USB AUDIO to Stereo inside LOOM-8 settings for Android recording.",
    ),
)
