package com.emilioeh.tomo

import com.emilioeh.tomo.contracts.ExportedWav
import com.emilioeh.tomo.contracts.FileWords
import com.emilioeh.tomo.contracts.GroovePart
import com.emilioeh.tomo.contracts.PcmSource
import com.emilioeh.tomo.contracts.SessionDoc
import com.emilioeh.tomo.contracts.SessionStore
import com.emilioeh.tomo.contracts.SongAbout
import com.emilioeh.tomo.contracts.SoundFile
import com.emilioeh.tomo.contracts.WavExporter
import com.emilioeh.tomo.fakes.InMemorySessionStore
import com.emilioeh.tomo.tape.JamKeeper
import com.emilioeh.tomo.tape.PerformanceFiles
import java.io.File
import java.io.IOException
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest

/** All his songs and what belongs to them. */
@OptIn(ExperimentalCoroutinesApi::class)
class CatalogTest {
    private val folder: File = Files.createTempDirectory("catalog").toFile()
    @AfterTest fun clean() { folder.deleteRecursively() }

    private class Shelf : WavExporter {
        val got = ArrayList<Triple<FileWords, SoundFile, Int>>()
        override suspend fun export(words: FileWords, mix: PcmSource, file: SoundFile) =
            Result.success(ExportedWav("content://${got.size}", words.title, file.type)).also { got += Triple(words, file, mix.frames) }
    }

    private fun test(body: suspend TestScope.() -> Unit) = runTest(UnconfinedTestDispatcher()) { body() }
    private fun TestScope.tomo(store: InMemorySessionStore = InMemorySessionStore(), shelf: Shelf = Shelf()) =
        Rig(backgroundScope, UnconfinedTestDispatcher(testScheduler), store, exporter = shelf, recordings = PerformanceFiles(folder))
    private fun TestScope.wait() = testScheduler.advanceTimeBy(5_000)

    /** One hit somewhere, so that each song is another. */
    private fun Rig.hit(square: Int) = model.groove.run { openSteps(GroovePart.DRUMS); tapSquare(0, square * .25, .25); close() }
    private val Rig.hits get() = model.groove.state.value.of(GroovePart.DRUMS).count
    private val Rig.jams get() = model.jams.state.value
    private val Rig.kept get() = model.performances.state.value.kept

    @Test
    fun a_song_that_was_not_saved_is_never_lost() = test {
        val tomo = tomo()
        tomo.hit(0); wait()
        tomo.model.jams.save("First")
        assertTrue(!tomo.jams.changed)
        tomo.model.jams.startNew()
        assertNull(tomo.jams.lastJam, "all of it is saved")

        repeat(2) { tomo.hit(it) } // two hits, and at once to another song
        tomo.model.jams.open(tomo.jams.saved.single().id)
        assertEquals(1 to "First", tomo.hits to tomo.jams.open?.name)
        assertNotNull(tomo.jams.lastJam)

        // The song changes, and he wants the last one back. Both are still there.
        wait()
        tomo.hit(5); wait()
        assertNull(tomo.jams.lastJam, "it became a song of its own when he went on")
        assertEquals(2, tomo.jams.saved.size)
        tomo.model.jams.startNew()
        assertEquals("First, changed", tomo.jams.lastJam?.doc?.name)
        repeat(3) { tomo.hit(it) }
        tomo.model.jams.takeLastJam()
        assertEquals(2, tomo.hits)
        assertNull(tomo.jams.open, "it is not First: that one is as he saved it")
        assertEquals("First, changed", tomo.model.jams.suggestedName())
        assertEquals(3, tomo.jams.saved.size, "and the three hits are kept, too")
        tomo.model.jams.open(tomo.jams.saved.first { it.name == "First" }.id)
        assertEquals(1, tomo.hits)
    }

    /** Lets a save go wrong when he is told to. */
    private class Shaky(private val store: InMemorySessionStore = InMemorySessionStore(), var fails: (SessionDoc) -> Boolean = { false }) : SessionStore by store {
        override suspend fun save(doc: SessionDoc, pcm: Map<String, PcmSource>) = if (fails(doc)) Result.failure(IOException("Could not save the song because storage is full.")) else store.save(doc, pcm)
    }

