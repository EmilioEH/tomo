package com.emilioeh.tomo.groove

import com.emilioeh.tomo.Rig
import com.emilioeh.tomo.audio.fx.DirtKind
import com.emilioeh.tomo.audio.fx.FxKnob
import com.emilioeh.tomo.audio.groove.PartSound
import com.emilioeh.tomo.audio.groove.SetPartSound
import com.emilioeh.tomo.contracts.DrumVoice
import com.emilioeh.tomo.contracts.GroovePart.BASS
import com.emilioeh.tomo.contracts.GroovePart.DRUMS
import com.emilioeh.tomo.contracts.GroovePart.LEAD
import com.emilioeh.tomo.contracts.OwnKind
import com.emilioeh.tomo.contracts.OwnPad
import com.emilioeh.tomo.contracts.OwnSound
import com.emilioeh.tomo.contracts.GroovePart
import com.emilioeh.tomo.fakes.InMemorySessionStore
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking

/** What he makes of a sound: on its track, in a song, and kept for any song. */
class OwnSoundsTest {
    private val sessions = InMemorySessionStore()
    private val rig = Rig(CoroutineScope(Dispatchers.Unconfined), Dispatchers.Unconfined, sessions)
    private val model = rig.model
    private val groove = model.groove
    private val own = model.own
    private fun now(part: GroovePart = BASS) = groove.state.value.of(part)
    private fun dirt(part: GroovePart = BASS) = model.sound.state.value.trackFx(part.ordinal, FxKnob.DIRT)
    private fun lastSent(part: GroovePart) = rig.phone.posted.filterIsInstance<SetPartSound>().last { it.part == part }
    private fun shapeSent(part: GroovePart = BASS) = lastSent(part).shaped?.shape.orEmpty()

    @Test
    fun it_is_heard_at_once_and_goes_back_to_nothing() {
        groove.shape(BASS, "bright", .9f)
        assertEquals(mapOf("bright" to .9f), shapeSent())
        groove.shape(BASS, "length", .1f)
        assertEquals(mapOf("bright" to .9f, "length" to .1f), shapeSent())
        assertNotNull(groove.describe(), "a song has something to keep")
        groove.shape(BASS, "bright", .5f)
        groove.shape(BASS, "length", .5f)
        assertNull(now().own, "all back where it began is no change")
        assertNull(lastSent(BASS).shaped)
        assertNull(groove.describe(), "so the song is as old as before")
    }

    @Test
    fun one_tap_brings_the_first_sound_back() {
        groove.shape(BASS, "thick", 1f)
        model.resetSound(BASS)
        assertNull(now().own)
        assertNull(lastSent(BASS).shaped)
        model.takeSoundBack(BASS)
        assertEquals(mapOf("thick" to 1f), now().own?.shape, "and a second thought too")
    }

    @Test
    fun trying_the_next_sound_does_not_lose_what_he_made() {
        groove.shape(BASS, "thick", 1f)
        model.setPartSound(PartSound.WARM_BASS, BASS)
        assertNull(now().own)
        assertNull(lastSent(BASS).shaped, "each sound has its own")
        model.setPartSound(PartSound.ROUND_BASS, BASS)
        assertEquals(mapOf("thick" to 1f), now().own?.shape)
        assertEquals(mapOf("thick" to 1f), shapeSent())
    }

    @Test
    fun a_kept_one_brings_its_distortion_and_one_undo_takes_both_away() {
        groove.shape(BASS, "bright", .9f)
        model.sound.setTrackFx(BASS.ordinal, FxKnob.DIRT, .6f)
        model.sound.setTrackFx(BASS.ordinal, FxKnob.DIRT_KIND, DirtKind.FUZZ.knob)
        own.keep(BASS, "Angry whale")
        val kept = own.state.value.kept.single()
        assertEquals(mapOf("dirt" to .6f, "dirtKind" to DirtKind.FUZZ.knob), kept.fx)
        assertEquals("Angry whale", now().soundName)
        assertTrue(now().own!!.fx.isEmpty(), "in a song that is the track's")
        assertFalse(own.worthKeeping(BASS))

        model.setPartSound(PartSound.WARM_BASS, BASS)
        assertEquals(0f, dirt(), "it goes with the sound that brought it")
        model.setPartSound(kept, BASS)
        assertEquals(.6f, dirt())
        assertEquals(DirtKind.FUZZ, model.sound.state.value.dirtKind(BASS.ordinal))
        assertEquals(PartSound.ROUND_BASS, now().sound)
        assertEquals(mapOf("bright" to .9f), shapeSent())
        model.takeSoundBack(BASS)
        assertEquals(PartSound.WARM_BASS, now().sound)
        assertNull(now().own)
        assertEquals(0f, dirt())
        assertFalse(BASS in own.state.value.back)
    }

    @Test
    fun distortion_of_his_own_stays_when_he_goes_to_another_sound() {
        model.sound.setTrackFx(BASS.ordinal, FxKnob.DIRT, .4f)
        model.setPartSound(PartSound.WARM_BASS, BASS)
        assertEquals(.4f, dirt())
    }

