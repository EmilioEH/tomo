package com.emilioeh.tomo.data.storage

import android.content.Context
import com.emilioeh.tomo.contracts.OwnSoundStore
import com.emilioeh.tomo.contracts.SessionStore
import com.emilioeh.tomo.contracts.SettingsStore
import com.emilioeh.tomo.contracts.WavExporter
import java.io.File

data class TomoStorage(
    val settings: SettingsStore,
    val sessions: SessionStore,
    val exporter: WavExporter,
    val own: OwnSoundStore,
)

/** Single entry point for `app/` to construct local storage. */
fun createStorage(context: Context): TomoStorage {
    val appFilesDir = context.applicationContext.filesDir
    return TomoStorage(
        settings = RealSettingsStore(File(appFilesDir, "tomo")),
        sessions = RealSessionStore(File(appFilesDir, "sessions")),
        exporter = RealWavExporter(MediaStoreShelf(context.applicationContext.contentResolver), scratch = { context.applicationContext.cacheDir }),
        own = RealOwnSoundStore(File(appFilesDir, "own-sounds")),
    )
}
