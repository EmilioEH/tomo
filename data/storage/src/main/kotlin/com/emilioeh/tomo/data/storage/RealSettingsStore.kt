package com.emilioeh.tomo.data.storage

import com.emilioeh.tomo.contracts.SettingsStore
import com.emilioeh.tomo.contracts.TomoSettings
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

/**
 * File-backed [SettingsStore] storing `settings.json` inside [baseDir].
 *
 * Writes are serialized with a [Mutex] and committed atomically via temp file + `fsync` + move.
 * Damaged files are preserved aside as `settings.damaged-<epochMs>.json` and replaced by defaults.
 */
class RealSettingsStore(
    private val baseDir: File,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val clockEpochMs: () -> Long = System::currentTimeMillis,
) : SettingsStore {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = true
    }

    private val settingsFile = File(baseDir, SETTINGS_FILE_NAME)
    private val mutex = Mutex()
    private val current = MutableStateFlow(loadInitial())

    override val settings: Flow<TomoSettings> = current.asStateFlow()

    override suspend fun update(change: (TomoSettings) -> TomoSettings) {
        mutex.withLock {
            val next = change(current.value).clamped()
            withContext(ioDispatcher) {
                writeAtomically(next)
            }
            current.value = next
        }
    }

    private fun loadInitial(): TomoSettings {
        if (!settingsFile.exists()) return TomoSettings()
        return try {
            val text = settingsFile.readText(Charsets.UTF_8)
            json.decodeFromString(TomoSettings.serializer(), text).clamped()
        } catch (_: Exception) {
            preserveDamagedFile()
            TomoSettings()
        }
    }

    private fun preserveDamagedFile() {
        val stamp = clockEpochMs()
        var backup = File(baseDir, "settings.damaged-$stamp.json")
        var suffix = 1
        while (backup.exists()) {
            backup = File(baseDir, "settings.damaged-$stamp-$suffix.json")
            suffix++
        }
        try {
            Files.move(
                settingsFile.toPath(),
                backup.toPath(),
                StandardCopyOption.REPLACE_EXISTING,
            )
        } catch (_: Exception) {
            runCatching {
                settingsFile.copyTo(backup, overwrite = false)
                settingsFile.delete()
            }
        }
    }

    private fun writeAtomically(value: TomoSettings) {
        if (!baseDir.exists() && !baseDir.mkdirs() && !baseDir.exists()) {
            throw IOException("Could not create settings folder: ${baseDir.absolutePath}")
        }
        val temp = File(baseDir, TEMP_FILE_NAME)
        val encoded = json.encodeToString(TomoSettings.serializer(), value).toByteArray(Charsets.UTF_8)
        FileOutputStream(temp).use { fos ->
            fos.write(encoded)
            fos.flush()
            fos.fd.sync()
        }
        try {
            Files.move(
                temp.toPath(),
                settingsFile.toPath(),
                StandardCopyOption.REPLACE_EXISTING,
                StandardCopyOption.ATOMIC_MOVE,
            )
        } catch (_: AtomicMoveNotSupportedException) {
            Files.move(
                temp.toPath(),
                settingsFile.toPath(),
                StandardCopyOption.REPLACE_EXISTING,
            )
        }
    }

    private fun TomoSettings.clamped(): TomoSettings =
        copy(delayTrimMs = delayTrimMs.mapValues { (_, ms) -> ms.coerceIn(MIN_TRIM_MS, MAX_TRIM_MS) })

    private companion object {
        const val SETTINGS_FILE_NAME = "settings.json"
        const val TEMP_FILE_NAME = "settings.json.tmp"
        const val MIN_TRIM_MS = -80
        const val MAX_TRIM_MS = 80
    }
}
