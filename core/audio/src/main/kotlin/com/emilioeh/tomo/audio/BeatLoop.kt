package com.emilioeh.tomo.audio

import com.emilioeh.tomo.contracts.DrumVoice
import kotlin.math.ceil

/** The beat behind the Drums button: two easy bars, over and over, tied to the [Transport]. Audio thread only. */
internal class BeatLoop {
    var on = false
        private set
    private var next = 0L // in eighths since bar 1

    /** Joins in at the next eighth, so it is on the beat wherever it starts. */
    fun start(transport: Transport) {
        on = true
        next = if (transport.running) ceil(transport.beatsIn * 2 - 1e-6).toLong() else 0
    }

    /** The transport goes back to bar 1. */
    fun restart() {
        next = 0
    }

    fun stop() {
        on = false
    }

    /** Plays what is due now and says how many frames there are until the next hit. */
    fun play(transport: Transport, drums: DrumVoices): Int {
        if (!on || !transport.running) return Int.MAX_VALUE
        while (true) {
            val wait = transport.framesUntil(next / 2.0)
            if (wait > 0) return wait
            val step = (next % STEPS).toInt()
            for (voice in LOUD.indices) if (LOUD[voice][step] > 0) drums.hit(VOICES[voice], LOUD[voice][step])
            next++
        }
    }

    private companion object {
        const val STEPS = 16
        val VOICES = DrumVoice.entries.toTypedArray()
        val LOUD = arrayOf(
            intArrayOf(100, 0, 0, 0, 92, 0, 0, 0, 100, 0, 0, 0, 92, 84, 0, 0), // kick
            intArrayOf(0, 0, 78, 0, 0, 0, 78, 0, 0, 0, 78, 0, 0, 0, 70, 0), // snare
            intArrayOf(58, 38, 52, 38, 58, 38, 52, 38, 58, 38, 52, 38, 58, 38, 52, 44), // hat
            intArrayOf(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 72, 0), // clap
        )
    }
}