    @Test
    fun changes_go_into_the_old_one_or_into_a_new_one() {
        groove.shape(BASS, "bright", .9f)
        own.keep(BASS, "Whale")
        groove.shape(BASS, "bright", .2f)
        assertTrue(own.changed(BASS))
        own.keep(BASS, "Whale", over = true)
        assertEquals(listOf(.2f), own.state.value.kept.map { it.shape["bright"] })
        groove.shape(BASS, "bright", .7f)
        own.keep(BASS, "Whale 2")
        assertEquals(listOf("Whale 2" to .7f, "Whale" to .2f), own.state.value.kept.map { it.name to it.shape["bright"] })
        assertEquals("Whale 2", now().soundName)
        groove.shape(BASS, "bright", .1f)
        model.resetSound(BASS)
        assertEquals(.7f, now().own?.shape?.get("bright"), "back to how he kept it")
        model.resetSound(BASS)
        assertNull(now().own, "and then to how it was made")
    }

    @Test
    fun a_song_keeps_its_own_when_the_kept_one_changes_or_goes() = runBlocking {
        groove.shape(BASS, "bright", .9f)
        own.keep(BASS, "Whale")
        model.jams.save("With a whale")
        val id = model.jams.state.value.saved.single { it.name == "With a whale" }.id
        model.jams.startNew()
        assertNull(now().own)
        val kept = own.state.value.kept.single()
        model.setPartSound(kept, BASS)
        groove.shape(BASS, "bright", .1f)
        own.keep(BASS, "Whale", over = true)
        own.delete(kept.id)
        model.jams.open(id)
        assertEquals(mapOf("bright" to .9f), now().own?.shape)
        assertEquals("Whale", now().soundName)
        assertEquals(mapOf("bright" to .9f), shapeSent())
        assertTrue(own.worthKeeping(BASS), "he can keep it again")
    }

    @Test
    fun a_copy_and_a_track_that_goes() {
        groove.shape(BASS, "thick", .8f)
        model.sound.setTrackFx(BASS.ordinal, FxKnob.DIRT, .5f)
        model.sound.setTrackFx(BASS.ordinal, FxKnob.DIRT_KIND, DirtKind.CRUSHED.knob)
        model.copyTrack(BASS)
        val copy = groove.part
        assertEquals(mapOf("thick" to .8f), shapeSent(copy))
        assertEquals(.5f, dirt(copy))
        assertEquals(DirtKind.CRUSHED, model.sound.state.value.dirtKind(copy.ordinal))
        groove.shape(copy, "thick", .1f)
        assertEquals(.8f, now().own?.shape?.get("thick"), "each goes its own way")
        model.removeTrack(copy)
        model.addTrack(BASS)
        assertNull(now(copy).own)
        assertNull(lastSent(copy).shaped)
        assertEquals(0f, dirt(copy))
        assertEquals(DirtKind.CRUNCH, model.sound.state.value.dirtKind(copy.ordinal))
    }

    @Test
    fun one_drum_alone() {
        groove.shape(DRUMS, com.emilioeh.tomo.audio.ShapeKnob.PITCH.of(DrumVoice.SNARE), .9f)
        assertEquals(mapOf("1.pitch" to .9f), shapeSent(DRUMS))
        model.setPartSound(PartSound.TRAP_KIT, DRUMS)
        assertNull(now(DRUMS).own)
    }

    @Test
    fun what_a_later_tomo_put_there_comes_back_when_it_is_saved_again() = runBlocking {
        val kit = OwnSound("own-1", OwnKind.KIT, "Mixed", DRUMS, PartSound.TRAP_KIT.name, mapOf("tone" to .3f, "sparkle" to .7f), pads = listOf(OwnPad(DrumVoice.KICK, PartSound.JAZZ_KIT.name, DrumVoice.KICK)))
        groove.shape(LEAD, "wobble", .4f)
        val doc = groove.describe()!!
        groove.load(doc.copy(parts = doc.parts.map { if (it.part == DRUMS) it.copy(sound = kit.sound, own = kit) else it }))
        assertEquals(PartSound.TRAP_KIT, now(DRUMS).sound)
        assertEquals(.3f, shapeSent(DRUMS)["tone"])
        assertEquals(kit, groove.describe()!!.parts.first { it.part == DRUMS }.own)
        assertEquals(mapOf("wobble" to .4f), groove.describe()!!.parts.first { it.part == LEAD }.own?.shape)
        // One for another kind of track has no place here.
        groove.load(doc.copy(parts = doc.parts.map { if (it.part == BASS) it.copy(own = kit) else it }))
        assertNull(now(BASS).own)
    }

    @Test
    fun names_are_made_for_him_and_never_the_same() {
        assertEquals("My round bass", own.usualName(BASS))
        groove.shape(BASS, "bright", .9f)
        own.keep(BASS, own.usualName(BASS))
        assertEquals("My round bass 2", own.usualName(BASS))
        own.rename(own.state.value.kept.single().id, "  Low   friend ")
        assertEquals("Low friend", now().soundName)
        own.keep(BASS, "   ")
        assertEquals("My round bass", own.state.value.kept.first().name)
    }
}
