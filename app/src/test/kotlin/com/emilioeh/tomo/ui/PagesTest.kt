package com.emilioeh.tomo.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import com.emilioeh.tomo.audio.tape.LoopState
import com.emilioeh.tomo.contracts.ExportedWav
import com.emilioeh.tomo.contracts.FirmwareId
import com.emilioeh.tomo.contracts.Fm1Readout
import com.emilioeh.tomo.contracts.PcmSource
import com.emilioeh.tomo.contracts.PlayGesture
import com.emilioeh.tomo.contracts.WavExporter
import com.emilioeh.tomo.profiles.Profiles
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The Tape, Sound and FM-1 pages under a finger. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = OPEN_SCREEN)
class PagesTest {
    @get:Rule
    val compose = createComposeRule()

    private fun tap(spoken: String) = compose.onNodeWithContentDescription(spoken).performClick()

    // ---- Tape

    @Test
    fun a_loop_is_recorded_muted_and_erased_with_a_finger() {
        val tomo = OnScreen(compose, OPEN).show()
        tomo.model.openPage(Page.TAPE)
        tomo.beatRuns()
        tomo.settle()
        tap("Loop 1")
        assertEquals(LoopState.WAITING, tomo.rig.tape.loops[0].state)
        tomo.run(.1)
        compose.onAllNodesWithText("Get ready", substring = true).onFirst().assertIsDisplayed()
        tomo.run(tomo.rig.barSeconds + .2)
        compose.onAllNodesWithText("Recording", substring = true).onFirst().assertIsDisplayed()
        tap("Loop 1")
        tomo.run(tomo.rig.barSeconds)
        compose.onAllNodesWithText("Playing", substring = true).onFirst().assertIsDisplayed()
        tap("Loop 1")
        tomo.run(.2)
        assertEquals(LoopState.MUTED, tomo.rig.tape.loops[0].state)
        compose.onAllNodesWithText("Muted", substring = true).onFirst().assertIsDisplayed()

        // Erasing takes a long press, so a slip does nothing.
        compose.onNodeWithText("Hold to erase").performClick()
        tomo.run(.2)
        assertEquals(LoopState.MUTED, tomo.rig.tape.loops[0].state)
        compose.onNodeWithText("Hold to erase").performTouchInput { down(center); advanceEventTime(1_500) }
        compose.mainClock.advanceTimeBy(1_500)
        compose.onNodeWithText("Hold to erase").performTouchInput { up() }
        tomo.run(.2)
        assertEquals(LoopState.EMPTY, tomo.rig.tape.loops[0].state)
    }

    @Test
    fun a_new_tempo_with_loops_asks_first() {
        val tomo = OnScreen(compose, OPEN).show()
        tomo.beatRuns()
        tomo.rig.recordLoop(0)
        tap("Tempo 96 beats a minute")
        tomo.settle()
        tap("Faster")
        tomo.settle()
        assertEquals(96, tomo.model.ui.value.bpm)
        assertEquals(97, tomo.model.ui.value.askedBpm)
        tomo.picture("tempo-asks-open")
    }

    @Test
    fun a_mix_is_made_and_sent() {
        val exporter = object : WavExporter {
            override suspend fun export(title: String, mix: PcmSource) = Result.success(ExportedWav("content://7", "$title.wav"))
        }
        val tomo = OnScreen(compose, OPEN, exporter = exporter).show()
        tomo.beatRuns()
        tomo.rig.recordLoop(0)
        tomo.model.openPage(Page.TAPE)
        tomo.settle()
        compose.onNodeWithText("Share").performClick()
        tomo.settle()
        compose.onNodeWithText("Make the mix").performClick()
        tomo.settle()
        compose.onNodeWithText("Send it").performClick()
        assertEquals("content://7", assertNotNull(tomo.sent).contentUri)
    }

    // ---- the FM-1

    private fun everyFirmware(size: androidx.compose.ui.unit.DpSize, name: String) {
        val tomo = OnScreen(compose, size).show(lessMotion = true)
        tomo.model.openPage(Page.FM1)
        for (id in FirmwareId.entries) {
            tomo.link.plugIn(Profiles.of(id))
            compose.waitForIdle()
            tomo.noWordIsCut("${id.name} $name")
            tomo.picture("fm1-${id.name.lowercase()}-$name")
        }
    }

    @Test
    fun every_firmware_draws_without_cut_text() = everyFirmware(OPEN, "open")

    @Test
    @Config(qualifiers = COVER_SCREEN)
    fun every_firmware_draws_without_cut_text_on_the_cover() = everyFirmware(COVER, "cover")

