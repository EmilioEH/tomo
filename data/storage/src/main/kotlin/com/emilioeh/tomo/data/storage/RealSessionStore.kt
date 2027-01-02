package com.emilioeh.tomo.data.storage

import com.emilioeh.tomo.contracts.ChordQuality
import com.emilioeh.tomo.contracts.GroovePart
import com.emilioeh.tomo.contracts.LoadedSession
import com.emilioeh.tomo.contracts.PcmSource
import com.emilioeh.tomo.contracts.SessionDoc
import com.emilioeh.tomo.contracts.SessionStore
import com.emilioeh.tomo.contracts.SessionSummary
import com.emilioeh.tomo.contracts.SongAbout
import com.emilioeh.tomo.contracts.summary
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.OutputStream
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive

data class LoadWarning(
    val sessionId: String,
    val missingKeys: List<String>,
    val message: String,
)

class StorageException(message: String, cause: Throwable? = null) : IOException(message, cause)

class UnsupportedSchemaException(message: String) : IOException(message)

internal sealed interface SaveStep {
    data object AfterCreateTempDir : SaveStep
    data class AfterWriteWav(val key: String) : SaveStep
    data object AfterWriteJson : SaveStep
    data object AfterWriteCommitMarker : SaveStep
    data object AfterMoveOldToBackup : SaveStep
    data object AfterMoveTempToLive : SaveStep
    data object AfterDeleteCommitMarker : SaveStep
    data object AfterDeleteBackup : SaveStep
}

/**
 * Atomic, crash-recoverable session store under `<sessionsDir>/<id>/`.
 *
 * Each save writes WAVs and `session.json` into `<id>.tmp/`, writes a `.commit` marker,
 * moves any existing `<id>` to `<id>.bak`, swaps `<id>.tmp` into `<id>`, then cleans up
 * `.commit` and `<id>.bak`. On startup, incomplete swaps are finished (when `<id>.tmp/.commit`
 * exists) or undone (restoring `<id>.bak`).
 */
