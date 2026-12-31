package com.emilioeh.tomo.groove

import com.emilioeh.tomo.audio.groove.PartSound
import com.emilioeh.tomo.audio.sampler.SampleEdits
import com.emilioeh.tomo.contracts.DrumVoice
import com.emilioeh.tomo.contracts.DrumVoice.CLAP
import com.emilioeh.tomo.contracts.DrumVoice.CLOSED_HAT
import com.emilioeh.tomo.contracts.DrumVoice.KICK
import com.emilioeh.tomo.contracts.DrumVoice.SNARE
import com.emilioeh.tomo.contracts.OwnPad
import com.emilioeh.tomo.contracts.SampleMode
import com.emilioeh.tomo.recording
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

/** How a kit of his is written down, and what it plays. */
class KitsTest {
    @Test
    fun every_kit_offers_its_drum_and_what_is_called_the_same() {
        for (drum in DrumVoice.entries) {
            val all = drumsFor(drum)
            assertEquals(PartSound.of(com.emilioeh.tomo.contracts.GroovePart.DRUMS), all.map { it.kit }.take(11))
            assertEquals(all.size, all.toSet().size)
        }
        assertTrue(DrumOf(PartSound.HOUSE_KIT, SNARE) in drumsFor(CLAP), "the clap of House lies where others have the snare")
        assertTrue(drumsFor(CLOSED_HAT).none { it.word == "Open hat" })
    }

    @Test
    fun only_what_he_changed_is_written_down() {
        val jazz = kitFrom(PartSound.JAZZ_KIT)
        val his = jazz.with(OwnPad(KICK, "TRAP_KIT", KICK)).with(OwnPad(CLAP, "HOUSE_KIT", SNARE, level = .5f))
        assertEquals(listOf(KICK, CLAP), his.pads.map { it.drum })
        val kit = his.toKit { null }
        assertEquals(listOf(PartSound.TRAP_KIT, PartSound.JAZZ_KIT, PartSound.JAZZ_KIT, PartSound.HOUSE_KIT), kit.pads.map { it.kit })
        assertEquals(listOf(KICK, SNARE, CLOSED_HAT, SNARE), kit.pads.map { it.from })
        assertEquals(.5f, kit.pads[3].level)
        assertEquals(jazz, his.with(OwnPad(KICK, "JAZZ_KIT", KICK)).with(OwnPad(CLAP, "JAZZ_KIT")))
        assertEquals(setOf(PartSound.TRAP_KIT, PartSound.JAZZ_KIT, PartSound.HOUSE_KIT), kit.sounds.toSet())
    }

    @Test
    fun a_sound_of_his_is_as_it_was_when_he_put_it_in() {
        val door = SampleEdits(recording(2), 1_000, 40_000, SampleMode.LOOP, reversed = true, normalized = true, pitchCents = -300)
        val his = kitFrom(PartSound.DRUM_KIT).with(OwnPad(SNARE, sample = door.asPad("Door", "any"), level = 2f))
        val kit = his.toKit { if (it == "any") door.sound else null }
        val pad = kit.pads[1]
        assertEquals(door.copy(mode = SampleMode.ONE_SHOT), pad.sample)
        assertEquals(2f, pad.level)
        assertNull(pad.title)
        val named = his.renamed(kit) { "own-7" }
        assertEquals("own-7", named.pads.single().sample!!.pcm)
        assertSame(door.sound, named.toKit { door.sound }.pads[1].sample!!.sound)
    }

    @Test
    fun what_cannot_be_read_is_the_drum_of_the_first_kit() {
        val lost = SampleEdits(recording(1)).asPad("Door", "gone")
        val his = kitFrom(PartSound.LO_FI_KIT).copy(pads = listOf(OwnPad(KICK, "KIT_FROM_TOMORROW", KICK), OwnPad(SNARE, sample = lost)))
        val kit = his.toKit { null }
        assertEquals(List(4) { PartSound.LO_FI_KIT }, kit.pads.map { it.kit })
        assertEquals(DrumVoice.entries.toList(), kit.pads.map { it.from })
        assertEquals(his, his.renamed(kit) { "own-1" }, "and it stays written down, for a Tomo that can")
    }
}
