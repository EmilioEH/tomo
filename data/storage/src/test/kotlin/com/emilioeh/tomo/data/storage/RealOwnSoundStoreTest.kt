package com.emilioeh.tomo.data.storage

import com.emilioeh.tomo.contracts.DrumVoice
import com.emilioeh.tomo.contracts.GroovePart
import com.emilioeh.tomo.contracts.OwnKind
import com.emilioeh.tomo.contracts.OwnPad
import com.emilioeh.tomo.contracts.OwnSound
import com.emilioeh.tomo.contracts.SampleDoc
import com.emilioeh.tomo.contracts.SampleMode
import com.emilioeh.tomo.fakes.TonePcmSource
import java.io.File
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

class RealOwnSoundStoreTest {
    private val dir: File = Files.createTempDirectory("tomo-own-test").toFile()
    private val bass = OwnSound("own-1", name = "Night bus", like = GroovePart.BASS, sound = "ROUND_BASS", shape = mapOf("bright" to .2f, "length" to 1f), fx = mapOf("dirt" to .5f, "dirtKind" to .1f))
    private val clap = SampleDoc(3, "Door", "own-a", 10, 400, SampleMode.ONE_SHOT, reversed = true, normalized = false)
    private val kit = OwnSound(
        "own-2", OwnKind.KIT, "Night bus", GroovePart.DRUMS, "JAZZ_KIT",
        pads = listOf(OwnPad(DrumVoice.KICK, "HOUSE_KIT", DrumVoice.KICK, level = .7f), OwnPad(DrumVoice.CLAP, sample = clap), OwnPad(DrumVoice.SNARE, sample = clap.copy(startFrame = 0))),
    )
    private val tone = TonePcmSource(hz = 220.0, channels = 2, frames = 512)

    private fun open() = RealOwnSoundStore(dir)
    private fun kept() = runBlocking { open().all.first() }

    @AfterTest
    fun tearDown() {
        dir.deleteRecursively()
    }

    @Test
    fun two_with_the_same_name_come_back_as_they_were_the_newest_first() = runBlocking {
        val store = open()
        assertTrue(store.save(bass).isSuccess)
        assertTrue(store.save(kit, mapOf("own-a" to tone, "nobody-needs-it" to tone)).isSuccess)
        assertEquals(listOf(kit, bass), store.all.first())
        assertEquals(listOf(kit, bass), kept())
        assertEquals(setOf("own-a"), open().pcm("own-2").keys)
        assertEquals(512, open().pcm("own-2").getValue("own-a").frames)
        assertEquals(listOf("own-a.wav", "sound.json"), File(dir, "own-2").list()!!.sorted())
    }

    @Test
    fun a_change_takes_its_place_and_keeps_the_recordings_that_are_there() = runBlocking {
        val store = open()
        store.save(kit, mapOf("own-a" to tone))
        assertTrue(store.save(kit.copy(name = "Late bus")).isSuccess)
        assertEquals(listOf("Late bus"), kept().map { it.name })
        assertEquals(512, store.pcm("own-2").getValue("own-a").frames)
        val needsMore = kit.copy(pads = kit.pads + OwnPad(DrumVoice.CLOSED_HAT, sample = clap.copy(pcm = "own-b")))
        assertTrue(store.save(needsMore).isFailure, "a recording that nobody has")
        assertEquals(listOf("Late bus"), kept().map { it.name }, "and what was there stays")
        assertTrue(store.delete("own-2").isSuccess)
        assertTrue(kept().isEmpty() && dir.list()!!.isEmpty())
    }

