package com.emilioeh.tomo.groove

import com.emilioeh.tomo.Rig
import com.emilioeh.tomo.audio.groove.HisKit
import com.emilioeh.tomo.audio.groove.PartSound
import com.emilioeh.tomo.audio.groove.PlayPart
import com.emilioeh.tomo.audio.groove.SetPartSound
import com.emilioeh.tomo.contracts.DrumVoice.CLAP
import com.emilioeh.tomo.contracts.DrumVoice.CLOSED_HAT
import com.emilioeh.tomo.contracts.DrumVoice.KICK
import com.emilioeh.tomo.contracts.DrumVoice.SNARE
import com.emilioeh.tomo.contracts.GroovePart
import com.emilioeh.tomo.contracts.GroovePart.DRUMS
import com.emilioeh.tomo.contracts.OwnKind
import com.emilioeh.tomo.data.audio.Instruments
import com.emilioeh.tomo.fakes.InMemorySessionStore
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking

/** He puts a kit together, drum by drum: on its track, in a song, and kept for any song. */
class KitModelTest {
    private val sessions = InMemorySessionStore()

    /** Recordings that take their time, one for each kit that is asked for. */
    private var slow: MutableList<CompletableDeferred<Unit>>? = null
    private val rig = Rig(CoroutineScope(Dispatchers.Unconfined), Dispatchers.Unconfined, sessions, instruments = Instruments { slow?.let { all -> CompletableDeferred<Unit>().also { all += it }.await() }; true })
    private val model = rig.model
    private val kit = model.kit
    private val groove = model.groove
    private val own = model.own
    private fun now(part: GroovePart = DRUMS) = groove.state.value.of(part)
    private fun sent(part: GroovePart = DRUMS): HisKit? = rig.phone.posted.filterIsInstance<SetPartSound>().last { it.part == part }.kit
    private fun kits(part: GroovePart = DRUMS) = sent(part)!!.pads.map { it.kit }

    @Test
    fun this_hat_with_this_bass_drum() {
        model.setPartSound(PartSound.HIP_HOP_KIT, DRUMS)
        kit.open(DRUMS)
        assertNull(now().own, "looking changes nothing")
        kit.pick(DrumOf(PartSound.TRAP_KIT, KICK))
        assertTrue(rig.phone.posted.last() is PlayPart, "he hears it at once, after it is there")
        assertEquals(PartSound.TRAP_KIT, kits()[0])
        kit.choose(CLOSED_HAT)
        kit.pick(DrumOf(PartSound.JAZZ_KIT, CLOSED_HAT))
        assertEquals(listOf(PartSound.TRAP_KIT, PartSound.HIP_HOP_KIT, PartSound.JAZZ_KIT, PartSound.HIP_HOP_KIT), kits())
        assertEquals("Your kit", now().soundName)
        assertEquals("Ride", groove.state.value.drumPads(DRUMS)[2])
        assertTrue(own.worthKeeping(DRUMS))
        assertEquals("My kit", own.usualName(DRUMS))
        own.keep(DRUMS, "Thump")
        val kept = own.state.value.kept.single()
        assertEquals(OwnKind.KIT to "Thump", kept.kind to kept.name)
        assertEquals("Thump", now().soundName)
        assertFalse(own.worthKeeping(DRUMS))
    }

    @Test
    fun a_slow_kit_waits_and_the_last_pick_counts() {
        kit.open(DRUMS)
        val all = mutableListOf<CompletableDeferred<Unit>>()
        slow = all
        kit.pick(DrumOf(PartSound.JAZZ_KIT, KICK))
        assertEquals(DrumOf(PartSound.JAZZ_KIT, KICK), kit.state.value.opening)
        kit.pick(DrumOf(PartSound.LO_FI_KIT, KICK))
        all[0].complete(Unit)
        assertNull(now().own)
        all[1].complete(Unit)
        assertNull(kit.state.value.opening)
        assertEquals(PartSound.LO_FI_KIT, kits()[0])
    }

    @Test
    fun he_need_not_wait_for_a_slow_kit_before_the_next_drum() {
        kit.open(DRUMS)
        val all = mutableListOf<CompletableDeferred<Unit>>()
        slow = all
        kit.pick(DrumOf(PartSound.HIP_HOP_KIT, KICK))
        kit.choose(SNARE)
        kit.pick(DrumOf(PartSound.TRAP_KIT, SNARE))
        kit.setLoudness(SNARE, .5f)
        kit.close()
        all[0].complete(Unit)
        all[1].complete(Unit)
        assertEquals(listOf(PartSound.HIP_HOP_KIT, PartSound.TRAP_KIT), kits().take(2))

        kit.open(DRUMS)
        kit.pick(DrumOf(PartSound.PERCUSSION, KICK))
        model.setPartSound(PartSound.JAZZ_KIT, DRUMS)
        all[2].complete(Unit)
        assertNull(now().own, "another kit he takes meanwhile is that kit")
    }

