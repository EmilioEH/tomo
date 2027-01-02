package com.emilioeh.tomo.ui

import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performScrollTo
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import com.emilioeh.tomo.Sheet
import com.emilioeh.tomo.contracts.FirmwareId
import com.emilioeh.tomo.contracts.LinkState
import com.emilioeh.tomo.data.audio.HostStatus
import com.emilioeh.tomo.play.Key
import com.emilioeh.tomo.play.Scale
import com.emilioeh.tomo.play.name
import com.emilioeh.tomo.play.progressionChords
import com.emilioeh.tomo.play.progressionWord
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = OPEN_SCREEN)
class TomoShellTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun half_opened_keeps_unfolded() {
        // The layout knows only the window, which a half open fold does not change.
        assertEquals(Layout.UNFOLDED, layoutFor(933f, 704f))
        assertEquals(Layout.UNFOLDED, layoutFor(704f, 933f))
        assertEquals(Layout.COVER, layoutFor(475f, 751f))
        assertEquals(Layout.COVER_SIDEWAYS, layoutFor(751f, 475f))
    }

    @Test
    fun folding_keeps_everything_that_was_set() {
        val tomo = OnScreen(compose, OPEN).show()
        tomo.model.setBpm(133)
        tomo.model.play.setKey(Key(2, Scale.MINOR))
        compose.onNodeWithContentDescription("Rhythm").performClick()
        compose.onNodeWithContentDescription("Seventh flavor").performClick()
        val before = tomo.model.groove.state.value

        tomo.size = COVER
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Set up the song: D minor, 133 beats a minute").assertIsDisplayed()
        tomo.size = OPEN
        compose.waitForIdle()

        assertEquals(before, tomo.model.groove.state.value)
        compose.onNodeWithContentDescription("Set up the song: D minor, 133 beats a minute").assertExists()
        assertEquals(com.emilioeh.tomo.contracts.GroovePart.RHYTHM, tomo.model.groove.part)
    }

    @Test
    @Config(qualifiers = COVER_SCREEN)
    fun folded_his_sounds_and_the_lock_are_near() {
        val tomo = OnScreen(compose, COVER).show(lessMotion = true)
        fun tap(spoken: String) { compose.onNodeWithContentDescription(spoken).performClick(); tomo.settle() }
        tap("Samples")
        tap("Open your sounds")
        assertEquals(Page.SAMPLE, tomo.model.ui.value.page)
        tap("Play")
        tap("Samples, settings")
        tap("Sound of Samples")
        compose.onAllNodesWithContentDescription("Open your sounds").onLast().performClick()
        tomo.settle()
        assertEquals(Page.SAMPLE, tomo.model.ui.value.page)
        tap("Set up the song: C major, 96 beats a minute")
        tap("More: what Record keeps, where the sound comes out, Kid Lock")
        compose.onNodeWithText("Kid Lock").performClick()
        assertTrue(tomo.model.ui.value.kidLock)
    }

    @Test
    fun folded_a_progression_is_picked_changed_and_followed() {
        val tomo = OnScreen(compose, COVER).show()
        val groove = tomo.model.groove
        fun tap(spoken: String) { compose.onNodeWithContentDescription(spoken).performTouchInput { down(center); up() }; tomo.settle() }
        val song = "Set up the song: C major, 96 beats a minute"
        fun chords() { tap(song); compose.onNodeWithContentDescription("Chord progression: ", substring = true).performClick(); tomo.settle() }
        tap("Rhythm")
        chords()
        tap("Sunny: C major G major A minor F major")
        assertEquals(listOf(1, 2, 5, 0), groove.state.value.progression)
        tap("Chord 4: F major. Change it")
        tap("Put D minor there")
        assertEquals(listOf(1, 2, 5, 4), groove.state.value.progression)
        tap("Back to the whole song")
        tap("Close the song's setup")
        assertEquals(null, tomo.model.ui.value.over)
        tap("G major")
        assertEquals(1, groove.state.value.progressionAt)
    }

    @Test
    fun folded_a_jazz_progression_lies_on_the_pads_and_one_of_its_chords_is_changed() {
        val tomo = OnScreen(compose, COVER).show()
        val groove = tomo.model.groove
        fun tap(spoken: String) { compose.onNodeWithContentDescription(spoken).performTouchInput { down(center); up() }; tomo.settle() }
        val song = "Set up the song: C major, 96 beats a minute"
        fun chords() { tap(song); compose.onNodeWithContentDescription("Chord progression: ", substring = true).performClick(); tomo.settle() }
        tap("Rhythm")
        chords()
        tap("Crooked progressions")
        compose.onNodeWithContentDescription("Crooked stairs, Walks down in half steps and trips on purpose", substring = true).performClick()
        tomo.settle()
        assertEquals("Crooked stairs", groove.state.value.progressionWord)
        compose.onNodeWithContentDescription("Chord 2:", substring = true).performClick()
        tomo.settle()
        compose.onNodeWithContentDescription("Put E flat thirteenth there").performClick()
        tomo.settle()
        assertEquals(listOf("C6/9", "Eb13", "Eb13", "D13", "Db7#11", "G7#5"), groove.state.value.progressionChords.map { it.name })
        assertEquals("Your own", groove.state.value.progressionWord)
        tap("Close the song's setup")
        compose.onNodeWithContentDescription("D thirteenth").assertExists()
        chords()
        compose.onNodeWithContentDescription("No progression").performScrollTo().performClick()
        tomo.settle()
        tap("Close the song's setup")
        compose.onNodeWithContentDescription("G major").assertExists()
    }

    @Test
    fun the_tabs_open_every_page() = tabs(OPEN)

    @Test
    @Config(qualifiers = COVER_SCREEN)
    fun the_tabs_open_every_page_on_the_cover() = tabs(COVER)

    private fun tabs(size: androidx.compose.ui.unit.DpSize) {
        assertEquals(listOf("Play", "Arrange", "Sample", "Songs", "FM-1"), Page.entries.map { it.word })
        val tomo = OnScreen(compose, size).show(lessMotion = true)
        for (page in Page.entries) {
            compose.onNodeWithContentDescription(page.word).performClick()
            assertEquals(page, tomo.model.ui.value.page)
        }
    }

    @Test
    fun status_bar_sets_tempo() {
        val tomo = OnScreen(compose, OPEN).show()
        compose.onNodeWithContentDescription("Set up the song: C major, 96 beats a minute").performClick()
        compose.onNodeWithContentDescription("Tempo: 96 BPM", substring = true).performClick()
        compose.onNodeWithContentDescription("Beats a minute").performClick()
        compose.onNodeWithContentDescription("Beats a minute").performTextInput("124")
        compose.onNodeWithContentDescription("Beats a minute").performImeAction()
        assertEquals(124, tomo.model.ui.value.bpm)
        compose.onNodeWithContentDescription("Faster").performClick()
        assertEquals(125, tomo.model.ui.value.bpm)
        compose.onNodeWithContentDescription("Slower").performClick()
        assertEquals(124, tomo.model.ui.value.bpm)
        compose.onNodeWithText("Tap the beat", useUnmergedTree = true).assertExists()
        tomo.picture("tempo-open")
    }

    @Test
    fun the_metronome_moves_the_beat_dots() {
        val tomo = OnScreen(compose, OPEN).show()
        compose.mainClock.autoAdvance = false // the dots never rest while a beat runs
        tomo.model.setMetronome(true)
        compose.mainClock.advanceTimeBy(100)
        assertTrue(tomo.phone.clock.running && tomo.phone.metronome)
        compose.onNodeWithContentDescription("Set up the song: C major, 96 beats a minute, metronome on").assertExists()
        tomo.picture("metronome-open")
        tomo.model.setMetronome(false)
        compose.mainClock.advanceTimeBy(100)
    }

    @Test
    @Config(qualifiers = COVER_SCREEN)
    fun ask_which_firmware_shows_a_choice_once() {
        val tomo = OnScreen(compose, COVER).show()
        tomo.link.plugInUnknown(listOf(FirmwareId.SLOOP, FirmwareId.ORBIT))
        compose.waitForIdle()
        compose.onNodeWithText("Which one is on your FM-1?").assertExists()
        tomo.picture("which-firmware-cover")
        compose.onNodeWithContentDescription("Close").performClick()
        compose.onNodeWithText("Which one is on your FM-1?").assertDoesNotExist()
        compose.onNodeWithContentDescription("FM-1").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Choose").performClick()
        compose.onNodeWithText("ORBIT").performClick()
        assertEquals(FirmwareId.ORBIT, (tomo.model.ui.value.link as LinkState.Ready).profile.id)
        assertNull(tomo.model.ui.value.sheet)
    }

    @Test
    @Config(qualifiers = COVER_SCREEN)
    fun badge_reads_uc25hq80_set_by_you() {
        val tomo = OnScreen(compose, COVER, FirmwareId.MELODEE).show()
        compose.onNodeWithContentDescription("FM-1").performClick()
        compose.waitForIdle()
        assertEquals(Page.FM1, tomo.model.ui.value.page)
        compose.onNodeWithContentDescription("About this FM-1").performClick()
        compose.onNodeWithText("UC25HQ80 (set by you)", useUnmergedTree = true).assertExists()
        tomo.picture("device-cover")
        compose.onNodeWithText("It's another firmware").performClick()
        compose.onNodeWithText("Which one is on your FM-1?").assertExists()
    }

    @Test
    fun stopped_sound_says_so_and_takes_a_tap() {
        val tomo = OnScreen(compose, OPEN).show()
        tomo.audio.value = HostStatus(stoppedReason = "A call or another app is using the sound. Tap to start Tomo again.")
        compose.waitForIdle()
        compose.onNodeWithText("Tap to start Tomo again", substring = true).assertIsDisplayed()
        tomo.picture("sound-stopped-open")
    }

    @Test
    fun nothing_hides_under_system_bars_unfolded() = nothingHides(OPEN)

    @Test
    @Config(qualifiers = COVER_SCREEN)
    fun nothing_hides_under_system_bars_cover() = nothingHides(COVER)

    private fun OnScreen.everyPageIsFine() {
        for (page in Page.entries) {
            model.openPage(page)
            compose.waitForIdle()
            everyButtonIsFine()
        }
        model.openPage(Page.PLAY)
        compose.waitForIdle()
    }

    private fun nothingHides(size: androidx.compose.ui.unit.DpSize) {
        val tomo = OnScreen(compose, size).show(bars = PaddingValues(start = 12.dp, top = 40.dp, end = 12.dp, bottom = 24.dp), lessMotion = true)
        fun check(what: String) {
            compose.waitForIdle()
            with(compose.density) {
                fun SemanticsNode.inside() = boundsInRoot.let {
                    it.top >= 40.dp.toPx() - 1 && it.left >= 12.dp.toPx() - 1 && it.right <= (size.width - 12.dp).toPx() + 1 && it.bottom <= (size.height - 24.dp).toPx() + 1
                }
                val nodes = compose.onAllNodes(hasClickAction()).fetchSemanticsNodes()
                assertTrue(nodes.size > 5)
                // What is scrolled out of sight has no place at all.
                nodes.filter { !it.boundsInRoot.isEmpty }.forEach { assertTrue(it.inside(), "$what: ${it.config} at ${it.boundsInRoot}") }
            }
        }
        for (page in Page.entries) { tomo.model.openPage(page); check(page.word) }
        tomo.model.open(Sheet.SETUP)
        check("sheet")
        tomo.model.lock()
        compose.mainClock.autoAdvance = false
        check("kid lock")
    }

    @Test
    fun every_button_is_big_enough_and_has_a_name_at_large_text() {
        val tomo = OnScreen(compose, OPEN).show(fontScale = 1.5f)
        tomo.everyPageIsFine()
        for (sheet in Sheet.entries) {
            tomo.model.open(sheet)
            compose.waitForIdle()
            tomo.everyButtonIsFine()
        }
    }

    @Test
    @Config(qualifiers = COVER_SCREEN)
    fun every_button_is_big_enough_and_has_a_name_at_large_text_on_the_cover() {
        val tomo = OnScreen(compose, COVER, FirmwareId.MELODEE).show(fontScale = 1.5f)
        tomo.everyPageIsFine()
        for (sheet in Sheet.entries) {
            tomo.model.open(sheet)
            compose.waitForIdle()
            tomo.everyButtonIsFine()
            tomo.picture("sheet-${sheet.name.lowercase()}-cover-large-text")
        }
    }
}
