package com.emilioeh.tomo.groove

import com.emilioeh.tomo.audio.groove.PartSound
import com.emilioeh.tomo.audio.sampler.SampleEdits
import com.emilioeh.tomo.audio.sampler.Sound
import com.emilioeh.tomo.contracts.DrumVoice.CLAP
import com.emilioeh.tomo.contracts.DrumVoice.KICK
import com.emilioeh.tomo.contracts.DrumVoice.SNARE
import com.emilioeh.tomo.contracts.OwnPad
import com.emilioeh.tomo.contracts.PcmSource
import com.emilioeh.tomo.recording
import java.nio.ShortBuffer
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The recordings that his kits in a song need. */
class PadSoundsTest {
    private val here = PadSounds()
    private fun again(sound: Sound) = Sound.of(object : PcmSource by sound {
        override fun read(startFrame: Int, dest: ShortBuffer, frameCount: Int) = sound.read(startFrame, dest, frameCount)
    })!!

    @Test
    fun one_recording_has_one_name_even_when_it_was_read_twice() {
        val door = recording(1)
        val name = here.nameOf(door)
        assertEquals(name, here.nameOf(door))
        assertEquals(name, here.nameOf(again(door)))
        assertNotEquals(name, here.nameOf(recording(2)))
    }

    @Test
    fun two_kept_kits_that_call_their_sounds_the_same_do_not_mix() {
        fun kept(seconds: Int) = kitFrom(PartSound.JAZZ_KIT).with(OwnPad(KICK, sample = SampleEdits(recording(seconds)).asPad("Door", "own-1")))
        val first = here.take(kept(1), mapOf("own-1" to recording(1)))
        val second = here.take(kept(2), mapOf("own-1" to recording(2)))
        val names = (first.pads + second.pads).map { it.sample!!.pcm }
        assertEquals(2, names.toSet().size)
        assertEquals(listOf(recording(1).frames, recording(2).frames), names.map { here[it]!!.frames })
        assertEquals(names.take(1).toSet(), here.of(first).keys)
        assertEquals(kept(1).pads.withoutNames(), first.pads.withoutNames())
    }

    @Test
    fun a_pad_whose_recording_is_lost_goes() {
        val kept = kitFrom(PartSound.JAZZ_KIT).with(OwnPad(KICK, "TRAP_KIT", KICK)).with(OwnPad(SNARE, sample = SampleEdits(recording(1)).asPad("Door", "own-1")))
        assertEquals(listOf(KICK), here.take(kept, emptyMap()).pads.map { it.drum })
    }

    @Test
    fun higher_and_as_long_is_made_once_and_before_it_is_like_a_tape() {
        val sample = SampleEdits(recording(1), pitchCents = 700, keepsLength = true).asPad("Door", here.nameOf(recording(1)))
        val own = kitFrom(PartSound.JAZZ_KIT).with(OwnPad(CLAP, sample = sample))
        assertTrue(here.waits(own))
        assertNull(here.edits(sample)!!.inLength)
        here.make(own)
        assertFalse(here.waits(own))
        assertEquals(here.edits(sample)!!.inLength, own.toKit(here::edits).pads[3].sample!!.inLength)
        assertTrue(here.edits(sample)!!.inLength != null)
    }
}
