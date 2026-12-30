package com.emilioeh.tomo

import com.emilioeh.tomo.audio.SoundCharacter
import com.emilioeh.tomo.contracts.FirmwareId
import com.emilioeh.tomo.contracts.LinkState
import com.emilioeh.tomo.contracts.PlayGesture
import com.emilioeh.tomo.contracts.PlaySurface
import com.emilioeh.tomo.contracts.TomoSettings
import com.emilioeh.tomo.data.audio.HostStatus
import com.emilioeh.tomo.fakes.FakeFm1Link
import com.emilioeh.tomo.fakes.InMemorySessionStore
import com.emilioeh.tomo.fakes.InMemorySettingsStore
import com.emilioeh.tomo.play.CHORD_PADS
import com.emilioeh.tomo.profiles.Profiles
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest

@OptIn(ExperimentalCoroutinesApi::class)
class TomoModelTest {
    private val link = FakeFm1Link().apply { start() }
    private val phone = FakePhoneSound()
    private val settings = InMemorySettingsStore(TomoSettings(flashChip = "UC25HQ80"))
    private val audio = FakeAudioHost(running = true)
    private var restarts = 0

    private fun TestScope.model() = TomoModel(link, phone, settings, audio, { restarts++ }, backgroundScope, InMemorySessionStore())
    private fun test(body: suspend TestScope.(TomoModel) -> Unit) = runTest(UnconfinedTestDispatcher()) { body(model()) }

    // ---- which FM-1

    @Test
    fun ask_which_firmware_shows_a_choice_once() = test { tomo ->
        link.plugInUnknown(listOf(FirmwareId.SLOOP, FirmwareId.ORBIT))
        assertEquals(Sheet.FIRMWARE, tomo.ui.value.sheet)
        tomo.closeSheet()
        assertNull(tomo.ui.value.sheet)
        tomo.setBpm(100)
        assertNull(tomo.ui.value.sheet, "not again by itself")

        tomo.openDevice()
        assertEquals(Sheet.FIRMWARE, tomo.ui.value.sheet, "the pill still offers it")
        tomo.chooseFirmware(FirmwareId.ORBIT)
        assertNull(tomo.ui.value.sheet)
        assertEquals(FirmwareId.ORBIT, (tomo.ui.value.link as LinkState.Ready).profile.id)
    }

    @Test
    fun the_pill_can_change_the_firmware_later() = test { tomo ->
        link.plugIn(Profiles.of(FirmwareId.SLOOP))
        tomo.openDevice()
        assertEquals(Sheet.DEVICE, tomo.ui.value.sheet)
        tomo.open(Sheet.FIRMWARE)
        tomo.chooseFirmware(FirmwareId.ORBIT)
        assertEquals(FirmwareId.ORBIT, (tomo.ui.value.link as LinkState.Ready).profile.id)
    }

    @Test
    fun pulling_the_cable_takes_the_question_away() = test { tomo ->
        link.plugInUnknown(listOf(FirmwareId.SLOOP, FirmwareId.ORBIT))
        link.unplug()
        assertNull(tomo.ui.value.sheet)
    }

    @Test
    fun badge_reads_uc25hq80_set_by_you() = test { tomo ->
        assertEquals("UC25HQ80 (set by you)", tomo.ui.value.badge)
        link.plugIn(Profiles.of(FirmwareId.MELODEE))
        assertEquals("UC25HQ80 (set by you)", tomo.ui.value.badge)
    }

    @Test
    fun the_profile_picks_the_play_page() = test { tomo ->
        assertEquals(PlaySurface.CHORDS_AND_RIBBON, tomo.ui.value.surface)
        link.plugIn(Profiles.of(FirmwareId.MELODEE))
        assertEquals(PlaySurface.SCALE_AND_DRUMS, tomo.ui.value.surface)
        link.plugIn(Profiles.of(FirmwareId.LOOM8))
        assertEquals(PlaySurface.THROWS_AND_SCENES, tomo.ui.value.surface)
    }

