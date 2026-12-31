package com.emilioeh.tomo.data.storage

import com.emilioeh.tomo.contracts.FileWords
import com.emilioeh.tomo.contracts.PcmSource
import com.emilioeh.tomo.contracts.SoundFile
import com.emilioeh.tomo.fakes.TonePcmSource
import java.io.File
import java.io.IOException
import java.io.OutputStream
import java.nio.ShortBuffer
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking

class RealWavExporterTest {
    private val folder: File = Files.createTempDirectory("tomo-export-test").toFile()

    @AfterTest
    fun tearDown() {
        folder.deleteRecursively()
    }

    /** Hides, numbers and shows files the way MediaStore does. */
    private inner class FolderShelf(
        private val wrap: (OutputStream) -> OutputStream = { it },
        private val refuseToPublish: Boolean = false,
    ) : MusicShelf {
        override fun createHidden(fileName: String, type: String): String {
            val name = generateSequence(0) { it + 1 }
                .map { if (it == 0) fileName else fileName.removeSuffix(".wav") + " ($it).wav" }
                .first { !File(folder, it).exists() }
            return File(folder, ".pending-$name").apply { check(createNewFile()) }.path
        }

        override fun open(address: String): OutputStream = wrap(File(address).outputStream())

        override fun publish(address: String): String {
            if (refuseToPublish) throw IOException("no")
            val name = File(address).name.removePrefix(".pending-")
            check(File(address).renameTo(File(folder, name)))
            return name
        }

        override fun remove(address: String) {
            File(address).delete()
            File(folder, File(address).name.removePrefix(".pending-")).delete()
        }
    }

    private fun files() = folder.list()!!.toList().sorted()

    @Test
    fun header_and_length() = runBlocking<Unit> {
        val mix = TonePcmSource(hz = 440.0, channels = 2, frames = 48_000)
        val wav = RealWavExporter(FolderShelf()).export(FileWords("Jam"), mix).getOrThrow()

        val file = File(folder, wav.fileName)
        assertEquals("Jam.wav", wav.fileName)
        assertTrue(file.length() in 192_045L..192_200L, "the sound, and the name after it")
        assertContentEquals(readAll(mix), readAll(WavFile.readToDirectBuffer(file)))
    }

    @Test
    fun name_and_artist_are_inside_a_wav() = runBlocking<Unit> {
        val tone = TonePcmSource(440.0, 2, 101)
        val file = File(folder, RealWavExporter(FolderShelf()).export(FileWords("Grüße 🎵", "Mo"), tone).getOrThrow().fileName)
        assertContentEquals(readAll(tone), readAll(WavFile.readToDirectBuffer(file)))
        val all = file.readBytes()
        assertEquals(all.size - 8, java.nio.ByteBuffer.wrap(all).order(java.nio.ByteOrder.LITTLE_ENDIAN).getInt(4), "the length in the header counts them")
        val latin = String(all, Charsets.ISO_8859_1)
        assertTrue("INAM" in latin && "IART" in latin && String("Grüße 🎵".toByteArray(), Charsets.ISO_8859_1) in latin)
        assertTrue("ID3" in latin && String("Mo".toByteArray(Charsets.UTF_16), Charsets.ISO_8859_1) in latin)
    }

    @Test
    fun a_small_file_gets_its_words_and_no_sound_moves() = runBlocking<Unit> {
        fun box(name: String, inside: ByteArray) = java.nio.ByteBuffer.allocate(8 + inside.size).putInt(8 + inside.size).put(name.toByteArray()).put(inside).array()
        val sound = ByteArray(1_000) { it.toByte() }
        val table = box("mvhd", ByteArray(20) { 7 })
        // Phones write the table of contents before the sound or after it.
        for (before in listOf(true, false)) {
            val plain = box("ftyp", "M4A ".toByteArray()) + if (before) box("moov", table) + box("mdat", sound) else box("mdat", sound) + box("moov", table)
            val exporter = RealWavExporter(FolderShelf(), { folder }, encode = { _, to -> to.writeBytes(plain) })
            val made = exporter.export(FileWords("Kites", "Mo", byteArrayOf(1, 2, 3)), TonePcmSource(440.0, 2, 100), SoundFile.M4A).getOrThrow()
            assertEquals("audio/mp4", made.type)
            val all = File(folder, made.fileName).readBytes()
            val latin = String(all, Charsets.ISO_8859_1)
            assertEquals(plain.size, latin.lastIndexOf("moov") - 4)
            assertEquals(String(plain, Charsets.ISO_8859_1).replace("moov", "free"), latin.take(plain.size), "only the old table is let go")
            var at = 0
            while (at < all.size) at += java.nio.ByteBuffer.wrap(all).getInt(at)
            assertEquals(all.size, at, "box after box, to the end")
            for (words in listOf("Kites", "Mo", "\u0001\u0002\u0003", "ilst", "covr", "mdirappl")) assertTrue(words in latin.drop(plain.size), words)
            File(folder, made.fileName).delete()
            assertEquals(emptyList(), files(), "nothing is left lying around")
        }
    }

