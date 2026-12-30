package com.emilioeh.tomo.contracts

enum class FirmwareId { FOMNI, MELODEE, SLOOP, ORBIT, FELUCCA, LOOM8, JAN3000, STOCK_V15, STOCK_V16, FM1_OPEN, UNKNOWN }
enum class KeyStyle { PIANO, STRUM }
enum class PlaySurface { CHORDS_AND_RIBBON, SCALE_AND_DRUMS, THROWS_AND_SCENES }
enum class ChipSource { SET_BY_YOU, REPORTED }

data class KnobSpec(val id: String, val page: String, val slot: Int, val label: String, val live: Boolean)
data class ButtonSpec(val printed: String, val role: String)

data class FirmwareProfile(
    val id: FirmwareId,
    val displayName: String,
    val keyStyle: KeyStyle,
    val playSurface: PlaySurface,
    val pages: List<String>,
    val knobs: List<KnobSpec>,       // live = false: shown, but Tomo cannot turn it (FoMni-1)
    val buttons: List<ButtonSpec>,
    val whiteKeyLabels: List<String>, // 16
    val blackKeyLabels: List<String>, // 11
    val hasScreenReader: Boolean,
    val canPlayPhoneAudio: Boolean,  // duplex: Melodee, Stock V16, FM1 Open
    val hasKeyLights: Boolean,
    val tips: Map<String, String>,   // tip id to one plain line
    val partChannels: Map<GroovePart, Int> = emptyMap(), // 1-based MIDI channels; empty = no separate Groove parts
)