    @Test
    fun fomni_knobs_only_show_and_its_volume_warns() {
        val tomo = OnScreen(compose, OPEN, FirmwareId.FOMNI).show(lessMotion = true)
        tomo.model.openPage(Page.FM1)
        compose.waitForIdle()
        compose.onNodeWithText("Turn them on the FM-1", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Volume also turns down what Tomo records").assertIsDisplayed()
        compose.onNodeWithContentDescription("Shimmer, Knob 1 on the FM-1").performTouchInput { swipeUp() }
        assertTrue(tomo.link.performed.none { it is PlayGesture.Knob })
    }

    @Test
    fun a_live_knob_turns_the_fm1() {
        val tomo = OnScreen(compose, OPEN, FirmwareId.MELODEE).show(lessMotion = true)
        tomo.model.openPage(Page.FM1)
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Filter Cutoff, Knob 1 on the FM-1").performTouchInput { swipeUp() }
        assertTrue(tomo.link.performed.any { it is PlayGesture.Knob && it.knobId == "cutoff" })
    }

    @Test
    fun readout_follows_the_link() {
        val tomo = OnScreen(compose, OPEN, FirmwareId.FOMNI).show(lessMotion = true)
        tomo.model.openPage(Page.FM1)
        compose.waitForIdle()
        compose.onNodeWithContentDescription("No chord now").assertExists()
        tomo.link.show(Fm1Readout(chord = "Am", text = "Rhythm\nBossa", lastIn = "A3 C4 E4"))
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Chord Am").assertExists()
        compose.onNodeWithText("Same as on your FM-1").assertIsDisplayed()
    }

    @Test
    fun no_fm1_explains_how_to_plug_in() {
        val tomo = OnScreen(compose, OPEN).show(lessMotion = true)
        tomo.model.openPage(Page.FM1)
        compose.waitForIdle()
        compose.onNodeWithText("Plug in your FM-1").assertIsDisplayed()
        compose.onNodeWithText("Play without it").performClick()
        assertEquals(Page.PLAY, tomo.model.ui.value.page)
    }

    // ---- Sound

    @Test
    fun record_trim_play_in_three_taps() {
        val tomo = OnScreen(compose, OPEN).show()
        tomo.model.openPage(Page.SOUND)
        tomo.beatRuns()
        tomo.settle()
        tap("Record from the mic")
        tomo.settle()
        tomo.audio.value.let { assertTrue(it.running) }
        tomo.rig.audio.hear(1.0)
        tomo.run(.1)
        tomo.picture("catching-open")
        compose.onNodeWithText("Keep it").performClick()
        tomo.settle()
        assertNotNull(tomo.model.sound.state.value.sounds[0])
        compose.onNodeWithContentDescription("Mic 1").performTouchInput { down(center) }
        tomo.run(.05)
        assertTrue(tomo.phone.now.soundsPlaying != 0)
        compose.onNodeWithContentDescription("Mic 1").performTouchInput { up() }
    }

    @Test
    fun throwing_a_recording_away_keeps_nothing() {
        val tomo = OnScreen(compose, OPEN).show()
        tomo.model.openPage(Page.SOUND)
        tomo.beatRuns()
        tomo.settle()
        tap("Record from the mic")
        tomo.settle()
        tomo.rig.audio.hear(1.0)
        compose.onNodeWithText("Throw away").performClick()
        tomo.settle()
        assertNull(tomo.model.sound.state.value.sounds[0])
        assertNull(tomo.model.sound.state.value.catching)
    }

    @Test
    fun fomni_says_strum_and_the_others_say_keys() {
        val tomo = OnScreen(compose, OPEN, FirmwareId.FOMNI).show(lessMotion = true)
        tomo.rig.recordSound()
        tomo.model.openPage(Page.SOUND)
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Strum it on the FM-1").assertExists()
        tomo.link.plugIn(Profiles.of(FirmwareId.MELODEE))
        compose.waitForIdle()
        tap("Play it on the FM-1's keys")
        assertTrue(tomo.model.ui.value.keysPlaySounds)
        compose.onNodeWithContentDescription("The FM-1's keys play your sound. Stop that").performClick()
        assertTrue(!tomo.model.ui.value.keysPlaySounds)
    }

    // ---- Kid Lock

    @Test
    fun kid_lock_hides_everything_that_changes_something() {
        val tomo = OnScreen(compose, OPEN, FirmwareId.MELODEE).show()
        tomo.beatRuns()
        tomo.rig.recordLoop(0)
        for (page in Page.entries) {
            tomo.model.openPage(page)
            tomo.model.lock()
            tomo.settle()
            for (word in Page.entries.map { it.word } + listOf("Loop 1", "Pause the loops", "Save or share", "Record from the mic", "Kid Lock", "FM-1 details")) {
                assertEquals(0, compose.onAllNodes(hasContentDescription(word) and hasClickAction()).fetchSemanticsNodes().size, word)
            }
            tomo.model.unlock()
            tomo.settle()
        }
        assertEquals(LoopState.PLAYING, tomo.rig.tape.loops[0].state)
    }
}