    @Test
    fun what_this_version_cannot_read_is_left_out_and_never_deleted() = runBlocking {
        val store = open()
        store.save(bass)
        fun put(id: String, text: String) = File(dir, id).apply { mkdirs() }.resolve("sound.json").writeText(text)
        val good = File(dir, "own-1/sound.json").readText()
        put("own-3", "{ half of")
        put("own-4", good.replace("INSTRUMENT", "CHOIR"))
        put("own-5", good.replace("\"BASS\"", "\"NINTH\""))
        put("own-6", good.replace("\"bright\": 0.2", "\"bright\": 7.5, \"sparkle\": 0.4").replace("\"name\"", "\"smell\": \"roses\", \"name\""))
        File(dir, "own-7").mkdirs()
        val all = kept()
        assertEquals(listOf("own-6", "own-1"), all.map { it.id })
        assertEquals(mapOf("bright" to 1f, "sparkle" to .4f, "length" to 1f), all.first().shape, "no more than there is, and what a newer one knows stays")
        open().save(bass.copy(name = "Other"))
        assertEquals((1..7).map { "own-$it" }.filter { it != "own-2" }, dir.list()!!.sorted())
    }

    @Test
    fun numbers_that_are_none_are_dropped() = runBlocking {
        assertTrue(open().save(bass.copy(shape = mapOf("bright" to Float.NaN, "start" to -3f), fx = mapOf("dirt" to Float.POSITIVE_INFINITY))).isSuccess)
        assertEquals(mapOf("start" to 0f) to emptyMap(), kept().single().let { it.shape to it.fx })
        val loud = listOf(Float.NaN, -1f, .5f, 99f).map { OwnPad(DrumVoice.KICK, "HOUSE_KIT", DrumVoice.KICK, level = it) }
        assertTrue(open().save(kit.copy(pads = loud)).isSuccess)
        assertEquals(listOf(1f, 0f, .5f, OwnPad.LOUDEST), kept().first().pads.map { it.level })
    }

    @Test
    fun the_newest_is_first_however_long_ago_the_others_are() = runBlocking {
        val ids = listOf(9L, 10L, 1_798_000_000_000L).map(OwnSound::idAt)
        for (id in ids.shuffled()) assertTrue(open().save(bass.copy(id = id)).isSuccess)
        assertEquals(ids.reversed(), kept().map { it.id })
    }

    @Test
    fun a_name_can_never_lead_out_of_the_folder() = runBlocking {
        for (id in listOf("", "..", "../x", "a/b", ".hidden", "a.tmp")) {
            assertTrue(open().save(bass.copy(id = id)).isFailure, id)
            assertTrue(open().delete(id).isFailure, id)
        }
        assertTrue(open().save(kit.copy(pads = listOf(OwnPad(DrumVoice.KICK, sample = clap.copy(pcm = "../x")))), mapOf("../x" to tone)).isFailure)
        assertTrue(kept().isEmpty())
    }

    @Test
    fun wherever_tomo_is_closed_while_it_saves_one_of_both_is_whole() = runBlocking {
        open().save(bass)
        fun put(id: String, name: String) = File(dir, id).apply { deleteRecursively(); mkdirs() }.resolve("sound.json").writeText(File(dir, "own-1/sound.json").takeIf { it.exists() }?.readText()?.replace("Night bus", name) ?: name)
        // While the new one is written.
        File(dir, "own-1.tmp").mkdirs()
        assertEquals(listOf("Night bus"), kept().map { it.name })
        assertFalse(File(dir, "own-1.tmp").exists())
        // After the old one has made way.
        put("own-1.tmp", "New")
        File(dir, "own-1").renameTo(File(dir, "own-1.bak"))
        assertEquals(listOf("New"), kept().map { it.name })
        // The same, but half of the new one is gone.
        File(dir, "own-1.tmp").mkdirs()
        File(dir, "own-1").renameTo(File(dir, "own-1.bak"))
        assertEquals(listOf("New"), kept().map { it.name })
        // Before the old one is gone.
        put("own-1.bak", "Older")
        assertEquals(listOf("New"), kept().map { it.name })
        assertEquals(listOf("own-1"), dir.list()!!.toList())
        // The very first time, there is nothing yet.
        File(dir, "own-9.tmp").mkdirs()
        assertEquals(listOf("own-1"), kept().map { it.id })
    }
}
