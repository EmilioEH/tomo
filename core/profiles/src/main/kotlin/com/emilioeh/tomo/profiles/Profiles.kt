package com.emilioeh.tomo.profiles

import com.emilioeh.tomo.contracts.FirmwareId
import com.emilioeh.tomo.contracts.FirmwareProfile

/** Registry of built-in FM-1 firmware profiles. */
object Profiles {
    private val all: Map<FirmwareId, FirmwareProfile> = mapOf(
        FirmwareId.FOMNI to fomniProfile,
        FirmwareId.MELODEE to melodeeProfile,
        FirmwareId.SLOOP to sloopProfile,
        FirmwareId.ORBIT to orbitProfile,
        FirmwareId.FELUCCA to feluccaProfile,
        FirmwareId.LOOM8 to loom8Profile,
        FirmwareId.JAN3000 to jan3000Profile,
        FirmwareId.STOCK_V15 to stockV15Profile,
        FirmwareId.STOCK_V16 to stockV16Profile,
        FirmwareId.FM1_OPEN to fm1OpenProfile,
        FirmwareId.UNKNOWN to unknownProfile,
    )

    fun of(id: FirmwareId): FirmwareProfile = all.getValue(id)
}

internal val standardPianoWhiteKeys: List<String> = listOf(
    "F3", "G3", "A3", "B3", "C4", "D4", "E4", "F4",
    "G4", "A4", "B4", "C5", "D5", "E5", "F5", "G5",
)

internal val standardPianoBlackKeys: List<String> = listOf(
    "F#3", "G#3", "A#3", "C#4", "D#4", "F#4", "G#4", "A#4", "C#5", "D#5", "F#5",
)
