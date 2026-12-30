package com.emilioeh.tomo.audio

import com.emilioeh.tomo.contracts.BeatClock
import com.emilioeh.tomo.contracts.PlayGesture

interface EngineCommand

/** 60 to 200. Anything else becomes the nearest of those. */
data class SetTempo(val bpm: Double) : EngineCommand

/** Keeps the beat going for the metronome or the drums. True starts at bar 1. The loops keep it going by themselves. */
data class SetRunning(val running: Boolean) : EngineCommand

data class SetMetronome(val on: Boolean) : EngineCommand

/** False fades held notes over 50 ms and keeps Tomo's own synth and drums quiet. */
data class SetPreviewAudible(val audible: Boolean) : EngineCommand

/** Which of Tomo's own sounds the next notes have. Notes that are sounding keep theirs, so it is safe while playing. */
data class SetSound(val sound: SoundCharacter) : EngineCommand

/** The FM-1's sound through the effects and out of the phone. Starts off. */
data class SetMonitor(val on: Boolean) : EngineCommand

/**
 * What the phone cannot say about its delays. [trimMs] is added to Android's estimate of the way out, and
 * [fm1HiddenMs] is how much older the FM-1's sound is than Android thinks.
 */
data class SetDelays(val trimMs: Int, val fm1HiddenMs: Double) : EngineCommand

/** The FM-1's clock to follow, over and over while following. Null goes back to Tomo's own tempo. */
data class Follow(val clock: BeatClock?) : EngineCommand

/** While following a clock that never said Start: bar 1 is at this moment, and the loops go. */
data class SyncBarOne(val nanos: Long) : EngineCommand

internal data class Perform(val gesture: PlayGesture) : EngineCommand

internal class StartFm1Bounce(val buffer: ShortArray, val totalFrames: Int) : EngineCommand

internal data object StopFm1Bounce : EngineCommand
