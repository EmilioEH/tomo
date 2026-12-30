package com.emilioeh.tomo.audio.fx

import com.emilioeh.tomo.audio.EngineCommand

/** Everything there is to turn, each from 0 to 1. [id] is the name in saved jams; the screen has its own words. */
enum class FxKnob(val id: String, val start: Float) {
    /** In the middle it does nothing. Below it takes the bright part away, above it the dark part. */
    FILTER("filter", .5f),
    RESONANCE("resonance", 0f),
    WARMTH("warmth", 0f),
    PUNCH("compressor", 0f),
    ECHO("delay", 0f),
    ECHO_TIME("delayTime", EchoTime.DOTTED_EIGHTH.knob),
    SPACE("reverb", 0f),
}

enum class EchoTime(val beats: Double) {
    EIGHTH(.5), DOTTED_EIGHTH(.75), QUARTER(1.0), DOTTED_QUARTER(1.5), HALF(2.0);

    val knob: Float get() = ordinal / 4f

    companion object {
        fun of(knob: Float) = entries[(knob.coerceIn(0f, 1f) * 4 + .5f).toInt()]
    }
}

/** What one part can have for itself, beside what all of it has. */
val TRACK_KNOBS = listOf(FxKnob.WARMTH, FxKnob.ECHO, FxKnob.SPACE)

/** The name under which a part's own value is saved. [track] is 0 to 3, or [com.emilioeh.tomo.audio.tape.HIS_SOUNDS]. */
fun FxKnob.idOn(track: Int) = "track.$track.$id"

/** One of [TRACK_KNOBS] for what the phone plays of this part. */
data class SetTrackFx(val track: Int, val knob: FxKnob, val value: Float) : EngineCommand

data class SetFx(val knob: FxKnob, val value: Float) : EngineCommand

/** Five sounds to start from. */
enum class FxPreset(private val filter: Float, private val warmth: Float, private val punch: Float, private val echo: Float, private val time: EchoTime, private val space: Float) {
    CLEAN(.5f, 0f, 0f, 0f, EchoTime.DOTTED_EIGHTH, 0f),
    WARM_CASSETTE(.44f, .6f, .34f, 0f, EchoTime.EIGHTH, .18f),
    DREAMY_HARP(.5f, .15f, .15f, .34f, EchoTime.DOTTED_EIGHTH, .66f),
    DUB_ECHO(.42f, .35f, .3f, .72f, EchoTime.DOTTED_QUARTER, .3f),
    LO_FI_TOY(.66f, .85f, .6f, 0f, EchoTime.EIGHTH, .06f);

    val knobs: Map<FxKnob, Float> get() = mapOf(
        FxKnob.FILTER to filter, FxKnob.RESONANCE to if (this == LO_FI_TOY) .3f else 0f, FxKnob.WARMTH to warmth, FxKnob.PUNCH to punch,
        FxKnob.ECHO to echo, FxKnob.ECHO_TIME to time.knob, FxKnob.SPACE to space,
    )
}