    @Test
    fun a_changed_song_that_he_takes_back_never_writes_over_the_saved_one() = test {
        val store = InMemorySessionStore()
        val tomo = tomo(store)
        fun saved(name: String) = tomo.jams.saved.first { it.name == name }.id
        tomo.hit(0); wait()
        tomo.model.jams.save("B")
        tomo.model.startSong()
        tomo.hit(0); wait()
        tomo.model.jams.save("A")
        val a = saved("A")
        tomo.hit(4); wait()
        tomo.model.jams.open(saved("B"))
        tomo.model.jams.takeLastJam()
        assertEquals(2, tomo.hits)
        tomo.model.jams.save(tomo.model.jams.suggestedName())
        assertNotEquals(a, tomo.jams.open!!.id)
        assertEquals(setOf("A", "A, changed", "B"), tomo.jams.saved.map { it.name }.toSet())
        tomo.model.jams.open(a)
        assertEquals(1 to "A", tomo.hits to tomo.jams.open?.name)
    }

    @Test
    fun a_mix_finds_its_song_after_it_waited() = test {
        val store = InMemorySessionStore()
        val tomo = tomo(store)
        tomo.hit(0); wait()
        tomo.model.jams.mix(1); wait()
        tomo.model.startSong()
        tomo.model.jams.takeLastJam()
        tomo.model.jams.save("Porch")
        assertEquals(tomo.jams.open!!.id, tomo.kept.single().about.songId)

        // Also when Tomo was closed in between, and when it became a song by itself.
        tomo.model.startSong()
        tomo.hit(1); wait()
        tomo.model.jams.mix(1); wait()
        val next = tomo(store)
        next.hit(2); wait()
        val filed = next.jams.saved.first { it.name != "Porch" }
        assertEquals(filed.id, next.kept.first().about.songId)
        assertNull(store.load(filed.id).getOrThrow().doc.draftId)
    }

    @Test
    fun a_full_phone_loses_no_song_that_waits() = test {
        val store = Shaky()
        val tomo = Rig(backgroundScope, UnconfinedTestDispatcher(testScheduler), store, recordings = PerformanceFiles(folder))
        suspend fun waiting() = store.load("last-jam").getOrThrow().doc.groove!!.parts.first().patterns.first().takes.sumOf { it.notes.size }
        repeat(2) { tomo.hit(it) }
        tomo.model.startSong()
        assertEquals(2, waiting())
        store.fails = { it.id != "last-jam" }

        // He plays on, and wants yet another one. The two hits stay where they are, and so does he.
        tomo.hit(0); wait()
        assertEquals(2, waiting())
        tomo.model.startSong()
        assertEquals(1 to 2, tomo.hits to waiting())
        assertNotNull(tomo.jams.message)
        assertNotNull(tomo.jams.lastJam)

        // His own save works again, but not the one for what waits.
        store.fails = { it.name != "Porch" }
        tomo.model.jams.save("Porch")
        assertEquals("Porch", tomo.jams.open?.name)
        assertEquals(2, waiting())
        assertNotNull(tomo.jams.lastJam)
        store.fails = { false }
        tomo.model.jams.takeLastJam()
        assertEquals(2, tomo.hits)
    }

    @Test
    fun names_artist_and_note_belong_to_the_song() = test {
        val store = InMemorySessionStore()
        val tomo = tomo(store)
        tomo.hit(0); wait()
        tomo.model.jams.describe(null, "  Tin \n roof ", SongAbout("Mo", "Slower.\nLouder."))
        assertEquals("Tin roof", tomo.model.jams.suggestedName())
        tomo.model.jams.save(tomo.model.jams.suggestedName())
        val id = tomo.jams.open!!.id
        assertEquals(SongAbout("Mo", "Slower.\nLouder."), store.load(id).getOrThrow().doc.about)

        // Another name is kept at once, but what he is still trying out is not.
        tomo.hit(4); wait()
        tomo.model.jams.describe(id, "x".repeat(99), SongAbout("", "y".repeat(9_999)))
        val saved = store.load(id).getOrThrow().doc
        assertEquals("x".repeat(JamKeeper.MOST_NAME), saved.name)
        assertEquals(SongAbout(null, "y".repeat(JamKeeper.MOST_NOTE)), saved.about)
        assertEquals(1, saved.groove!!.parts.first().patterns.first().takes.sumOf { it.notes.size })
        assertTrue(tomo.jams.changed)
        assertEquals(saved.name, tomo.jams.open?.name)
        tomo.model.jams.describe(id, "Tin roof", SongAbout())
        assertNull(store.load(id).getOrThrow().doc.about, "nothing written is nothing saved")

        tomo.model.jams.save("Tin roof", asNew = true)
        assertEquals("Tin roof 2", tomo.jams.open?.name)
        assertNotEquals(id, tomo.jams.open?.id)
        assertEquals(setOf("Tin roof", "Tin roof 2"), tomo.jams.saved.map { it.name }.toSet())
        tomo.jams.saved.first { it.name == "Tin roof 2" }.let { assertEquals(listOf(GroovePart.DRUMS) to 96.0, it.tracks to it.bpm) }
    }