class RealSessionStore internal constructor(
    private val sessionsDir: File,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val onSaveStep: (SaveStep) -> Unit = {},
    private val openOutputStream: (File) -> OutputStream = { FileOutputStream(it) },
) : SessionStore {
    constructor(
        sessionsDir: File,
        ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    ) : this(sessionsDir, ioDispatcher, {}, { FileOutputStream(it) })

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = true
    }

    private val mutex = Mutex()
    /** By their id. Null until the folders were looked at, which happens the first time someone asks, and never on the caller's thread. */
    private val _sessions = MutableStateFlow<Map<String, SessionSummary>?>(null)
    override val sessions: Flow<List<SessionSummary>> = flow {
        mutex.withLock { withContext(ioDispatcher) { look() } }
        emitAll(_sessions.filterNotNull().map { all -> all.values.sortedByDescending { it.savedAtEpochMs } })
    }.distinctUntilChanged()

    private val _lastLoadWarning = MutableStateFlow<LoadWarning?>(null)
    val lastLoadWarning: StateFlow<LoadWarning?> = _lastLoadWarning.asStateFlow()

    private fun look() {
        if (_sessions.value != null) return
        recoverIncompleteSwaps()
        _sessions.value = scanSessions()
    }

    override suspend fun save(doc: SessionDoc, pcm: Map<String, PcmSource>): Result<Unit> =
        mutex.withLock {
            withContext(ioDispatcher) {
                look()
                val liveDir: File
                try {
                    liveDir = resolveSessionDir(doc.id)
                    validatePcmKeys(pcm.keys)
                    validatePcmKeys(doc.tracks.mapNotNull { it.pcm })
                    validatePcmKeys(doc.samples.map { it.pcm })
                    validatePcmKeys(padsOf(doc))
                } catch (e: IllegalArgumentException) {
                    return@withContext Result.failure(e)
                }

                val tmpDir = File(sessionsDir, "${doc.id}$TMP_SUFFIX")
                val bakDir = File(sessionsDir, "${doc.id}$BAK_SUFFIX")
                val hadOld = liveDir.exists()
                var movedOldToBackup = false

                try {
                    if (!sessionsDir.exists() && !sessionsDir.mkdirs() && !sessionsDir.exists()) {
                        throw IOException("Could not create sessions folder.")
                    }
                    if (tmpDir.exists()) tmpDir.deleteRecursively()
                    if (!tmpDir.mkdirs()) {
                        throw IOException("Could not create temporary save folder.")
                    }
                    onSaveStep(SaveStep.AfterCreateTempDir)

                    for ((key, source) in pcm.entries.sortedBy { it.key }) {
                        val wavFile = File(tmpDir, pcmFileName(key))
                        openOutputStream(wavFile).use { out ->
                            WavFile.write(source, out)
                            out.flush()
                            (out as? FileOutputStream)?.fd?.sync()
                        }
                        onSaveStep(SaveStep.AfterWriteWav(key))
                    }

                    val docToWrite = doc.clean().copy(
                        schemaVersion = maxOf(doc.schemaVersion, versionFor(doc)),
                    )
                    val jsonFile = File(tmpDir, SESSION_JSON)
                    val jsonBytes = json.encodeToString(SessionDoc.serializer(), docToWrite).toByteArray(Charsets.UTF_8)
                    openOutputStream(jsonFile).use { out ->
                        out.write(jsonBytes)
                        out.flush()
                        (out as? FileOutputStream)?.fd?.sync()
                    }
                    onSaveStep(SaveStep.AfterWriteJson)

                    val commitFile = File(tmpDir, COMMIT_MARKER)
                    openOutputStream(commitFile).use { out ->
                        out.write(byteArrayOf(1))
                        out.flush()
                        (out as? FileOutputStream)?.fd?.sync()
                    }
                    onSaveStep(SaveStep.AfterWriteCommitMarker)

                    if (liveDir.exists()) {
                        if (bakDir.exists()) bakDir.deleteRecursively()
                        moveDirAtomically(liveDir, bakDir)
                        movedOldToBackup = true
                        onSaveStep(SaveStep.AfterMoveOldToBackup)
                    }

                    moveDirAtomically(tmpDir, liveDir)
                    onSaveStep(SaveStep.AfterMoveTempToLive)

                    File(liveDir, COMMIT_MARKER).delete()
                    onSaveStep(SaveStep.AfterDeleteCommitMarker)

                    if (bakDir.exists()) {
                        bakDir.deleteRecursively()
                    }
                    onSaveStep(SaveStep.AfterDeleteBackup)

                    if (doc.id != LAST_JAM_ID) _sessions.update { it.orEmpty() + (doc.id to doc.summary()) }
                    Result.success(Unit)
                } catch (e: Exception) {
                    // Catch Exception (not Error) so simulated process-kill Errors preserve crash state.
                    if (tmpDir.exists()) tmpDir.deleteRecursively()
                    if (movedOldToBackup && !liveDir.exists() && bakDir.exists()) {
                        runCatching { moveDirAtomically(bakDir, liveDir) }
                    }
                    if (e is IllegalArgumentException) {
                        return@withContext Result.failure(e)
                    }
                    val message = buildSaveFailureMessage(e, hadOld)
                    Result.failure(StorageException(message, e))
                }
            }
        }

    override suspend fun load(id: String): Result<LoadedSession> =
        mutex.withLock {
            withContext(ioDispatcher) {
                look()
                val liveDir = try {
                    resolveSessionDir(id)
                } catch (e: IllegalArgumentException) {
                    return@withContext Result.failure(e)
                }

                val sessionFile = File(liveDir, SESSION_JSON)
                if (!liveDir.isDirectory || !sessionFile.isFile) {
                    return@withContext Result.failure(
                        NoSuchElementException("There is no saved song called $id."),
                    )
                }

                try {
                    val rawJson = sessionFile.readText(Charsets.UTF_8)
                    val rootObj = json.parseToJsonElement(rawJson) as? JsonObject
                        ?: return@withContext Result.failure(
                            StorageException("Could not read this saved song."),
                        )
                    val schemaVersion = rootObj["schemaVersion"]?.jsonPrimitive?.intOrNull ?: 1
                    if (schemaVersion > CURRENT_SCHEMA_VERSION) {
                        return@withContext Result.failure(
                            UnsupportedSchemaException(
                                "This song was saved by a newer version of Tomo (version $schemaVersion) and cannot be opened here.",
                            ),
                        )
                    }

                    val doc = json.decodeFromJsonElement(SessionDoc.serializer(), rootObj).clean()
                    val referencedKeys = (doc.tracks.mapNotNull { it.pcm } + doc.samples.map { it.pcm } + padsOf(doc)).distinct()
                    validatePcmKeys(referencedKeys)

                    val loadedPcm = LinkedHashMap<String, PcmSource>()
                    val handledFileNames = HashSet<String>()
                    val missingKeys = mutableListOf<String>()
                    val details = mutableListOf<String>()

                    for (key in referencedKeys) {
                        val fileName = pcmFileName(key)
                        handledFileNames += fileName
                        val wavFile = File(liveDir, fileName)
                        if (!wavFile.isFile) {
                            missingKeys += key
                            details += "$key (missing)"
                            continue
                        }
                        try {
                            loadedPcm[key] = WavFile.readToDirectBuffer(wavFile)
                        } catch (_: IOException) {
                            missingKeys += key
                            details += "$key (incomplete)"
                        }
                    }

                    val extraWavs = liveDir.listFiles()
                        ?.filter { it.isFile && it.extension.equals("wav", ignoreCase = true) && it.name !in handledFileNames }
                        ?.sortedBy { it.name }
                        .orEmpty()
                    for (extra in extraWavs) {
                        val key = extra.nameWithoutExtension
                        if (!VALID_PCM_KEY.matches(key)) continue
                        try {
                            loadedPcm[key] = WavFile.readToDirectBuffer(extra)
                        } catch (_: IOException) {
                            missingKeys += key
                            details += "$key (incomplete)"
                        }
                    }

                    _lastLoadWarning.value = if (missingKeys.isNotEmpty()) {
                        LoadWarning(
                            sessionId = id,
                            missingKeys = missingKeys.toList(),
                            message = "Some audio files could not be loaded: ${details.joinToString(", ")}.",
                        )
                    } else {
                        null
                    }
                    Result.success(LoadedSession(doc, loadedPcm))
                } catch (e: UnsupportedSchemaException) {
                    Result.failure(e)
                } catch (e: IllegalArgumentException) {
                    Result.failure(e)
                } catch (e: Exception) {
                    Result.failure(StorageException("Could not open this saved song.", e))
                }
            }
        }

    /** Writes only the words, whole and beside the old ones, and then swaps them. */
    override suspend fun describe(id: String, name: String, about: SongAbout?): Result<Unit> =
        mutex.withLock {
            withContext(ioDispatcher) {
                look()
                val fresh: File
                try {
                    val file = File(resolveSessionDir(id), SESSION_JSON)
                    if (!file.isFile) return@withContext Result.failure(NoSuchElementException("There is no saved song called $id."))
                    fresh = File(file.path + ".new")
                    val old = json.parseToJsonElement(file.readText(Charsets.UTF_8)) as? JsonObject ?: throw IOException("not a song")
                    if ((old["schemaVersion"]?.jsonPrimitive?.intOrNull ?: 1) > CURRENT_SCHEMA_VERSION) throw UnsupportedSchemaException("This song was saved by a newer version of Tomo and cannot be changed here.")
                    val doc = json.decodeFromJsonElement(SessionDoc.serializer(), old).copy(name = name, about = about).let { it.copy(schemaVersion = maxOf(it.schemaVersion, versionFor(it))) }
                    try {
                        openOutputStream(fresh).use { out ->
                            out.write(json.encodeToString(SessionDoc.serializer(), doc).toByteArray(Charsets.UTF_8))
                            out.flush()
                            (out as? FileOutputStream)?.fd?.sync()
                        }
                        moveDirAtomically(fresh, file)
                    } finally {
                        fresh.delete()
                    }
                    _sessions.update { it.orEmpty() + (id to doc.summary()) }
                    Result.success(Unit)
                } catch (e: UnsupportedSchemaException) {
                    Result.failure(e)
                } catch (e: IllegalArgumentException) {
                    Result.failure(e)
                } catch (e: IOException) {
                    Result.failure(StorageException(buildSaveFailureMessage(e, hadOld = true), e))
                }
            }
        }

    override suspend fun delete(id: String): Result<Unit> =
        mutex.withLock {
            withContext(ioDispatcher) {
                look()
                val liveDir = try {
                    resolveSessionDir(id)
                } catch (e: IllegalArgumentException) {
                    return@withContext Result.failure(e)
                }
                if (liveDir.exists()) {
                    val delDir = File(sessionsDir, "$id$DEL_SUFFIX")
                    runCatching {
                        if (delDir.exists()) delDir.deleteRecursively()
                        moveDirAtomically(liveDir, delDir)
                        delDir.deleteRecursively()
                    }.onFailure {
                        liveDir.deleteRecursively()
                    }
                }
                _sessions.update { it.orEmpty() - id }
                Result.success(Unit)
            }
        }

    private fun recoverIncompleteSwaps() {
        if (!sessionsDir.isDirectory) return
        val entries = sessionsDir.listFiles() ?: return

        val baseIds = LinkedHashSet<String>()
        for (entry in entries) {
            val name = entry.name
            when {
                name.endsWith(DEL_SUFFIX) -> entry.deleteRecursively()
                name.endsWith(TMP_SUFFIX) -> {
                    val base = name.removeSuffix(TMP_SUFFIX)
                    if (VALID_ID.matches(base)) baseIds += base
                }
                name.endsWith(BAK_SUFFIX) -> {
                    val base = name.removeSuffix(BAK_SUFFIX)
                    if (VALID_ID.matches(base)) baseIds += base
                }
                entry.isDirectory && VALID_ID.matches(name) -> baseIds += name
            }
        }

        for (id in baseIds) {
            val live = File(sessionsDir, id)
            val tmp = File(sessionsDir, "$id$TMP_SUFFIX")
            val bak = File(sessionsDir, "$id$BAK_SUFFIX")
            val tmpCommit = File(tmp, COMMIT_MARKER)
            val liveCommit = File(live, COMMIT_MARKER)

            if (!live.exists()) {
                when {
                    tmp.isDirectory && tmpCommit.exists() -> {
                        runCatching {
                            moveDirAtomically(tmp, live)
                            liveCommit.delete()
                            if (bak.exists()) bak.deleteRecursively()
                        }
                    }
                    bak.isDirectory -> {
                        runCatching {
                            moveDirAtomically(bak, live)
                            if (tmp.exists()) tmp.deleteRecursively()
                        }
                    }
                    tmp.exists() -> tmp.deleteRecursively()
                }
            } else {
                if (liveCommit.exists()) liveCommit.delete()
                if (bak.exists()) bak.deleteRecursively()
                if (tmp.exists()) tmp.deleteRecursively()
            }
        }
    }

    private fun scanSessions(): Map<String, SessionSummary> {
        if (!sessionsDir.isDirectory) return emptyMap()
        val entries = sessionsDir.listFiles() ?: return emptyMap()
        val out = mutableListOf<SessionSummary>()
        for (entry in entries) {
            if (!entry.isDirectory) continue
            val name = entry.name
            if (name.endsWith(TMP_SUFFIX) || name.endsWith(BAK_SUFFIX) || name.endsWith(DEL_SUFFIX)) continue
            if (name == LAST_JAM_ID || !VALID_ID.matches(name)) continue
            val sessionFile = File(entry, SESSION_JSON)
            if (!sessionFile.isFile) continue
            val summary = runCatching {
                val rootObj = json.parseToJsonElement(sessionFile.readText(Charsets.UTF_8)) as? JsonObject ?: return@runCatching null
                val schemaVersion = rootObj["schemaVersion"]?.jsonPrimitive?.intOrNull ?: 1
                if (schemaVersion > CURRENT_SCHEMA_VERSION) return@runCatching null
                json.decodeFromJsonElement(SessionDoc.serializer(), rootObj).summary()
            }.getOrNull()
            if (summary != null) {
                out += summary
            }
        }
        return out.associateBy { it.id }
    }

    private fun resolveSessionDir(id: String): File {
        if (!VALID_ID.matches(id)) {
            throw IllegalArgumentException("Invalid session id.")
        }
        val dir = File(sessionsDir, id)
        if (dir.canonicalFile.parentFile != sessionsDir.canonicalFile) {
            throw IllegalArgumentException("Invalid session id.")
        }
        return dir
    }

    private fun validatePcmKeys(keys: Collection<String>) {
        for (key in keys) {
            if (!VALID_PCM_KEY.matches(key)) {
                throw IllegalArgumentException("Invalid audio key: $key")
            }
        }
    }

    private fun SessionDoc.clean() = if (groove?.parts.orEmpty().none { it.own != null }) this else copy(groove = groove?.let { all -> all.copy(parts = all.parts.map { it.copy(own = it.own?.clean()) }) })

    /** The recordings of his that lie in the kits of the jam. */
    private fun padsOf(doc: SessionDoc): List<String> = doc.groove?.parts.orEmpty().flatMap { it.own?.pads.orEmpty() }.mapNotNull { it.sample?.pcm }

    private fun pcmFileName(key: String): String =
        if (key.endsWith(".wav", ignoreCase = true)) key else "$key.wav"

    private fun moveDirAtomically(src: File, dst: File) {
        try {
            Files.move(src.toPath(), dst.toPath(), StandardCopyOption.ATOMIC_MOVE)
        } catch (_: AtomicMoveNotSupportedException) {
            Files.move(src.toPath(), dst.toPath())
        }
    }

    private fun buildSaveFailureMessage(error: Exception, hadOld: Boolean): String {
        val full = isDiskFullError(error)
        return when {
            full && hadOld -> "Could not save the song because storage is full. Your older saved song is still safe."
            full -> "Could not save the song because storage is full."
            hadOld -> "Could not save the song. Your older saved song is still safe."
            else -> "Could not save the song."
        }
    }

    companion object {
        /** 1 has recordings only, 2 has Groove, 3 has more than four tracks or eight sounds, 4 has chord flavors, tracks that follow, or recorded moves, 5 has a track with another step size or octave, or another amount of swing, 6 has a song, 7 has distortion or a sound he made himself, 8 has a track with a name of his own or a sound that he moved up or down, 9 has a progression or chords that may leave the key, 10 has a drum kit he put together himself, 11 has an artist or a note, 12 has a track that stands left or right, 13 has a track with Quantize. */
        const val CURRENT_SCHEMA_VERSION: Int = 13
        const val LAST_JAM_ID: String = "last-jam"

        /** The oldest version that knows all of [doc]. An older build then says so, and never opens a part of it. */
        private fun versionFor(doc: SessionDoc): Int {
            val parts = doc.groove?.parts.orEmpty()
            val moreThanBefore = doc.tracks.any { it.index > GroovePart.LEAD.ordinal } || doc.samples.any { it.slot >= 8 } ||
                parts.any { part ->
                    part.part > GroovePart.LEAD || part.like != null ||
                        part.patterns.any { pattern -> pattern.takes.any { take -> take.notes.any { it.sound != null } } }
                }
            val movesAlong = (doc.fx["chords.follow"] ?: 0f) > 0 || doc.moves.isNotEmpty() ||
                parts.any { part -> part.patterns.any { pattern -> pattern.takes.any { take -> take.notes.any { (it.chord ?: ChordQuality.MAJOR) > ChordQuality.MINOR_SEVENTH } } } }
            // A track that he quantized. An older build would play it as it was played, and forget about it when he saves.
            if (parts.any { it.quantize != null }) return 13
            // A track that stands left or right. An older build would play it in the middle, and forget about it when he saves.
            if (doc.fx.any { (what, value) -> isPlace(what) && value != MIDDLE } || doc.moves.any { isPlace(it.what) }) return 12
            if (doc.about?.let { it.artist != null || it.note != null } == true) return 11
            if (parts.any { part -> part.own?.pads.orEmpty().isNotEmpty() }) return 10
            val leavesTheKey = doc.groove?.chords.orEmpty().isNotEmpty() ||
                parts.any { part -> part.patterns.any { pattern -> pattern.takes.any { take -> take.over.isNotEmpty() || take.notes.any { (it.chord ?: ChordQuality.MAJOR) > ChordQuality.MINOR_SUS } } } }
            if (leavesTheKey) return 9
            if (parts.any { it.name != null } || doc.samples.any { it.pitchCents != 0 || it.keepsLength }) return 8
            val dirty = { what: String -> what == DIRT || what.startsWith("track.") && what.endsWith(".$DIRT") }
            if (parts.any { it.own != null } || doc.fx.any { (what, value) -> value > 0 && dirty(what) } || doc.moves.any { dirty(it.what) }) return 7
            if (doc.groove?.song.orEmpty().isNotEmpty()) return 6
            if (parts.any { it.squares != 4 || it.octave != 0 } || doc.groove?.swing.let { it != null && it != .6 }) return 5
            if (movesAlong) return 4
            return if (moreThanBefore) 3 else if (doc.groove != null) 2 else 1
        }

        private fun isPlace(what: String) = what.startsWith("track.") && what.endsWith(".pan")
        private const val MIDDLE = .5f

        /** The name of distortion in a jam's effects. */
        private const val DIRT = "dirt"
        private const val SESSION_JSON = "session.json"
        private const val COMMIT_MARKER = ".commit"
        private const val TMP_SUFFIX = ".tmp"
        private const val BAK_SUFFIX = ".bak"
        private const val DEL_SUFFIX = ".del"

        private val VALID_ID = Regex("^[A-Za-z0-9][A-Za-z0-9_-]{0,63}$")
        private val VALID_PCM_KEY = Regex("^[A-Za-z0-9][A-Za-z0-9_-]{0,63}(\\.wav)?$")
    }
}

internal fun isDiskFullError(error: Throwable): Boolean =
    generateSequence(error) { it.cause }.any { cause ->
        val message = cause.message?.lowercase().orEmpty()
        "no space" in message || "enospc" in message || "disk full" in message
    }
