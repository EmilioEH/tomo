package com.emilioeh.tomo.data.audio

import com.emilioeh.tomo.audio.groove.PartSound
import com.emilioeh.tomo.audio.recorded.Pack
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The files that come with the app fit the sounds that want them. Whether a phone can decode them only a phone can tell. */
class InstrumentFilesTest {
    private val folder = File("src/main/assets/instruments")
    private val packs = PartSound.entries.mapNotNull { it.pack }.filterNot { it.made }.map { it.file }

    @Test
    fun every_recorded_sound_has_its_files_and_no_file_is_left_over() {
        assertEquals(16, packs.toSet().size)
        assertEquals(packs.flatMap { name ->
            val parts = Pack.parts(File(folder, "$name.txt").readText()).size
            (1..parts).map { if (it == 1) "$name.ogg" else "$name-$it.ogg" } + "$name.txt"
        }.toSortedSet(), folder.list()!!.toSortedSet())
    }

    @Test
    fun every_note_and_every_pad_has_a_recording() {
        for (name in packs) {
            val lines = File(folder, "$name.txt").readLines().filter { it.isNotBlank() }.map { it.split(" ") }
            val (_, frames) = Pack.shape(File(folder, "$name.txt").readText()).also { assertNotNull(name, it) }!!
            assertTrue(name, lines.filter { it[0] == "zone" || it[0] == "hit" }.all { it[it.size - 2].toInt() >= 4_800 && it[it.size - 2].toInt() + it.last().toInt() <= frames })
            if (lines[0][0] == "kit") {
                for (pad in 0..3) assertTrue("$name $pad", lines.any { it[0] == "hit" && it[1] == "$pad" && it[2] == "127" })
            } else {
                for (note in 21..108) for (velocity in listOf(1, 40, 80, 100, 127)) assertTrue(
                    "$name has nothing for $note at $velocity",
                    lines.any { it[0] == "zone" && note in it[1].toInt()..it[2].toInt() && velocity in it[3].toInt()..it[4].toInt() },
                )
            }
        }
    }

    @Test
    fun they_stay_small() = assertTrue(folder.listFiles()!!.sumOf { it.length() } < 15_000_000)

    @Test
    fun whoever_asks_for_a_credit_gets_it() {
        val credits = File("src/main/assets/instruments-credits.txt").readText()
        for (name in listOf("Greg Sullivan", "creativecommons.org/licenses/by/3.0", "Meta Open Sound", "Versilian", "Karoryfer", "Emilie Gillet", "WITHOUT WARRANTY OF ANY KIND")) assertTrue(name, name in credits)
    }
}
