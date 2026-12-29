package com.emilioeh.tomo.profiles

import com.emilioeh.tomo.contracts.FirmwareId
import com.emilioeh.tomo.contracts.KnobSpec
import kotlin.math.roundToInt

/** One knob Tomo can turn: which controller number it is, and how far that firmware lets it go. */
internal data class KnobControl(
    val id: String,
    val page: String,
    val label: String,
    val cc: Int,
    val max: Int = 127,
    val isSwitch: Boolean = false,
) {
    /** The byte to send for a place from 0 to 1. Scaling as in the brief, Section 4.5. */
    fun valueAt(position: Float): Int {
        val place = if (position.isNaN()) 0 else (position.coerceIn(0f, 1f) * 127f).roundToInt()
        return if (isSwitch) (if (place >= 64) max else 0) else (place * max + 63) / 127
    }
}

internal fun knobControlsFor(id: FirmwareId): List<KnobControl> = when (id) {
    FirmwareId.MELODEE -> MELODEE_KNOBS
    FirmwareId.SLOOP, FirmwareId.ORBIT, FirmwareId.FELUCCA, FirmwareId.JAN3000 -> FELUCCA_FAMILY_KNOBS
    FirmwareId.STOCK_V15 -> stockEffectKnobs(firstCc = 0)
    FirmwareId.STOCK_V16 -> stockEffectKnobs(firstCc = 70)
    FirmwareId.FM1_OPEN -> FM1_OPEN_KNOBS
    FirmwareId.FOMNI, FirmwareId.LOOM8, FirmwareId.UNKNOWN -> emptyList()
}

/** The same knobs for the screen: four to a page, in order. */
internal fun List<KnobControl>.asSpecs(): List<KnobSpec> = groupBy { it.page }.flatMap { (page, knobs) ->
    knobs.mapIndexed { slot, knob -> KnobSpec(knob.id, page, slot, knob.label, live = true) }
}

internal fun List<KnobControl>.pageNames(): List<String> = map { it.page }.distinct()

/** Melodee's own map: `midi_control.c`, `midi_parameter()` and `midi_control()`. Effects sends do nothing there. */
private val MELODEE_KNOBS = listOf(
    KnobControl("cutoff", "HOME", "Filter Cutoff", 74),
    KnobControl("resonance", "HOME", "Resonance", 71),
    KnobControl("level", "HOME", "Track Level", 7),
    KnobControl("pan", "HOME", "Pan", 10),
    KnobControl("attack", "ENV", "Attack", 73),
    KnobControl("decay", "ENV", "Decay", 75),
    KnobControl("release", "ENV", "Release", 72),
    KnobControl("mod", "ENV", "Mod Wheel", 1),
)

/** `MIDI_CC_MAP` in the SLOOP, ORBIT, JAN3000 and Felucca sources: the same eleven numbers in all four, plus the pedal. */
private val FELUCCA_FAMILY_KNOBS = listOf(
    KnobControl("cutoff", "SOUND", "Filter Cutoff", 74),
    KnobControl("resonance", "SOUND", "Resonance", 71),
    KnobControl("glide", "SOUND", "Glide", 5),
    KnobControl("chorus", "SOUND", "Chorus Send", 93),
    KnobControl("attack", "SHAPE", "Attack", 73),
    KnobControl("decay", "SHAPE", "Decay", 75),
    KnobControl("release", "SHAPE", "Release", 72),
    KnobControl("pedal", "SHAPE", "Sustain Pedal", 64, isSwitch = true),
    KnobControl("level", "MIX", "Track Level", 7),
    KnobControl("pan", "MIX", "Pan", 10),
    KnobControl("reverb", "MIX", "Reverb Send", 91),
    KnobControl("delay", "MIX", "Delay Send", 94),
)

/** Track numbers work on every sound; the `SOUND` page only on sounds that have that part (brief, Section 4.6). */
private val FM1_OPEN_KNOBS = listOf(
    KnobControl("level", "HOME", "Track Level", 7),
    KnobControl("pan", "HOME", "Pan", 10),
    KnobControl("expr", "HOME", "Expression", 11),
    KnobControl("reverb", "HOME", "Reverb Send", 91),
    KnobControl("cutoff", "SOUND", "Cutoff / Brightness", 74),
    KnobControl("resonance", "SOUND", "Resonance", 71),
    KnobControl("decay", "SOUND", "Decay", 75),
    KnobControl("release", "SOUND", "Release", 72),
)

/** The 24 effect numbers of the stock firmwares. Their limits differ, and more than the limit is not safe to send. */
private fun stockEffectKnobs(firstCc: Int): List<KnobControl> {
    val effects = listOf(
        "Filter" to listOf("type" to 2, "cutoff" to 107, "q" to 10),
        "Reverb" to listOf("type" to 2, "decay" to 100, "mix" to 100),
        "Delay" to listOf("decay" to 100, "rate" to 100, "mix" to 100),
        "Distortion" to listOf("gain" to 100, "tone" to 100, "level" to 100),
        "Chorus" to listOf("freq" to 100, "depth" to 100, "mix" to 100),
        "Phaser" to listOf("freq" to 100, "depth" to 100, "mix" to 100),
    )
    return effects.flatMapIndexed { index, (effect, knobs) ->
        val base = firstCc + index * 4
        val key = effect.lowercase()
        listOf(KnobControl("${key}_on", effect.uppercase(), "$effect On/Off", base, max = 1, isSwitch = true)) +
            knobs.mapIndexed { i, (name, max) ->
                KnobControl("${key}_$name", effect.uppercase(), "$effect ${name.replaceFirstChar(Char::uppercase)}", base + 1 + i, max)
            }
    }
}