    @Test
    fun mono_mix_plays_in_both_ears() = runBlocking<Unit> {
        val wav = RealWavExporter(FolderShelf()).export(FileWords("Mono"), TonePcmSource(440.0, 1, 10_000)).getOrThrow()
        val back = WavFile.readToDirectBuffer(File(folder, wav.fileName))
        assertEquals(2, back.channels)
        assertContentEquals(readAll(TonePcmSource(440.0, 2, 10_000)), readAll(back))
    }

    @Test
    fun same_title_twice_makes_two_files() = runBlocking<Unit> {
        val exporter = RealWavExporter(FolderShelf())
        val first = exporter.export(FileWords("Jam"), TonePcmSource(440.0, 2, 100)).getOrThrow()
        val second = exporter.export(FileWords("Jam"), TonePcmSource(220.0, 2, 200)).getOrThrow()
        assertEquals(listOf("Jam (1).wav", "Jam.wav"), files())
        assertTrue(first.contentUri != second.contentUri)
        assertEquals("Jam (1).wav", second.fileName)
    }

    @Test
    fun slashes_and_emoji_in_title_are_safe() = runBlocking<Unit> {
        assertEquals("a-b- c-", safeFileTitle(" a/b\\\nc? "))
        assertEquals("-etc", safeFileTitle("../etc"))
        assertEquals("Harp 🎵 día", safeFileTitle("Harp 🎵 día"))
        for (empty in listOf("", "   ", "...", "\u0000")) assertEquals("Tomo mix", safeFileTitle(empty))
        assertEquals("half", safeFileTitle("half \uD83C"))

        val long = safeFileTitle("🎵".repeat(500))
        assertEquals("🎵".repeat(30), long)

        val wav = RealWavExporter(FolderShelf()).export(FileWords("Kid's jam / 🎹"), TonePcmSource(440.0, 2, 10)).getOrThrow()
        assertEquals("Kid's jam - 🎹.wav", wav.fileName)
        assertEquals(1, files().size)
    }

    @Test
    fun failure_removes_the_pending_file() = runBlocking<Unit> {
        class FullDisk(private val to: OutputStream) : OutputStream() {
            private var left = 50_000
            override fun write(b: Int) = write(byteArrayOf(b.toByte()), 0, 1)
            override fun write(b: ByteArray, off: Int, len: Int) {
                left -= len
                if (left < 0) throw IOException("write failed: ENOSPC (No space left on device)")
                to.write(b, off, len)
            }
            override fun close() = to.close()
        }
        val tone = TonePcmSource(440.0, 2, 48_000)

        val full = RealWavExporter(FolderShelf(wrap = ::FullDisk)).export(FileWords("Jam"), tone)
        assertEquals("There is not enough space on the phone for this mix.", full.exceptionOrNull()?.message)
        assertEquals(emptyList(), files())

        assertTrue(RealWavExporter(FolderShelf(refuseToPublish = true)).export(FileWords("Jam"), tone).isFailure)
        assertEquals(emptyList(), files())

        val stopsEarly = object : PcmSource by tone {
            override fun read(startFrame: Int, dest: ShortBuffer, frameCount: Int) =
                if (startFrame > 20_000) 0 else tone.read(startFrame, dest, frameCount)
        }
        assertTrue(RealWavExporter(FolderShelf()).export(FileWords("Jam"), stopsEarly).isFailure)
        assertEquals(emptyList(), files())
    }

    @Test
    fun cancelling_leaves_no_file() = runBlocking<Unit> {
        val reading = CompletableDeferred<Unit>()
        val endless = object : PcmSource {
            override val channels = 2
            override val frames = 100_000_000
            override fun read(startFrame: Int, dest: ShortBuffer, frameCount: Int): Int {
                reading.complete(Unit)
                Thread.sleep(1)
                repeat(frameCount * 2) { dest.put(0) }
                return frameCount
            }
        }
        val job = async { RealWavExporter(FolderShelf()).export(FileWords("Jam"), endless) }
        reading.await()
        job.cancel()
        assertFailsWith<CancellationException> { job.await() }
        assertEquals(emptyList(), files())
    }

    @Test
    fun an_empty_mix_is_refused_and_makes_no_file() = runBlocking<Unit> {
        assertTrue(RealWavExporter(FolderShelf()).export(FileWords("Jam"), TonePcmSource(440.0, 2, 0)).isFailure)
        assertEquals(emptyList(), files())
    }

    private fun readAll(source: PcmSource): ShortArray {
        val dest = ShortBuffer.allocate(source.frames * source.channels)
        while (dest.hasRemaining()) {
            check(source.read(dest.position() / source.channels, dest, 4_096) > 0)
        }
        return dest.array()
    }
}
