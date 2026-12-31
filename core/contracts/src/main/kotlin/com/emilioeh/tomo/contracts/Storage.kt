package com.emilioeh.tomo.contracts

import java.nio.ShortBuffer
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.Serializable

/**
 * 16-bit, 48 kHz, interleaved. Must not change while someone is reading it.
 *
 * [read] puts whole frames into `dest` starting at its position, and moves the position past them.
 * It returns how many frames it gave: fewer than asked at the end or when `dest` is nearly full, 0 when there are none.
 */
interface PcmSource {
    val channels: Int
    val frames: Int
    fun read(startFrame: Int, dest: ShortBuffer, frameCount: Int): Int
}

@Serializable data class TrackDoc(val index: Int, val pcm: String?, val bars: Int, val recordedBpm: Double, val volume: Float, val muted: Boolean)
@Serializable enum class SampleMode { ONE_SHOT, LOOP, GATE }
@Serializable data class SampleDoc(
    val slot: Int, val name: String, val pcm: String, val startFrame: Int, val endFrame: Int, val mode: SampleMode, val reversed: Boolean, val normalized: Boolean,
    val pitchCents: Int = 0, // how much higher he hears it than it was recorded, a hundred for each half step
    val keepsLength: Boolean = false, // higher or lower it is still as long as it was, not like a tape
)
/**
 * A knob or slider that he moved while the jam went round. [what] is its name in `SessionDoc.fx`, or `level.N` for the loudness of
 * track N. [values] go evenly around [bars] bars and are from 0 to 1; a negative one is where he did not touch it.
 */
@Serializable data class MoveDoc(val what: String, val bars: Int, val values: List<Float>)
@Serializable data class SessionDoc(
    val schemaVersion: Int = 1,
    val id: String,
    val name: String,
    val savedAtEpochMs: Long,
    val bpm: Double,
    val loopBars: Int,
    val tracks: List<TrackDoc>,
    val samples: List<SampleDoc>,
    val fx: Map<String, Float>,
    val groove: GrooveDoc? = null, // null: saved before Groove, or nothing but recordings
    val moves: List<MoveDoc> = emptyList(),
)
data class SessionSummary(val id: String, val name: String, val savedAtEpochMs: Long)
class LoadedSession(val doc: SessionDoc, val pcm: Map<String, PcmSource>)

interface SessionStore {
    val sessions: Flow<List<SessionSummary>>
    suspend fun save(doc: SessionDoc, pcm: Map<String, PcmSource>): Result<Unit>
    suspend fun load(id: String): Result<LoadedSession>
    suspend fun delete(id: String): Result<Unit>
}

data class ExportedWav(val contentUri: String, val fileName: String)
interface WavExporter {
    suspend fun export(title: String, mix: PcmSource): Result<ExportedWav>
}

@Serializable enum class OutputRoute { SPEAKER, FM1_RETURN, BLUETOOTH, OTHER }
@Serializable data class XyPreset(val name: String, val xKnobId: String, val yKnobId: String)
@Serializable data class TomoSettings(
    val flashChip: String = "UC25HQ80",
    val firmwareByUsbName: Map<String, String> = emptyMap(), // FirmwareId names
    val delayTrimMs: Map<OutputRoute, Int> = emptyMap(),
    val xyPresets: Map<String, List<XyPreset>> = emptyMap(), // by FirmwareId name
    val sampleKeysChannel: Int = 1,
    val previewSound: String = "SOFT_PIANO", // a SoundCharacter name from :core:audio
    val tracksHidden: Boolean = false, // the bar with the tracks is put away
)
interface SettingsStore {
    val settings: Flow<TomoSettings>
    suspend fun update(change: (TomoSettings) -> TomoSettings)
}
