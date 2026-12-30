package com.emilioeh.tomo.audio

import com.emilioeh.tomo.audio.sampler.SLOTS
import com.emilioeh.tomo.audio.sampler.SampleOff
import com.emilioeh.tomo.audio.sampler.SampleOn
import com.emilioeh.tomo.audio.sampler.SilenceSamples
import com.emilioeh.tomo.audio.tape.RecordSource
import com.emilioeh.tomo.contracts.Fm1KeyListener
import com.emilioeh.tomo.contracts.KeyStyle

/**
 * Routes incoming FM-1 key notes into the selected sample slot (C20).
 *
 * Called on the MIDI worker thread when armed: posts lock-free engine commands only and never
 * calls back into `Fm1Link`.
 */
class KeyRouter(
    private val engine: TomoAudioEngine,
    private val selectedSlot: () -> Int,
) : Fm1KeyListener {

    @Volatile
    private var armed: Boolean = false

    @Volatile
    private var savedSource: RecordSource = RecordSource.FM1_AND_SAMPLER

    val isArmed: Boolean
        get() = armed

    /** Arms routing, saves [currentSource], and returns [RecordSource.SAMPLER_ONLY]. */
    fun arm(currentSource: RecordSource): RecordSource {
        savedSource = currentSource
        armed = true
        return RecordSource.SAMPLER_ONLY
    }

    /** Disarms routing, silences held sample voices, and restores the saved [RecordSource]. */
    fun disarm(): RecordSource {
        armed = false
        engine.post(SilenceSamples)
        return savedSource
    }

    override fun onNote(channel: Int, note: Int, velocity: Int, nanos: Long) {
        if (!armed) return
        val slot = selectedSlot().coerceIn(0, SLOTS - 1)
        if (velocity > 0) {
            engine.post(SampleOn(slot, note, velocity))
        } else {
            engine.post(SampleOff(slot, note))
        }
    }

    override fun onReleaseAll() {
        engine.post(SilenceSamples)
    }
}

fun keyRoutingLabel(keyStyle: KeyStyle): String =
    if (keyStyle == KeyStyle.STRUM) "Strum it on the FM-1" else "FM-1 keys → sample"