    @Test
    fun his_sound_goes_in_as_it_is_and_every_song_can_have_it() = runBlocking {
        rig.recordSound()
        val slot = model.sound.state.value.sounds.indexOfFirst { it != null }
        val name = model.sound.state.value.sounds[slot]!!.name
        kit.open(DRUMS)
        kit.choose(SNARE)
        kit.pick(slot)
        kit.choose(CLAP)
        kit.pick(slot)
        assertEquals(1, now().own!!.pads.map { it.sample!!.pcm }.toSet().size, "one recording for both")
        assertEquals(name, groove.state.value.drumPads(DRUMS)[1])
        own.keep(DRUMS, "Door kit")
        val kept = own.state.value.kept.single()
        assertEquals(1, rig.own.pcm(kept.id).size)
        model.jams.save("Doors")
        val id = model.jams.state.value.saved.single { it.name == "Doors" }.id

        model.sound.erase()
        model.jams.startNew()
        assertNull(now().own)
        assertNull(sent())
        model.addTrack(DRUMS)
        val added = groove.part
        model.setPartSound(kept, added)
        assertNotNull(sent(added)!!.pads[1].sample)
        assertNull(sent(added)!!.pads[0].sample)
        assertFalse(own.changed(added))
        model.jams.save("Other doors")
        val other = model.jams.state.value.saved.single { it.name == "Other doors" }.id

        own.delete(kept.id)
        model.jams.open(id)
        assertNotNull(sent()!!.pads[3].sample, "the song has its own copy")
        model.jams.open(other)
        assertNotNull(sent(added)!!.pads[1].sample, "and so has another song that he put it in")
        model.jams.open(id)
        assertEquals("Door kit", now().soundName)
        assertTrue(own.worthKeeping(DRUMS), "and he can keep it again")
        own.keep(DRUMS, "Door kit")
        assertEquals(1, rig.own.pcm(own.state.value.kept.single().id).size)
    }

    @Test
    fun a_drum_is_as_loud_as_the_one_it_replaces_and_he_can_change_that() {
        rig.recordSound()
        val slot = model.sound.state.value.sounds.indexOfFirst { it != null }
        model.setPartSound(PartSound.DRUM_KIT, DRUMS)
        kit.open(DRUMS)
        kit.choose(SNARE)
        kit.pick(slot)
        val even = sent()!!.pads[1].level
        kit.setLoudness(SNARE, .5f)
        assertEquals(even / 2, sent()!!.pads[1].level, .01f)
        assertEquals(.5f, kit.state.value.loudness[SNARE])
        kit.pick(DrumOf(PartSound.DRUM_KIT, SNARE))
        assertEquals(.5f, sent()!!.pads[1].level, .01f, "how loud he made it goes for the next one, too")
        kit.close()
        kit.open(DRUMS)
        assertEquals(.5f, kit.state.value.loudness.getValue(SNARE), .02f, "and he finds it again")
        kit.setLoudness(SNARE, 1f)
        assertNull(now().own, "all as it was is no kit of his")
        assertNull(sent())
    }

    @Test
    fun all_from_one_kit_again_and_back() {
        groove.shape(DRUMS, "pitch", .8f)
        kit.open(DRUMS)
        kit.pick(DrumOf(PartSound.TRAP_KIT, KICK))
        assertEquals(mapOf("pitch" to .8f), now().own!!.shape)
        kit.startOver(model::plainDrums)
        assertNull(sent())
        assertEquals(mapOf("pitch" to .8f), now().own!!.shape, "how he shaped them stays")
        model.takeSoundBack(DRUMS)
        assertEquals(PartSound.TRAP_KIT, kits()[0])
        model.resetSound(DRUMS)
        assertTrue(now().own!!.shape.isEmpty() && now().isHisKit, "and the sliders go back without the drums")
        model.setPartSound(PartSound.JAZZ_KIT, DRUMS)
        assertNull(sent(), "another kit is that kit")
    }

    @Test
    fun a_copied_track_has_it_and_each_goes_its_own_way() {
        kit.open(DRUMS)
        kit.pick(DrumOf(PartSound.TRAP_KIT, KICK))
        model.copyTrack(DRUMS)
        val copy = groove.part
        assertEquals(PartSound.TRAP_KIT, kits(copy)[0])
        kit.open(copy)
        kit.pick(DrumOf(PartSound.JAZZ_KIT, KICK))
        assertEquals(PartSound.JAZZ_KIT, kits(copy)[0])
        assertEquals(PartSound.TRAP_KIT, kits()[0])
    }
}
