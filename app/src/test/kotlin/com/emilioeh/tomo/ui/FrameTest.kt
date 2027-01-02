package com.emilioeh.tomo.ui

import com.emilioeh.tomo.play.chordOn
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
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
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** What stands around every page: the timeline and the parts of a song. The tracks have [TracksRowTest]. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = OPEN_SCREEN)
class FrameTest {
    @get:Rule
    val compose = createComposeRule()

    private fun tap(spoken: String) = compose.onNodeWithContentDescription(spoken).performClick()

    private fun eightInReach(screen: androidx.compose.ui.unit.DpSize) {
        val tomo = OnScreen(compose, screen).show()
        repeat(3) { tomo.model.addTrack(GroovePart.DRUMS) }
        tomo.model.openPage(Page.SAMPLE)
        tomo.settle()
        // Also at the far end: with the last one picked, the first one must not slide away.
        tomo.model.groove.choose(GroovePart.EIGHTH)
        tomo.settle()
        val groove = tomo.model.groove.state.value
        assertEquals(8, groove.tracks.size)
        for (part in groove.tracks) {
            val spoken = groove.name(part) + if (part == GroovePart.EIGHTH) ", settings" else ""
            val track = compose.onNodeWithContentDescription(spoken).assertIsDisplayed().fetchSemanticsNode()
            assertEquals(track.size.width.toFloat(), track.boundsInRoot.width, .6f, "$spoken is cut off")
        }
    }

    @Test
    fun all_eight_tracks_are_in_reach_on_the_open_screen() = eightInReach(OPEN)

    @Test
    @Config(qualifiers = COVER_SCREEN)
    fun all_eight_tracks_are_in_reach_on_the_closed_screen() = eightInReach(COVER)

    @Test
    fun every_chord_is_heard_in_its_bar() {
        val groove = OnScreen(compose, OPEN).model.groove
        groove.setProgression(listOf(1, 2, 5, 0))
        fun chords(bars: Int, every: Double) = List(4) { groove.state.value.chordOn(it * every + .01, bars) }
        assertEquals(listOf(0, 1, 2, 3), chords(4, 4.0))
        // In two bars they go by twice as fast, and in eight they come round again.
        assertEquals(listOf(0, 1, 2, 3), chords(2, 2.0))
        assertEquals(listOf(0, 1, 2, 3), List(4) { groove.state.value.chordOn(16 + it * 4 + .01, 8) })
    }

    @Test
    fun the_line_shows_where_the_song_is_and_nothing_else() {
        val tomo = OnScreen(compose, OPEN).show()
        compose.onNodeWithContentDescription("4 bars long").assertIsDisplayed()
        // It is as long as the song, whichever track is picked.
        tomo.model.tape.setBars(8)
        tomo.run(.1)
        for (part in listOf(GroovePart.DRUMS, GroovePart.BASS)) {
            tomo.model.groove.choose(part)
            tomo.settle()
            compose.onNodeWithContentDescription("8 bars long").assertIsDisplayed()
        }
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
    fun a_song_that_is_recorded_ends_at_the_end_of_the_line_on_every_page() {
        val tomo = OnScreen(compose, OPEN, recordings = PerformanceFiles(Files.createTempDirectory("songs").toFile())).show()
        tomo.beatRuns()
        tomo.rig.recordLoop(0)
        tap("Open the mixer")
        tomo.settle()
        compose.onNodeWithContentDescription("Record your song live").assertDoesNotExist()
        tomo.model.perform()
        tomo.run(1.5)
        assertEquals(Over.MIXER, tomo.model.ui.value.over)
        tap("End the recording")
        // It is written to a real file, which takes as long as the computer needs.
        for (i in 0 until 40) { tomo.run(.25); if (tomo.model.ui.value.page == Page.SONGS) break; Thread.sleep(100) }
        tomo.run(.5)
        assertEquals(Page.SONGS, tomo.model.ui.value.page)
        assertNull(tomo.model.ui.value.over)
        compose.onNodeWithText("Share").assertIsDisplayed()
    }
}
