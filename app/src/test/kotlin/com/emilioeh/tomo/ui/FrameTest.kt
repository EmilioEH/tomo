package com.emilioeh.tomo.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import com.emilioeh.tomo.Over
import com.emilioeh.tomo.contracts.GroovePart
import com.emilioeh.tomo.groove.StepSize
import com.emilioeh.tomo.tape.PerformanceFiles
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** What stands around every page: the tracks he can put away, the timeline and the parts of a song. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = OPEN_SCREEN)
class FrameTest {
    @get:Rule
    val compose = createComposeRule()

    private fun tap(spoken: String) = compose.onNodeWithContentDescription(spoken).performClick()

    private fun OnScreen.keptHidden() = runBlocking { rig.settings.settings.first().tracksHidden }

    @Test
    fun marks_thin_out_when_they_get_too_tight() {
        assertEquals(4, stepsThatFit(60f, StepSize.SIXTEENTHS))
        assertEquals(8, stepsThatFit(60f, StepSize.THIRTY_SECONDS))
        assertEquals(4, stepsThatFit(24f, StepSize.THIRTY_SECONDS))
        assertEquals(3, stepsThatFit(24f, StepSize.TRIPLETS))
        assertEquals(1, stepsThatFit(6f, StepSize.SIXTEENTHS), "sixteen bars, folded: only the beats are left")
    }

    @Test
    @Config(qualifiers = COVER_SCREEN)
    fun putting_the_tracks_away_ends_no_take_and_is_remembered() {
        val tomo = OnScreen(compose, COVER).show()
        tomo.beatRuns()
        tomo.model.setMetronome(true)
        tomo.settle()
        tap("Bass")
        tomo.settle()
        tap("Record Bass")
        tomo.run(tomo.rig.barSeconds + .2)
        tap("Hide the tracks")
        tomo.run(.2)
        assertTrue(tomo.model.groove.state.value.recording)
        assertEquals(GroovePart.BASS, tomo.model.groove.part)
        compose.onNodeWithContentDescription("Drums").assertDoesNotExist()
        assertTrue(tomo.keptHidden())
        tap("Sample")
        tomo.run(.2)
        tap("Play")
        tomo.run(.2)
        // Its name and color stay, and holding it opens its options.
        compose.onNodeWithContentDescription("Show the tracks. Bass is picked").performTouchInput { longClick() }
        tomo.run(.2)
        assertEquals(Over.TRACK, tomo.model.ui.value.over)
        tap("Show the tracks. Bass is picked")
        tomo.run(.2)
        compose.onNodeWithContentDescription("Drums").assertIsDisplayed()
        assertTrue(tomo.model.groove.state.value.recording)
        assertFalse(tomo.keptHidden())
    }

    private fun eightInReach(screen: androidx.compose.ui.unit.DpSize) {
        val tomo = OnScreen(compose, screen).show()
        repeat(3) { tomo.model.addTrack(GroovePart.DRUMS) }
        tomo.model.openPage(Page.SAMPLE)
        tomo.settle()
        // Also at the bottom end: with the last one picked, the first one must not slide away.
        tomo.model.groove.choose(GroovePart.EIGHTH)
        tomo.settle()
        val groove = tomo.model.groove.state.value
        assertEquals(8, groove.tracks.size)
        for (part in groove.tracks) {
            val spoken = groove.name(part) + if (part == GroovePart.EIGHTH) ", options" else ""
            val track = compose.onNodeWithContentDescription(spoken).assertIsDisplayed().fetchSemanticsNode()
            assertEquals(track.size.height.toFloat(), track.boundsInRoot.height, .6f, "$spoken is cut off")
        }
    }

    @Test
    fun all_eight_tracks_are_in_reach_on_the_open_screen() = eightInReach(OPEN)

    @Test
    @Config(qualifiers = COVER_SCREEN)
    fun all_eight_tracks_are_in_reach_on_the_closed_screen() = eightInReach(COVER)

    @Test
    fun the_timeline_has_every_chord_where_it_is_heard() {
        val groove = OnScreen(compose, OPEN).model.groove
        groove.setProgression(listOf(1, 2, 5, 0))
        assertEquals(listOf(Triple(0.0, 4.0, 0), Triple(4.0, 8.0, 1), Triple(8.0, 12.0, 2), Triple(12.0, 16.0, 3)), chordSpans(groove.state.value, 4, 16))
        // In two bars they go by twice as fast, and in eight they come round again.
        assertEquals(listOf(0.0, 2.0, 4.0, 6.0), chordSpans(groove.state.value, 2, 8).map { it.first })
        assertEquals(listOf(0, 1, 2, 3, 0, 1, 2, 3), chordSpans(groove.state.value, 8, 32).map { it.third })
    }

    @Test
    fun tracks_are_brought_in_and_out_from_beside_the_pads() {
        val tomo = OnScreen(compose, OPEN).show(lessMotion = true)
        tomo.model.groove.openSteps(GroovePart.BASS)
        tomo.model.groove.tapSquare(0, 0.0, .25)
        tomo.model.groove.close()
        tomo.model.groove.choose(GroovePart.RHYTHM)
        tomo.settle()
        tap("Tap tracks to mute them")
        tomo.settle()
        // On the open screen the big ones beside the pads can do it, too.
        compose.onAllNodes(androidx.compose.ui.test.hasContentDescription("Mute Bass"))[0].performClick()
        tomo.run(.1)
        assertTrue(tomo.rig.tape.loops[1].muted)
        assertEquals(GroovePart.RHYTHM, tomo.model.groove.part, "what he plays stays")
        tap("Lead")
        tomo.settle()
        assertEquals(GroovePart.LEAD, tomo.model.groove.part, "an empty one has nothing to mute")
    }

    @Test
    fun parts_are_put_in_order_on_arrange() {
        val tomo = OnScreen(compose, OPEN).show(lessMotion = true)
        tomo.model.groove.openSteps(GroovePart.DRUMS)
        tomo.model.groove.tapSquare(0, 0.0, .25)
        tap("Arrange")
        tomo.settle()
        tap("Add Part A to the order")
        tomo.settle()
        tap("Part B, starts as a copy of Part A")
        tomo.settle()
        tap("Add Part B to the order")
        tomo.settle()
        tap("Add Part B to the order")
        tomo.settle()
        assertEquals(listOf(0, 1, 1), tomo.model.groove.state.value.song)
        tap("Take out Part B, place 2 of 3")
        tomo.settle()
        assertEquals(listOf(0, 1), tomo.model.groove.state.value.song)
        tap("Play in order")
        assertTrue(tomo.model.groove.state.value.songOn)
        // A tap on a part goes there, and stays there.
        tap("Part A")
        tomo.settle()
        assertFalse(tomo.model.groove.state.value.songOn)
        assertEquals(0, tomo.model.groove.state.value.letter)
    }

    @Test
    fun a_song_is_recorded_from_the_mixer() {
        val tomo = OnScreen(compose, OPEN, performances = PerformanceFiles(Files.createTempDirectory("songs").toFile())).show()
        tomo.beatRuns()
        tomo.rig.recordLoop(0)
        tap("Open the mixer")
        tomo.settle()
        tap("Record your song live")
        tomo.run(1.5)
        assertEquals(Over.MIXER, tomo.model.ui.value.over)
        tap("End the recording")
        tomo.run(.5)
        Thread.sleep(300)
        tomo.run(.5)
        assertEquals(Page.SONGS, tomo.model.ui.value.page)
        assertNull(tomo.model.ui.value.over)
        compose.onNodeWithText("Send this recording").assertIsDisplayed()
    }
}
