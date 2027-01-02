package com.emilioeh.tomo.audio.tape

import com.emilioeh.tomo.audio.EngineCommand

/**
 * What his finger does to a track for as long as it is on it. With everything at rest the track sounds as it is, and nothing of
 * this is ever saved. It reaches what the phone plays: the notes of a track, its recording and its sounds.
 */
data class SetHeld(
    val track: Int,
    /** Below 0 it closes from above and gets muffled, above 0 from below and gets thin. 1 is all the way. */
    val filter: Float = 0f,
    /** In half steps. Drums have no pitch to bend. */
    val bend: Float = 0f,
    /** The drums heard last come again every so many beats, in place of the pattern. 0 is no roll. */
    val roll: Float = 0f,
) : EngineCommand

/** The same as [SetTrack], once the song gets to [beat] on the clock's count. At once while nothing plays. */
data class SetTrackAt(val track: Int, val volume: Float, val muted: Boolean, val beat: Double) : EngineCommand

/** Takes back a [SetTrackAt] that still waits. */
data class ForgetTrackAt(val track: Int) : EngineCommand

/** A mute, or the end of one, that waits for its bar. */
class WaitingMute(val muted: Boolean, val beat: Double) {
    /** Like [TakeTurn], a little before the bar, because what he played by hand may come early. */
    fun isDue(now: Double, bpm: Double): Boolean = now >= beat - EARLY_SECONDS * bpm / 60
}

internal const val EARLY_SECONDS = .045

/** A roll faster than this is a tone and no drum any more: 16 hits in a beat. */
internal const val FASTEST_ROLL = 1 / 16f
