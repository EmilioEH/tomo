package com.emilioeh.tomo.contracts

import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.Serializable

/** An instrument is one of Tomo's sounds that he shaped. A kit has its drums from several places. */
@Serializable enum class OwnKind { INSTRUMENT, KIT }

/**
 * A sound he made himself. Kept, it can be used in any jam. A jam has a copy of its own in `PartDoc.own`, where [id] and
 * [name] are empty as long as he has not kept it.
 */
@Serializable data class OwnSound(
    /** Names its folder, so it is always made by [idAt] and never from what he types. Two may have the same [name]. */
    val id: String = "",
    val kind: OwnKind = OwnKind.INSTRUMENT,
    val name: String = "",
    /** Which of the first five parts it is for. */
    val like: GroovePart,
    /** The built-in sound it began from, by its name in :core:audio. For a kit also what plays where a pad cannot be read. */
    val sound: String,
    /**
     * Only what he moved, each from 0 to 1: `bright`, `start`, `length`, `wobble`, `thick`, `slide`. For drums `tone`, `length`,
     * `pitch`, and `N.pitch` for drum N alone. Whoever reads it leaves alone what it does not know.
     */
    val shape: Map<String, Float> = emptyMap(),
    /** Its distortion, by the names in `SessionDoc.fx`. Only for one that is kept: in a jam it is the track's own, `track.N.dirt`. */
    val fx: Map<String, Float> = emptyMap(),
    /** Only for a kit. A drum without one is that of [sound]. */
    val pads: List<OwnPad> = emptyList(),
) {
    /** Without numbers that are none, and with all others where they may be. Whatever is read or written goes through this. */
    fun clean(): OwnSound = copy(shape = shape.clean(), fx = fx.clean(), pads = pads.map { it.copy(level = if (it.level.isFinite()) it.level.coerceIn(0f, OwnPad.LOUDEST) else 1f) })

    private fun Map<String, Float>.clean() = filterValues { it.isFinite() }.mapValues { (_, value) -> value.coerceIn(0f, 1f) }

    companion object {
        /** The [id] of one he keeps at [epochMs]. All are equally long, so that a later one also comes later in the alphabet. */
        fun idAt(epochMs: Long): String = "own-" + epochMs.toString().padStart(13, '0')
    }
}

/**
 * What one drum of his kit plays: drum [from] of the built-in [kit], or a [sample] of his as it was when he put it in. The
 * `pcm` of that names a sound beside the kit, and several pads may share one.
 */
@Serializable data class OwnPad(
    val drum: DrumVoice,
    val kit: String? = null,
    val from: DrumVoice? = null,
    val sample: SampleDoc? = null,
    val level: Float = 1f,
) {
    companion object {
        const val LOUDEST = 4f
    }
}

/** The sounds he keeps for any jam. */
interface OwnSoundStore {
    /** The newest first. One that this version of Tomo cannot read is left out, and stays on the phone as it is. */
    val all: Flow<List<OwnSound>>

    /** Under its id, in place of the one that is there. Of the sounds its pads need, only those that are new have to be in [pcm]. */
    suspend fun save(sound: OwnSound, pcm: Map<String, PcmSource> = emptyMap()): Result<Unit>

    /** The recordings that its pads need, by their names. What cannot be read is missing. */
    suspend fun pcm(id: String): Map<String, PcmSource>
    suspend fun delete(id: String): Result<Unit>
}
