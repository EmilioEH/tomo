package com.emilioeh.tomo.data.storage

import com.emilioeh.tomo.contracts.ExportedWav
import com.emilioeh.tomo.contracts.FileWords
import com.emilioeh.tomo.contracts.PcmSource
import com.emilioeh.tomo.contracts.SoundFile
import com.emilioeh.tomo.contracts.WavExporter
import java.io.File
import java.io.IOException
import java.io.OutputStream
import java.nio.ShortBuffer
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/** Where finished mixes go. On the phone that is [MediaStoreShelf]; tests use folders. */
internal interface MusicShelf {
    /** Makes a file nobody else can see yet, and returns its address. */
    fun createHidden(fileName: String, type: String): String

    fun open(address: String): OutputStream

    /** Shows the file to other apps and returns the name it ended up with. */
    fun publish(address: String): String?

    fun remove(address: String)
}

/**
 * Writes a mix as a 16-bit, 48 kHz stereo WAV or as a small M4A, with its name and artist inside. The file stays hidden until it is whole, and a
 * failed or cancelled export takes it away again.
 */
internal class RealWavExporter(
    private val shelf: MusicShelf,
    /** For an M4A that is not whole yet. */
    private val scratch: () -> File = { File(System.getProperty("java.io.tmpdir").orEmpty()) },
    private val encode: (PcmSource, File) -> Unit = AacFile::write,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : WavExporter {

    override suspend fun export(words: FileWords, mix: PcmSource, file: SoundFile): Result<ExportedWav> = withContext(ioDispatcher) {
        if (mix.frames <= 0) {
            return@withContext Result.failure(StorageException("There is nothing recorded to share yet."))
        }
        if (mix.channels !in 1..2) {
            return@withContext Result.failure(StorageException("This mix has ${mix.channels} channels, not 1 or 2."))
        }
        val fileName = "${safeFileTitle(words.title)}.${file.name.lowercase()}"
        var small: File? = null
        var hidden: String? = null
        try {
            val address = shelf.createHidden(fileName, file.type)
            hidden = address
            val source = StereoUntilCancelled(mix, coroutineContext)
            when (file) {
                SoundFile.WAV -> shelf.open(address).use { WavFile.write(source, it, tags = wavTags(words)) }
                SoundFile.M4A -> {
                    val made = File.createTempFile("mix", ".m4a", scratch()).also { small = it }
                    encode(source, made)
                    coroutineContext.ensureActive()
                    try { tagMp4(made, words) } catch (_: IOException) { } // it still plays, only without its words
                    shelf.open(address).use { out -> made.inputStream().use { it.copyTo(out) } }
                }
            }
            coroutineContext.ensureActive()
            val finalName = shelf.publish(address) ?: fileName
            coroutineContext.ensureActive()
            hidden = null
            Result.success(ExportedWav(contentUri = address, fileName = finalName, type = file.type))
        } catch (e: Exception) {
            Result.failure(StorageException(plainReason(e), e))
        } finally {
            small?.delete()
            // Still set means failed or cancelled.
            hidden?.let { runCatching { shelf.remove(it) } }
            coroutineContext.ensureActive()
        }
    }

    private fun plainReason(e: Exception): String =
        if (isDiskFullError(e)) {
            "There is not enough space on the phone for this mix."
        } else {
            "Tomo could not save this mix."
        }

    /** Gives mono in both ears, and stops between blocks when the export is cancelled. */
    private class StereoUntilCancelled(
        private val mix: PcmSource,
        private val context: CoroutineContext,
    ) : PcmSource {
        override val channels = 2
        override val frames = mix.frames
        private val mono = if (mix.channels == 1) ShortBuffer.allocate(WavFile.DEFAULT_BLOCK_FRAMES) else null

        override fun read(startFrame: Int, dest: ShortBuffer, frameCount: Int): Int {
            context.ensureActive()
            if (mono == null) return mix.read(startFrame, dest, frameCount)
            mono.clear()
            val got = mix.read(startFrame, mono, minOf(frameCount, dest.remaining() / 2, mono.capacity()))
            for (i in 0 until got) {
                val sample = mono.get(i)
                dest.put(sample).put(sample)
            }
            return got
        }
    }
}

/** A title someone typed, as a file name that every app can open. Letters, spaces and emoji stay. */
internal fun safeFileTitle(title: String): String {
    val cleaned = buildString {
        title.codePoints().forEach { point ->
            when {
                point < 0x20 || point == 0x7F || Character.getType(point) == Character.SURROGATE.toInt() -> append(' ')
                point < 0x80 && point.toChar() in FORBIDDEN -> append('-')
                else -> appendCodePoint(point)
            }
        }
    }.replace(Regex("\\s+"), " ").trim(' ', '.')

    val short = StringBuilder()
    var bytes = 0
    for (point in cleaned.codePoints()) {
        val text = String(Character.toChars(point))
        bytes += text.toByteArray().size
        if (bytes > MAX_TITLE_BYTES) break
        short.append(text)
    }
    return short.toString().trim(' ', '.').ifEmpty { "Tomo mix" }
}

private const val FORBIDDEN = "/\\:*?\"<>|"

/** Android allows 255 bytes for a whole name; this leaves room for its hidden prefix and " (2).wav". */
private const val MAX_TITLE_BYTES = 120