    @Test
    fun recordings_go_with_their_song() = test {
        val shelf = Shelf()
        val tomo = tomo(shelf = shelf)
        val performances = tomo.model.performances
        tomo.hit(0); wait()
        tomo.model.jams.mix(1); wait()
        assertTrue(performances.nameOf(tomo.kept.single()).startsWith("Recording from "))
        tomo.model.jams.save("Porch") // the mix from before it had a name is of this song, too
        val id = tomo.jams.open!!.id
        assertEquals("Porch", performances.nameOf(tomo.kept.single()))
        tomo.model.jams.mix(2); wait()
        performances.describe(tomo.kept.first().id) { it.copy(name = "Porch at night") }
        tomo.model.jams.describe(id, "Garden", SongAbout())
        assertEquals(listOf("Porch at night", "Garden"), tomo.kept.map(performances::nameOf), "the one that he named keeps its name")

        // Inside the file is the name that he sees, with the artist of the settings unless this one has its own. The note stays here.
        tomo.model.setArtist(" Mo  Test ")
        performances.describe(tomo.kept.first().id) { it.copy(note = "secret") }
        performances.send(tomo.kept.first()) { }
        performances.send(tomo.kept.first()) { }
        assertEquals(1, shelf.got.size, "the same file again needs no new one")
        performances.describe(tomo.kept.first().id) { it.copy(artist = "Mo and Jo") }
        performances.sendAs(SoundFile.WAV)
        performances.send(tomo.kept.first()) { }
        assertEquals(listOf(Triple("Porch at night", "Mo Test", SoundFile.M4A), Triple("Porch at night", "Mo and Jo", SoundFile.WAV)), shelf.got.map { Triple(it.first.title, it.first.artist, it.second) })

        // A song goes alone, unless he says otherwise.
        tomo.model.jams.startNew()
        tomo.model.deleteSong(id, recordings = false)
        assertEquals(emptyList(), tomo.jams.saved)
        assertEquals(listOf("Porch at night", "Recording from"), tomo.kept.map(performances::nameOf).map { it.take(14) })

        tomo.hit(0); wait()
        tomo.model.jams.save("Gone")
        tomo.model.jams.mix(1); wait()
        assertEquals(3, tomo.kept.size)
        tomo.model.deleteSong(tomo.jams.open!!.id, recordings = true)
        assertEquals(2, tomo.kept.size)
        assertEquals(1, tomo.hits, "what he hears goes on")
    }

    @Test
    fun a_recording_lives_without_its_words() = test {
        val tomo = tomo()
        tomo.hit(0); wait()
        tomo.model.jams.save("Porch")
        repeat(3) { tomo.model.jams.mix(1); wait() }
        val files = folder.listFiles()!!.filter { it.name.endsWith(".json") }.sortedBy { it.name }
        assertEquals(3, files.size)
        files[0].delete()
        files[1].writeText("{ half of ")
        val again = PerformanceFiles(folder).also { it.repair() }.all()
        assertEquals(listOf("Porch", null, null), again.map { it.about.songName })
        assertTrue(again.all { it.seconds > 0 })
        PerformanceFiles(folder).run { again.forEach { delete(it.id) } }
        assertEquals(emptyList(), folder.list()!!.toList())
    }

    @Test
    fun jamming_on_and_hearing_a_song_from_the_list() = test {
        val tomo = tomo()
        tomo.hit(0); wait()
        tomo.model.jams.save("Porch")
        val id = tomo.jams.open!!.id
        tomo.model.startSong()
        assertEquals(THIS_SONG, tomo.model.ui.value.song)
        tomo.model.hearSong(id)
        tomo.run(.2)
        assertTrue(tomo.tape.playing)
        assertEquals("Porch", tomo.jams.open?.name)
        tomo.model.hearSong(id)
        tomo.run(.2)
        assertTrue(!tomo.tape.playing)
        tomo.model.openPage(com.emilioeh.tomo.ui.Page.SONGS)
        tomo.model.jamOn(id)
        assertEquals(com.emilioeh.tomo.ui.Page.PLAY, tomo.model.ui.value.page)
    }
}