    @Test
    fun plugging_in_clears_what_was_held_on_the_screen() = test { tomo ->
        tomo.play.setHold(true)
        tomo.play.chordDown(1, CHORD_PADS[0])
        link.plugIn(Profiles.of(FirmwareId.FOMNI))
        assertNull(tomo.play.state.value.chord)
    }

    // ---- tempo

    @Test
    fun typing_a_tempo_stays_between_60_and_200() = test { tomo ->
        tomo.setBpm(120)
        assertEquals(120, tomo.ui.value.bpm)
        assertEquals(120.0, phone.clock.bpm)
        tomo.setBpm(12)
        assertEquals(60, tomo.ui.value.bpm)
        tomo.setBpm(900)
        assertEquals(200, tomo.ui.value.bpm)
    }

    @Test
    fun four_taps_give_120() = test { tomo ->
        for (tap in 0..3) tomo.tapTempo(tap * 500_000_000L)
        assertEquals(120, tomo.ui.value.bpm)
    }

    @Test
    fun the_metronome_starts_and_stops_the_beat() = test { tomo ->
        assertFalse(phone.clock.running)
        tomo.setMetronome(true)
        assertTrue(phone.metronome && phone.clock.running)
        tomo.setMetronome(false)
        assertFalse(phone.metronome || phone.clock.running)
    }

    @Test
    fun the_beat_goes_on_while_the_phone_drums() = test { tomo ->
        tomo.play.setRhythm(true)
        assertTrue(phone.clock.running)
        tomo.setMetronome(true)
        tomo.setMetronome(false)
        assertTrue(phone.clock.running)
        tomo.play.setRhythm(false)
        assertFalse(phone.clock.running)
    }

    // ---- the phone's three sounds

    @Test
    fun picking_a_sound_plays_a_taste_of_it_and_remembers_it() = test { tomo ->
        assertEquals(SoundCharacter.SOFT_PIANO, tomo.ui.value.sound)
        tomo.play.chordDown(1, CHORD_PADS[1])
        tomo.play.chordUp(1)
        phone.performed.clear()

        tomo.setSound(SoundCharacter.MUSIC_BOX)
        assertEquals(SoundCharacter.MUSIC_BOX, tomo.ui.value.sound)
        assertEquals(SoundCharacter.MUSIC_BOX, phone.sound)
        assertEquals("MUSIC_BOX", settings.settings.first().previewSound)
        assertEquals(listOf<PlayGesture>(PlayGesture.PlayChord(CHORD_PADS[1])), phone.performed, "the chord the strings have")
        testScheduler.advanceTimeBy(2_000)
        assertEquals(PlayGesture.PlayChord(null), phone.performed.last())
    }

    @Test
    fun a_held_chord_goes_on_in_the_new_sound() = test { tomo ->
        tomo.play.setHold(true)
        tomo.play.chordDown(1, CHORD_PADS[1])
        tomo.play.chordUp(1)
        phone.performed.clear()
        tomo.setSound(SoundCharacter.SOFT_ORGAN)
        testScheduler.advanceTimeBy(2_000)
        assertEquals(listOf<PlayGesture>(PlayGesture.PlayChord(CHORD_PADS[1])), phone.performed)
    }

    @Test
    fun the_last_pick_is_there_after_a_restart() = runTest(UnconfinedTestDispatcher()) {
        settings.update { it.copy(previewSound = "SOFT_ORGAN") }
        val tomo = model()
        assertEquals(SoundCharacter.SOFT_ORGAN, tomo.ui.value.sound)
        assertEquals(SoundCharacter.SOFT_ORGAN, phone.sound)
        assertTrue(phone.performed.none { it is PlayGesture.PlayChord }, "without playing by itself")
    }

