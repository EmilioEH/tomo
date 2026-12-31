package com.emilioeh.tomo.ui.being

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.round
import kotlin.math.sin

/**
 * Tomo's sense of time. One steady swing from side to side, a step on every beat and so once over and back in two. It keeps
 * going round smoothly whatever happens: a new tempo, a dragged tape or a jump in the song only makes it hurry or wait a
 * little until it fits again. It never goes back. The music says how big it is, and that changes over about a bar.
 */
class Sway {
    /** Counts the steps. On a whole number all weight is on one side, and on the next one it is on the other. */
    var at = 0.0
        private set

    /** How big it is, from 0 to 1. */
    var much = 0f
        private set
    private var growing = 0f

    /** Steps in a second. */
    private var pace = 1.6
    private var beatsInStep = 1
    private var owed = 0.0

    /** Goes on by [dt] seconds. [beat] is where the song is when he hears it, or below zero while no beat runs. */
    fun go(dt: Float, beat: Double, bpm: Double, energy: Float) {
        // Fast music gets one step in two beats, or it would only shake.
        if (bpm > 138) beatsInStep = 2 else if (bpm < 128) beatsInStep = 1
        var hurry: Double
        if (beat >= 0) {
            val own = bpm / 60 / beatsInStep
            pace += (own - pace) * (1 - exp(-dt * 3.0))
            // A touch behind the beat, because that is where it feels good.
            val off = (beat / beatsInStep - BEHIND_SECONDS * own - at - pace * dt + 1).mod(2.0) - 1
            if (much < TINY) at += off
            hurry = off * 2.2
            owed = 0.0
        } else {
            // It swings on by itself, and leans into what it hears.
            hurry = owed * 3
            owed -= hurry * dt
        }
        hurry = hurry.coerceIn(-.45 * pace, .6 * pace)
        at += (pace + hurry) * dt
        val to = if (beat >= 0) energy.coerceAtLeast(LEAST) else energy
        // Twice softened, so it neither starts nor ends with a jerk.
        growing += (to - growing) * (1 - exp(-dt * if (to > growing) 2.6f else 1.5f))
        much += (growing - much) * (1 - exp(-dt * 3f))
    }

    /** Something begins to sound. Without a beat to go by, the nearest step moves a little towards it. */
    fun hear(strong: Float) {
        val off = round(at) - at
        owed = (owed + off * .4 * strong).coerceIn(-.5, .5)
        pace = (pace * (1 + off * .1 * strong)).coerceIn(1.1, 1.9)
    }

    /** From -1, all on the left, to 1. It rests a moment on each side and flows through the middle. [late] is in steps. */
    fun side(late: Float): Float {
        val s = -cos((at - late).mod(2.0) * PI).toFloat()
        return s * (1.18f - .18f * s * s)
    }

    /** How heavy it stands: 1 right on each step and 0 in between. It sinks quicker than it comes up. */
    fun weight(late: Float): Float {
        val u = (at - late).mod(1.0)
        return (.5 + .5 * cos(2 * PI * (u + .05 * sin(2 * PI * u)))).toFloat()
    }

    /** A long, slow lean over eight steps. */
    fun drift(): Float = sin(at.mod(8.0) * PI / 4).toFloat()

    fun rest() {
        much = 0f
        growing = 0f
        owed = 0.0
    }

    val still get() = abs(much) < TINY

    private companion object {
        const val BEHIND_SECONDS = .045
        const val TINY = .03f

        /** A beat alone already moves it a little. */
        const val LEAST = .28f
    }
}
