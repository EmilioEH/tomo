package com.emilioeh.tomo.data.storage

import com.emilioeh.tomo.contracts.OwnSound
import com.emilioeh.tomo.contracts.OwnSoundStore
import com.emilioeh.tomo.contracts.PcmSource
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
 * A folder for each of his sounds, `<dir>/<id>/`, with `sound.json` and the recordings that its pads need.
 *
 * A new version is written whole into `<id>.tmp`. Only then the old folder becomes `<id>.bak`, the new one takes its place, and
 * the old one goes. So when Tomo is closed in between, one of the two is always whole. What cannot be read is left out of [all]
 * and never deleted, because a newer Tomo may have made it.
 */
class RealOwnSoundStore(
    private val dir: File,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : OwnSoundStore {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = true
    }
    private val mutex = Mutex()
    private val kept = MutableStateFlow<List<OwnSound>>(emptyList())
    override val all: Flow<List<OwnSound>> = kept.asStateFlow()

    init {
        runCatching { finishSwaps() }
        kept.value = scan()
    }

    override suspend fun save(sound: OwnSound, pcm: Map<String, PcmSource>): Result<Unit> = locked {
        val live = folder(sound.id)
        val needed = sound.pads.mapNotNull { it.sample?.pcm }.toSet()
        require(needed.all(NAME::matches)) { "Invalid audio key." }
        val tmp = File(dir, sound.id + TMP)
        val bak = File(dir, sound.id + BAK)
        try {
            if (tmp.exists()) tmp.deleteRecursively()
            if (!tmp.mkdirs()) throw IOException("Could not create a folder.")
            for (key in needed) {
                val old = File(live, "$key.wav")
                val new = pcm[key]
                FileOutputStream(File(tmp, "$key.wav")).use { out ->
                    if (new != null) WavFile.write(new, out) else if (old.isFile) old.inputStream().use { it.copyTo(out) } else throw IOException("A recording is missing.")
                    out.fd.sync()
                }
            }
            FileOutputStream(File(tmp, SOUND)).use { out ->
                out.write(json.encodeToString(OwnSound.serializer(), sound.clean()).toByteArray(Charsets.UTF_8))
                out.fd.sync()
            }
            if (live.exists()) {
                if (bak.exists()) bak.deleteRecursively()
                move(live, bak)
            }
            move(tmp, live)
            bak.deleteRecursively()
            kept.value = scan()
        } catch (e: IOException) {
            tmp.deleteRecursively()
            if (!live.exists() && bak.exists()) runCatching { move(bak, live) }
            throw StorageException(if (isDiskFullError(e)) "Could not keep the sound because storage is full." else "Could not keep the sound.", e)
        }
    }

    override suspend fun pcm(id: String): Map<String, PcmSource> = locked {
        val live = folder(id)
        val sound = read(live) ?: return@locked emptyMap()
        val found = LinkedHashMap<String, PcmSource>()
        for (key in sound.pads.mapNotNull { it.sample?.pcm }.distinct().filter(NAME::matches)) {
            runCatching { WavFile.readToDirectBuffer(File(live, "$key.wav")) }.onSuccess { found[key] = it }
        }
        found
    }.getOrDefault(emptyMap())

    override suspend fun delete(id: String): Result<Unit> = locked {
        val live = folder(id)
        if (live.exists()) {
            val gone = File(dir, id + DEL)
            gone.deleteRecursively()
            move(live, gone)
            gone.deleteRecursively()
        }
        kept.value = scan()
    }

    private suspend fun <T> locked(work: () -> T): Result<T> = mutex.withLock {
        withContext(ioDispatcher) {
            try {
                Result.success(work())
            } catch (e: IOException) {
                Result.failure(e)
            } catch (e: IllegalArgumentException) {
                Result.failure(e)
            }
        }
    }

    private fun folder(id: String): File {
        require(NAME.matches(id)) { "Invalid id." }
        return File(dir, id)
    }

    /** The old folder only makes way once the new one is whole. So with both there and none in their place, the new one it is. */
    private fun finishSwaps() {
        val names = dir.list() ?: return
        names.filter { it.endsWith(DEL) }.forEach { File(dir, it).deleteRecursively() }
        for (id in names.filter { it.endsWith(TMP) || it.endsWith(BAK) }.map { it.dropLast(TMP.length) }.distinct()) {
            val live = File(dir, id)
            val tmp = File(dir, id + TMP)
            val bak = File(dir, id + BAK)
            if (!live.exists() && bak.exists()) move(if (tmp.exists()) tmp else bak, live)
            tmp.deleteRecursively()
            if (live.exists()) bak.deleteRecursively()
        }
    }

    private fun scan(): List<OwnSound> =
        dir.listFiles().orEmpty().filter { it.isDirectory && NAME.matches(it.name) }.mapNotNull(::read).sortedByDescending { it.id }

    private fun read(folder: File): OwnSound? =
        runCatching { json.decodeFromString(OwnSound.serializer(), File(folder, SOUND).readText(Charsets.UTF_8)).copy(id = folder.name).clean() }.getOrNull()

    private fun OwnSound.clean() = copy(shape = shape.clean(), fx = fx.clean())
    private fun Map<String, Float>.clean() = filterValues { it.isFinite() }.mapValues { (_, value) -> value.coerceIn(0f, 1f) }

    private fun move(from: File, to: File) {
        try {
            Files.move(from.toPath(), to.toPath(), StandardCopyOption.ATOMIC_MOVE)
        } catch (_: AtomicMoveNotSupportedException) {
            Files.move(from.toPath(), to.toPath())
        }
    }

    private companion object {
        const val SOUND = "sound.json"

        // All as long as each other.
        const val TMP = ".tmp"
        const val BAK = ".bak"
        const val DEL = ".del"
        val NAME = Regex("^[A-Za-z0-9][A-Za-z0-9_-]{0,63}$")
    }
}
