package com.emilioeh.tomo.data.storage

import android.content.Context
import com.emilioeh.tomo.contracts.ExportedWav
import com.emilioeh.tomo.contracts.PcmSource
import com.emilioeh.tomo.contracts.SessionStore
import com.emilioeh.tomo.contracts.SettingsStore
import com.emilioeh.tomo.contracts.WavExporter
import java.io.File

data class TomoStorage(
    val settings: SettingsStore,
    val sessions: SessionStore,
    val exporter: WavExporter,
)

/** Single entry point for `app/` to construct local storage. */
fun createStorage(context: Context): TomoStorage {
    val appFilesDir = context.applicationContext.filesDir
    return TomoStorage(
        settings = RealSettingsStore(File(appFilesDir, "tomo")),
        sessions = RealSessionStore(File(appFilesDir, "sessions")),
        exporter = StubWavExporter,
    )
}

private object StubWavExporter : WavExporter {
    override suspend fun export(title: String, mix: PcmSource): Result<ExportedWav> =
        Result.failure(UnsupportedOperationException("WAV export is implemented in A9."))
}
