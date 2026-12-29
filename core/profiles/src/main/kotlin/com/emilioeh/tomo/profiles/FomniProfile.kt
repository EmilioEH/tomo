package com.emilioeh.tomo.profiles

import com.emilioeh.tomo.contracts.ButtonSpec
import com.emilioeh.tomo.contracts.FirmwareId
import com.emilioeh.tomo.contracts.FirmwareProfile
import com.emilioeh.tomo.contracts.KeyStyle
import com.emilioeh.tomo.contracts.KnobSpec
import com.emilioeh.tomo.contracts.PlaySurface

internal val fomniProfile = FirmwareProfile(
    id = FirmwareId.FOMNI,
    displayName = "FoMni-1",
    keyStyle = KeyStyle.STRUM,
    playSurface = PlaySurface.CHORDS_AND_RIBBON,
    pages = listOf("HOME", "SEQ", "FX", "SEL", "GLO"),
    knobs = listOf(
        KnobSpec("voice_1", "HOME", 0, "Shimmer", live = false),
        KnobSpec("voice_2", "HOME", 1, "Plain harp", live = false),
        KnobSpec("sustain", "HOME", 2, "Ring time", live = false),
        KnobSpec("chord_level", "HOME", 3, "Chords", live = false),
        KnobSpec("rhythm", "SEQ", 0, "Rhythm", live = false),
        KnobSpec("tempo", "SEQ", 1, "Tempo", live = false),
        KnobSpec("drums", "SEQ", 2, "Drums", live = false),
        KnobSpec("auto_bass", "SEQ", 3, "Auto bass", live = false),
        KnobSpec("reverb", "FX", 0, "Reverb", live = false),
        KnobSpec("space", "FX", 1, "Space", live = false),
        KnobSpec("width", "FX", 2, "Width", live = false),
        KnobSpec("chord_rev", "FX", 3, "Chord rev", live = false),
        KnobSpec("root", "SEL", 0, "Root", live = false),
        KnobSpec("type", "SEL", 1, "Type", live = false),
        KnobSpec("transpose", "SEL", 2, "Transpose", live = false),
        KnobSpec("octave", "SEL", 3, "Octave", live = false),
        KnobSpec("tune", "GLO", 0, "Tune", live = false),
        KnobSpec("midi_out", "GLO", 1, "MIDI out", live = false),
        KnobSpec("lights", "GLO", 2, "Lights", live = false),
        KnobSpec("strings", "GLO", 3, "Strings", live = false),
    ),
    buttons = listOf(
        ButtonSpec("FX", "Sound"),
        ButtonSpec("SEL", "Chords"),
        ButtonSpec("ENV", "Minor"),
        ButtonSpec("LFO", "+7th"),
        ButtonSpec("GLO", "Setup"),
        ButtonSpec("HOME", "Play"),
        ButtonSpec("ARP", "Hold"),
        ButtonSpec("SEQ", "Rhythm"),
        ButtonSpec("PLAY", "Drums"),
        ButtonSpec("REC", "Auto start"),
        ButtonSpec("OCT-", "Lower"),
        ButtonSpec("OCT+", "Higher"),
        ButtonSpec("MASTER", "Volume"),
        ButtonSpec("SELECT", "Tempo"),
        ButtonSpec("PRESETS", "Key"),
        ButtonSpec("ALGORITHM", "Rhythm"),
    ),
    whiteKeyLabels = List(16) { "Str ${it + 1}" },
    blackKeyLabels = listOf("F", "C", "G", "Dm", "Am", "Em", "G7", "E7", "D7", "Bb", "A7"),
    hasScreenReader = true,
    canPlayPhoneAudio = false,
    hasKeyLights = false,
    tips = mapOf(
        "MASTER" to "Keep MASTER above zero because turning it down also silences USB audio.",
        "MIDI out" to "GLO > MIDI out turns USB MIDI output on or off.",
        "Strings" to "GLO > Strings switches ringing strings between Ring and Follow.",
    ),
)
