package com.emilioeh.tomo

import com.emilioeh.tomo.ui.Page
import com.emilioeh.tomo.contracts.ExportedWav
import com.emilioeh.tomo.contracts.FileWords
import com.emilioeh.tomo.contracts.SoundFile
import com.emilioeh.tomo.contracts.GroovePart
import com.emilioeh.tomo.contracts.OutputRoute
import com.emilioeh.tomo.contracts.PcmSource
import com.emilioeh.tomo.contracts.WavExporter
import com.emilioeh.tomo.tape.PerformanceFiles
import com.emilioeh.tomo.tape.Performances
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.ShortBuffer
import java.nio.file.Files
import kotlin.math.abs
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest

/** What he does live is kept as it was, whatever ends it. */
@OptIn(ExperimentalCoroutinesApi::class)
class PerformancesTest {
    private val folder: File = Files.createTempDirectory("performances").toFile()
    @AfterTest fun clean() { folder.deleteRecursively() }

    private class Shelf : WavExporter {
        var title = ""
        var times = 0
        var sound = ShortArray(0)
        var words: FileWords? = null
        override suspend fun export(words: FileWords, mix: PcmSource, file: SoundFile): Result<ExportedWav> {
            this.words = words
            title = words.title
            times++
            val all = ShortBuffer.allocate(mix.frames * 2)
            var at = 0
            while (at < mix.frames) at += mix.read(at, all, 5_000)
            sound = all.array()
            return Result.success(ExportedWav("content://it", "$title.wav"))
        }
    }

    private fun test(files: PerformanceFiles = PerformanceFiles(folder), exporter: WavExporter = NoExporter, body: suspend TestScope.(Rig) -> Unit) = runTest(UnconfinedTestDispatcher()) {
        val tomo = Rig(backgroundScope, UnconfinedTestDispatcher(testScheduler), exporter = exporter, recordings = files)
        tomo.model.setBpm(120)
        tomo.model.groove.openSteps(GroovePart.DRUMS)
        for (beat in 0 until 4) tomo.model.groove.tapSquare(0, beat.toDouble(), .25)
        tomo.model.groove.close()
        tomo.run(1.0)
        body(tomo)
    }

    private val Rig.performances: Performances get() = model.performances
    private val Rig.live get() = performances.state.value

    /** The sound goes on, and so does the time of whoever writes it down. */
    private fun TestScope.play(tomo: Rig, seconds: Double) {
        var left = seconds
        while (left > 0) { tomo.run(.05); advanceTimeBy(50); left -= .05 }
    }

    private fun TestScope.begin(tomo: Rig) {
        tomo.model.perform()
        assertTrue(tomo.live.on)
        tomo.model.groove.playOrPause()
    }

    private fun wav(): ByteBuffer = ByteBuffer.wrap(folder.listFiles()!!.single { !it.name.endsWith(".json") }.also { assertTrue(it.name.endsWith(".wav"), it.name) }.readBytes()).order(ByteOrder.LITTLE_ENDIAN)

    private fun music(file: ByteBuffer): ShortBuffer = ByteBuffer.wrap(file.array(), 44, file.capacity() - 44).slice().order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()

    /** Its header says what is in it, and here is how loud each quarter of a second is. */
    private fun loudness(): List<Float> {
        val file = wav()
        assertEquals("RIFF", String(file.array(), 0, 4))
        assertEquals(file.capacity() - 8, file.getInt(4))
        assertEquals(48_000, file.getInt(24))
        assertEquals(file.capacity() - 44, file.getInt(40))
        val sound = music(file)
        return (0 until sound.limit() / 24_000).map { q -> (0 until 24_000).maxOf { abs(sound[q * 24_000 + it].toInt()) } / 32_767f }
    }

    @Test
    fun his_mutes_are_in_it_and_the_silence_around_it_is_not() = test { tomo ->
        tomo.model.perform()
        play(tomo, 2.0) // he takes his time
        assertEquals(0, tomo.live.running)
        tomo.model.groove.playOrPause()
        play(tomo, 2.0)
        tomo.model.groove.setMuted(GroovePart.DRUMS, true)
        play(tomo, 1.0)
        tomo.model.groove.setMuted(GroovePart.DRUMS, false)
        play(tomo, 1.0)
        assertEquals(3, tomo.live.running)
        tomo.model.groove.playOrPause()
        play(tomo, 5.0)
        tomo.performances.stop()
        play(tomo, .5)
        assertFalse(tomo.live.on)
        val loud = loudness()
        assertTrue(loud.size in 16..19, "$loud")
        assertTrue(loud.take(7).chunked(2).all { it.max() > .05f } && loud.subList(8, 11).max() < .02f && loud.subList(12, 15).max() > .05f, "$loud")
        assertEquals(Page.SONGS, tomo.model.ui.value.page)
        assertEquals(tomo.live.kept.single().id, tomo.live.fresh)
        assertNull(tomo.live.message)
        assertTrue(tomo.performances.nameOf(tomo.live.kept.single()).startsWith("Recording from "))
    }

