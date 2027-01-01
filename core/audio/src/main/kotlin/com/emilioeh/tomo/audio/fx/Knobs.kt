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
    DIRT("dirt", 0f),
    DIRT_KIND("dirtKind", DirtKind.CRUNCH.knob),

    /** Where a part stands, from 0 on the left to 1 on the right. Only parts have one, never all of it together. */
    PAN("pan", .5f);

    /** Where it does nothing on a part that never had it. */
    val atRest: Float get() = if (this == PAN) start else 0f
}

enum class EchoTime(val beats: Double) {
    EIGHTH(.5), DOTTED_EIGHTH(.75), QUARTER(1.0), DOTTED_QUARTER(1.5), HALF(2.0);

    val knob: Float get() = ordinal / 4f

    companion object {
        fun of(knob: Float) = entries[(knob.coerceIn(0f, 1f) * 4 + .5f).toInt()]
    }
}

/** What all of it has together. */
val WHOLE_KNOBS = FxKnob.entries - FxKnob.PAN

/** What one part can have for itself, beside what all of it has. Each from nothing to a lot. */
val TRACK_KNOBS = listOf(FxKnob.DIRT, FxKnob.WARMTH, FxKnob.ECHO, FxKnob.SPACE)

/** What can move by itself on one part. */
val TRACK_MOVES = TRACK_KNOBS + FxKnob.PAN

/** The same with what is chosen and not turned. Everything here belongs to the part and goes where it goes. */
val TRACK_FX = TRACK_MOVES + FxKnob.DIRT_KIND

/** These are chosen, so they do not go along with the jam. */
internal val CHOSEN = setOf(FxKnob.ECHO_TIME, FxKnob.DIRT_KIND)

/** The name under which a part's own value is saved. [track] is its number from 0 on. */
fun FxKnob.idOn(track: Int) = "track.$track.$id"

/** One of [TRACK_FX] for what the phone plays of this part. */
data class SetTrackFx(val track: Int, val knob: FxKnob, val value: Float) : EngineCommand

data class SetFx(val knob: FxKnob, val value: Float) : EngineCommand

/** Sounds to start from. */
enum class FxPreset(
    private val filter: Float, private val warmth: Float, private val punch: Float, private val echo: Float, private val time: EchoTime, private val space: Float,
    private val dirt: Float = 0f, private val kind: DirtKind = DirtKind.CRUNCH,
) {
    CLEAN(.5f, 0f, 0f, 0f, EchoTime.DOTTED_EIGHTH, 0f),
    WARM_CASSETTE(.44f, .6f, .34f, 0f, EchoTime.EIGHTH, .18f),
    DREAMY_HARP(.5f, .15f, .15f, .34f, EchoTime.DOTTED_EIGHTH, .66f),
    DUB_ECHO(.42f, .35f, .3f, .72f, EchoTime.DOTTED_QUARTER, .3f),
    LO_FI_TOY(.66f, .85f, .6f, 0f, EchoTime.EIGHTH, .06f),
    BLOWN_AMP(.48f, 0f, .1f, 0f, EchoTime.EIGHTH, .1f, dirt = .5f),
    OLD_GAME(.56f, 0f, .2f, 0f, EchoTime.EIGHTH, 0f, dirt = .6f, kind = DirtKind.CRUSHED);

    val knobs: Map<FxKnob, Float> get() = mapOf(
        FxKnob.FILTER to filter, FxKnob.RESONANCE to if (this == LO_FI_TOY) .3f else 0f, FxKnob.WARMTH to warmth, FxKnob.PUNCH to punch,
        FxKnob.ECHO to echo, FxKnob.ECHO_TIME to time.knob, FxKnob.SPACE to space,
        FxKnob.DIRT to dirt, FxKnob.DIRT_KIND to kind.knob,
    )
}