    @Test
    fun an_fm1_closes_the_choice_of_phone_sounds() = test { tomo ->
        tomo.open(Sheet.SOUND)
        link.plugIn(Profiles.of(FirmwareId.MELODEE))
        assertNull(tomo.ui.value.sheet)
    }

    @Test
    fun all_quiet_ends_notes_drums_and_click() = test { tomo ->
        tomo.setMetronome(true)
        tomo.play.setRhythm(true)
        tomo.play.setHold(true)
        tomo.play.chordDown(1, CHORD_PADS[1])
        assertTrue(tomo.keepsPlaying)
        tomo.allQuiet()
        assertFalse(tomo.keepsPlaying || phone.metronome || phone.clock.running)
        assertNull(tomo.play.state.value.chord)
        assertEquals(PlayGesture.LetGoOfEverything, phone.performed.last())
    }

    // ---- Kid Lock

    @Test
    fun kid_lock_starts_clean_and_closes_what_was_open() = test { tomo ->
        tomo.play.setHold(true)
        tomo.play.setMinor(true)
        tomo.play.chordDown(1, CHORD_PADS[0])
        tomo.play.chordUp(1)
        tomo.open(Sheet.TEMPO)
        tomo.lock()
        assertTrue(tomo.ui.value.kidLock)
        assertNull(tomo.ui.value.sheet)
        assertFalse(tomo.play.state.value.hold || tomo.play.state.value.minor)
        assertNull(tomo.play.state.value.chord)
    }

    @Test
    fun no_question_pops_up_in_kid_lock() = test { tomo ->
        tomo.lock()
        link.plugInUnknown(listOf(FirmwareId.SLOOP, FirmwareId.ORBIT))
        assertNull(tomo.ui.value.sheet)
        tomo.open(Sheet.DEVICE)
        assertNull(tomo.ui.value.sheet)
        tomo.unlock()
        assertEquals(Sheet.FIRMWARE, tomo.ui.value.sheet)
    }

    @Test
    fun leaving_kid_lock_lets_go() = test { tomo ->
        tomo.play.setRhythm(true)
        tomo.lock()
        tomo.play.chordDown(1, CHORD_PADS[0])
        tomo.unlock()
        assertNull(tomo.play.state.value.chord)
        assertTrue(tomo.play.state.value.rhythm && phone.clock.running, "the beat goes on")
        assertEquals(PlayGesture.LetGoOfEverything, phone.performed.last())
    }

    // ---- sound that stopped

    @Test
    fun a_tap_on_a_pad_starts_stopped_sound_again() = test { tomo ->
        tomo.play.chordDown(1, CHORD_PADS[0])
        assertEquals(0, restarts)
        audio.status.value = HostStatus(stoppedReason = "A call")
        assertEquals("A call", tomo.ui.value.soundProblem)
        tomo.play.chordDown(1, CHORD_PADS[0])
        assertEquals(1, restarts)
    }

    @Test
    fun playing_the_fm1_along_with_another_app_leaves_that_app_alone() = test { tomo ->
        link.plugIn(Profiles.of(FirmwareId.MELODEE))
        audio.status.value = HostStatus(stoppedReason = "Another app")
        assertNull(tomo.ui.value.soundProblem, "the FM-1 makes the sound")
        tomo.play.padDown(1, 0)
        assertEquals(0, restarts)

        tomo.setMetronome(true)
        assertEquals("Another app", tomo.ui.value.soundProblem, "the click comes from the phone")
        tomo.setMetronome(false)
        link.unplug()
        assertEquals("Another app", tomo.ui.value.soundProblem)
        tomo.play.chordDown(1, CHORD_PADS[0])
        assertEquals(1, restarts)
    }

    @Test
    fun muted_sound_says_why() = test { tomo ->
        audio.status.value = HostStatus(running = true, mutedReason = "Went quiet")
        assertEquals("Went quiet", tomo.ui.value.soundProblem)
        assertFalse(tomo.ui.value.soundNeedsATap)
    }
}