    @Test
    fun nothing_to_hear_is_nothing_to_keep() = test { tomo ->
        tomo.model.perform()
        play(tomo, 1.0)
        tomo.performances.stop()
        play(tomo, .5)
        assertFalse(tomo.live.on)
        assertTrue("nothing to hear" in tomo.live.message.orEmpty())
        assertEquals(0, folder.listFiles()!!.size)
    }

    @Test
    fun a_full_phone_starts_none_or_ends_it_and_keeps_what_there_is() {
        var free = 200_000_000L
        test(PerformanceFiles(folder, space = { free })) { tomo ->
            tomo.model.perform()
            assertFalse(tomo.live.on)
            assertTrue("almost full" in tomo.live.message.orEmpty())
            free = 400_000_000
            begin(tomo)
            play(tomo, 2.2)
            free = 40_000_000
            play(tomo, 1.5)
            assertFalse(tomo.live.on)
            assertTrue("What you played is kept" in tomo.live.message.orEmpty())
            assertTrue(loudness().size in 7..13)
            assertTrue(tomo.tape.playing, "the music goes on")
        }
    }

    @Test
    fun a_write_that_fails_keeps_what_was_written() {
        var works = true
        test(PerformanceFiles(folder, beforeWrite = { if (!works) throw IOException("ENOSPC") })) { tomo ->
            begin(tomo)
            play(tomo, 2.0)
            works = false
            play(tomo, .5)
            assertFalse(tomo.live.on)
            assertTrue("What you played is kept" in tomo.live.message.orEmpty())
            assertTrue(loudness().size in 7..9)
            works = true
            tomo.model.perform()
            assertTrue(tomo.live.on, "and the next one starts")
        }
    }

    @Test
    fun one_that_was_cut_off_is_there_at_the_next_start() {
        val sound = ShortArray(48_000 * 2 * 3) { if (it / 2 % 100 < 50) 9_000 else -9_000 }
        PerformanceFiles(folder).begin(1_000).run { write(sound, sound.size / 2); close() } // and then the battery was empty
        PerformanceFiles(folder).begin(2_000).run { write(sound, 20_000); close() }
        assertEquals(2, folder.listFiles()!!.size)
        test { tomo ->
            assertEquals(listOf("1000"), tomo.live.kept.map { it.id })
            assertEquals(3, tomo.live.kept.single().seconds)
            assertEquals(12, loudness().size)
        }
    }

    @Test
    fun a_call_headphones_that_go_and_an_app_put_away_keep_what_was_played() {
        val ends = listOf<Pair<String, (Rig) -> Unit>>(
            "a call" to { it.audio.status.update { now -> now.copy(running = false, stoppedReason = "A call") } },
            "earbuds gone" to { it.audio.plug() },
            "put away" to { it.model.allQuiet() },
        )
        for ((what, end) in ends) {
            folder.listFiles()!!.forEach { it.delete() }
            test { tomo ->
                tomo.audio.plug(OutputRoute.BLUETOOTH)
                begin(tomo)
                play(tomo, 2.0)
                end(tomo)
                advanceTimeBy(1_500) // nobody asks for sound any more
                assertFalse(tomo.live.on, what)
                assertTrue(loudness().size in 7..9, what)
                assertNotNull(tomo.live.fresh, what)
            }
        }
    }

    @Test
    fun he_hears_it_sends_it_and_lets_it_go() {
        val shelf = Shelf()
        test(exporter = shelf) { tomo ->
            begin(tomo)
            play(tomo, 3.0)
            tomo.performances.stop()
            play(tomo, .5)
            val made = tomo.live.kept.single()
            tomo.performances.hear(made.id)
            assertEquals(made.id, tomo.live.playing)
            play(tomo, .5)
            assertFalse(tomo.tape.playing, "only that")
            play(tomo, 1.0)
            assertTrue(tomo.phone.heard.size > 0 && tomo.live.playing != null)
            play(tomo, 3.0)
            assertNull(tomo.live.playing, "to its end")

            tomo.performances.hear(made.id)
            play(tomo, .5)
            tomo.model.groove.playOrPause()
            play(tomo, .2)
            assertNull(tomo.live.playing, "the jam goes first")

            val sent = ArrayList<ExportedWav>()
            tomo.performances.send(made) { sent += it }
            tomo.performances.send(made) { sent += it }
            assertEquals(1 to 2, shelf.times to sent.size)
            assertTrue(shelf.title.startsWith("Recording from "))
            val file = music(wav())
            assertContentEquals(ShortArray(file.limit()).also { file.get(it) }, shelf.sound)

            tomo.model.jams.startNew()
            assertEquals(1, tomo.live.kept.size, "it stands for itself")
            tomo.performances.delete(made.id)
            assertEquals(emptyList(), tomo.live.kept)
            assertEquals(0, folder.listFiles()!!.size)
        }
    }

    @Test
    fun ten_minutes_are_the_most() {
        val files = PerformanceFiles(folder)
        test(files) { tomo ->
            begin(tomo)
            // Writing goes far faster than playing, so only the count is looked at here.
            assertEquals(600L, Performances.LONGEST_SECONDS)
            play(tomo, 1.0)
            tomo.performances.stop()
            play(tomo, .5)
            assertFalse(tomo.live.on)
        }
    }
}
