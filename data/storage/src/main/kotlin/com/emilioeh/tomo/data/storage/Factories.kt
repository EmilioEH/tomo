package com.emilioeh.tomo.data.storage

import android.content.Context
import com.emilioeh.tomo.contracts.ExportedWav
import com.emilioeh.tomo.contracts.LoadedSession
import com.emilioeh.tomo.contracts.PcmSource
import com.emilioeh.tomo.contracts.SessionDoc
import com.emilioeh.tomo.contracts.SessionStore
import com.emilioeh.tomo.contracts.SessionSummary
import com.emilioeh.tomo.contracts.SettingsStore
import com.emilioeh.tomo.contracts.WavExporter
import java.io.File
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

data class TomoStorage(
    val settings: SettingsStore,
    val sessions: SessionStore,
    val exporter: WavExporter,
)

/** Single entry point for `app/` to construct local storage. */
fun createStorage(context: Context): TomoStorage {
    val rootDir = File(context.applicationContext.filesDir, "tomo")
    return TomoStorage(
        settings = RealSettingsStore(rootDir),
        sessions = StubSessionStore,
        exporter = StubWavExporter,
    )
}

private object StubSessionStore : SessionStore {
    private val empty = MutableStateFlow<List<SessionSummary>>(emptyList())
    override val sessions: Flow<List<SessionSummary>> = empty.asStateFlow()

    override suspend fun save(doc: SessionDoc, pcm: Map<String, PcmSource>): Result<Unit> =
        Result.failure(UnsupportedOperationException("Session saving is implemented in A8."))

    override suspend fun load(id: String): Result<LoadedSession> =
        Result.failure(UnsupportedOperationException("Session loading is implemented in A8."))

    override suspend fun delete(id: String): Result<Unit> =
        Result.failure(UnsupportedOperationException("Session deletion is implemented in A8."))
}

private object StubWavExporter : WavExporter {
    override suspend fun export(title: String, mix: PcmSource): Result<ExportedWav> =
        Result.failure(UnsupportedOperationException("WAV export is implemented in A9."))
}
