package com.emilioeh.tomo.audio

import com.emilioeh.tomo.contracts.PlayGesture

sealed interface EngineCommand

/** 60 to 200. Anything else becomes the nearest of those. */
data class SetTempo(val bpm: Double) : EngineCommand

/** True starts at bar 1. */
data class SetRunning(val running: Boolean) : EngineCommand

data class SetMetronome(val on: Boolean) : EngineCommand

/** False fades held notes over 50 ms and keeps Tomo's own synth and drums quiet. */
data class SetPreviewAudible(val audible: Boolean) : EngineCommand

/** Which of Tomo's own sounds the next notes have. Notes that are sounding keep theirs, so it is safe while playing. */
data class SetSound(val sound: SoundCharacter) : EngineCommand

internal data class Perform(val gesture: PlayGesture) : EngineCommand
