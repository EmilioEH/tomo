package com.emilioeh.tomo.fakes

import com.emilioeh.tomo.contracts.FirmwareId
import com.emilioeh.tomo.contracts.FirmwareProfile
import com.emilioeh.tomo.contracts.GroovePart
import com.emilioeh.tomo.contracts.KeyStyle
import com.emilioeh.tomo.contracts.KnobSpec
import com.emilioeh.tomo.contracts.PlaySurface

/** A made-up profile with the right shape for [id]. The true names and labels live in `:core:profiles`. */
fun standInProfile(id: FirmwareId): FirmwareProfile = FirmwareProfile(
    id = id,
    displayName = "Stand-in ${id.name}",
    keyStyle = if (id == FirmwareId.FOMNI) KeyStyle.STRUM else KeyStyle.PIANO,
    playSurface = when (id) {
        FirmwareId.FOMNI -> PlaySurface.CHORDS_AND_RIBBON
        FirmwareId.LOOM8 -> PlaySurface.THROWS_AND_SCENES
        else -> PlaySurface.SCALE_AND_DRUMS
    },
    pages = listOf("HOME"),
    knobs = (0 until 4).map { slot ->
        KnobSpec(id = "knob-$slot", page = "HOME", slot = slot, label = "Knob ${slot + 1}", live = id != FirmwareId.FOMNI)
    },
    buttons = emptyList(),
    whiteKeyLabels = List(16) { "W${it + 1}" },
    blackKeyLabels = List(11) { "B${it + 1}" },
    hasScreenReader = id == FirmwareId.FOMNI || id == FirmwareId.LOOM8,
    canPlayPhoneAudio = id == FirmwareId.MELODEE || id == FirmwareId.STOCK_V16 || id == FirmwareId.FM1_OPEN,
    hasKeyLights = id == FirmwareId.STOCK_V16,
    tips = emptyMap(),
    partChannels = if (id == FirmwareId.MELODEE) {
        mapOf(
            GroovePart.RHYTHM to 1,
            GroovePart.BASS to 2,
            GroovePart.LEAD to 3,
            GroovePart.DRUMS to 4,
        )
    } else {
        emptyMap()
    },
)
