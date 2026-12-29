package com.emilioeh.tomo.profiles

import com.emilioeh.tomo.contracts.ButtonSpec
import com.emilioeh.tomo.contracts.FirmwareId
import com.emilioeh.tomo.contracts.FirmwareProfile
import com.emilioeh.tomo.contracts.KeyStyle
import com.emilioeh.tomo.contracts.KnobSpec
import com.emilioeh.tomo.contracts.PlaySurface

internal val unknownProfile = FirmwareProfile(
    id = FirmwareId.UNKNOWN,
    displayName = "Unknown FM-1",
    keyStyle = KeyStyle.PIANO,
    playSurface = PlaySurface.SCALE_AND_DRUMS,
    pages = listOf("HOME"),
    knobs = listOf(
        KnobSpec("knob_1", "HOME", 0, "Knob 1", live = false),
        KnobSpec("knob_2", "HOME", 1, "Knob 2", live = false),
        KnobSpec("knob_3", "HOME", 2, "Knob 3", live = false),
        KnobSpec("knob_4", "HOME", 3, "Knob 4", live = false),
    ),
    buttons = listOf(
        ButtonSpec("HOME", "Main page"),
        ButtonSpec("PLAY", "Play / Stop"),
    ),
    whiteKeyLabels = standardPianoWhiteKeys,
    blackKeyLabels = standardPianoBlackKeys,
    hasScreenReader = false,
    canPlayPhoneAudio = false,
    hasKeyLights = false,
    tips = mapOf(
        "Firmware" to "Pick your firmware manually if Tomo cannot recognize it automatically.",
    ),
)
