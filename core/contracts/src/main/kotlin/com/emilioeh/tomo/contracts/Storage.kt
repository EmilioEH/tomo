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
/** What he wrote about a song. Null [artist] is his usual name, from [TomoSettings.artist]. The [note] is for him alone and never leaves Tomo. */
@Serializable data class SongAbout(val artist: String? = null, val note: String? = null)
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
    val about: SongAbout? = null, // null: nothing written
    val draftId: String? = null, // only in his last song, which was never saved: the id it gets then, so that its recordings find it
)
/** What the list of songs shows. It is worked out from the song, never saved. */
data class SessionSummary(
    val id: String, val name: String, val savedAtEpochMs: Long,
    val bpm: Double = 0.0, val key: JamKey? = null, val seconds: Int = 0,
    val tracks: List<GroovePart> = emptyList(), // what each track with something in it is like: one of the first five, in their order
    val artist: String? = null, val note: String? = null,
)
fun SessionDoc.summary(): SessionSummary {
    val kinds = GroovePart.entries.mapNotNull { part ->
        val doc = groove?.parts?.firstOrNull { it.part == part }
        val has = tracks.any { it.index == part.ordinal && it.pcm != null } || doc?.patterns.orEmpty().any { it.takes.isNotEmpty() }
        if (has) doc?.like ?: part.takeIf { it <= GroovePart.SAMPLES } ?: GroovePart.SAMPLES else null
    }
    val rounds = maxOf(1, groove?.song.orEmpty().size)
    val seconds = if (bpm > 0) (loopBars * 4 * 60.0 / bpm * rounds).toInt() else 0
    return SessionSummary(id, name, savedAtEpochMs, bpm, groove?.key, seconds, kinds, about?.artist, about?.note)
}
/** What belongs to one finished recording, beside its sound. Without a [name] of its own it is called like its song. */
@Serializable data class RecordingDoc(
    val name: String? = null, val artist: String? = null, val note: String? = null,
    val live: Boolean = true, // he played it; false: Tomo mixed it
    val songId: String? = null, val songName: String? = null, // as it was then
    val bpm: Double = 0.0, val key: JamKey? = null, val tracks: List<GroovePart> = emptyList(),
)
class LoadedSession(val doc: SessionDoc, val pcm: Map<String, PcmSource>)

interface SessionStore {
    val sessions: Flow<List<SessionSummary>>
    suspend fun save(doc: SessionDoc, pcm: Map<String, PcmSource>): Result<Unit>
    suspend fun load(id: String): Result<LoadedSession>
    /** Another name or other words for a song that is saved. Its music stays as it is. */
    suspend fun describe(id: String, name: String, about: SongAbout?): Result<Unit> = load(id).mapCatching { save(it.doc.copy(name = name, about = about), it.pcm).getOrThrow() }
    suspend fun delete(id: String): Result<Unit>
}

data class ExportedWav(val contentUri: String, val fileName: String, val type: String = SoundFile.WAV.type)
/** [M4A] is much smaller, and [WAV] is exactly what was heard. */
enum class SoundFile(val type: String) { M4A("audio/mp4"), WAV("audio/x-wav") }
/** What other apps read inside the file. */
class FileWords(val title: String, val artist: String = "", val coverJpeg: ByteArray? = null)
interface WavExporter {
    suspend fun export(words: FileWords, mix: PcmSource, file: SoundFile = SoundFile.WAV): Result<ExportedWav>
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
    val artist: String = "", // what he calls himself on his songs
)
interface SettingsStore {
    val settings: Flow<TomoSettings>
    suspend fun update(change: (TomoSettings) -> TomoSettings)
}
