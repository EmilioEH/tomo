package com.emilioeh.tomo.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.DpSize
import com.emilioeh.tomo.contracts.GroovePart
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** A tap on Tomo lets it fill the screen, and the music goes on. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = OPEN_SCREEN)
class BigTomoTest {
    @get:Rule
    val compose = createComposeRule()

    private fun node(spoken: String) = compose.onNodeWithContentDescription(spoken)

    private fun jam(size: DpSize, lessMotion: Boolean = false) = OnScreen(compose, size).apply {
        model.groove.openSteps(GroovePart.DRUMS)
        for (beat in 0 until 4) model.groove.tapSquare(0, beat.toDouble(), .25)
        model.groove.close()
        model.groove.playOrPause()
        rig.run(1.0)
        beatRuns()
        show(lessMotion = lessMotion, bars = if (size == COVER) HIS_BARS else androidx.compose.foundation.layout.PaddingValues())
        settle()
    }

    private fun there_and_back(size: DpSize, name: String) {
        val tomo = jam(size)
        node("Tomo").performClick()
        tomo.settle()
        assertTrue(tomo.model.ui.value.tomoBig)
        node(BIG).assertIsDisplayed()
        node("Kick").assertDoesNotExist()
        assertTrue(tomo.phone.tape.playing, "the music goes on")
        tomo.run(.4)
        tomo.picture("big-tomo-$name")
        tomo.everyButtonIsFine(least = 2)
        tomo.noWordIsCut(name, mayBeNone = true)

        node("Pause the song").performClick()
        tomo.run(.2)
        assertFalse(tomo.phone.tape.playing)
        node("Play the song").performClick()
        tomo.run(.2)
        assertTrue(tomo.phone.tape.playing)

        node("Close").performClick()
        tomo.settle()
        assertFalse(tomo.model.ui.value.tomoBig)
        node(BIG).assertDoesNotExist()
        node("Tomo").assertIsDisplayed()
        node("Kick").assertExists()
        tomo.picture("big-tomo-$name-gone")
    }

    @Test fun open_there_and_back() = there_and_back(OPEN, "open")
    @Test @Config(qualifiers = COVER_SCREEN) fun folded_there_and_back() = there_and_back(COVER, "cover")
    @Test @Config(qualifiers = COVER_SIDEWAYS) fun sideways_there_and_back() = there_and_back(SIDEWAYS, "sideways")

    @Test
    fun folding_keeps_it_open() {
        val tomo = jam(OPEN)
        node("Tomo").performClick()
        tomo.settle()
        tomo.size = COVER
        tomo.settle()
        node(BIG).assertIsDisplayed()
        assertTrue(tomo.model.ui.value.tomoBig && tomo.phone.tape.playing)
    }

    /** In the corner a slide only stirs it, and when it is big his fingers are Tomo's and nobody else's. */
    @Test
    fun touches_are_for_tomo() {
        val tomo = jam(OPEN)
        node("Tomo").performTouchInput { down(center); for (i in 1..8) moveBy(Offset(8f, 4f)); up() }
        tomo.settle()
        assertFalse(tomo.model.ui.value.tomoBig)
        node("Tomo").performClick()
        tomo.settle()
        val played = tomo.phone.posted.size
        node(BIG).performTouchInput { for (x in 1..9) for (y in 2..8) { down(Offset(width * x / 10f, height * y / 10f)); up() } }
        tomo.settle()
        assertEquals(played, tomo.phone.posted.size, "nothing under it was hit")
        assertTrue(tomo.model.ui.value.tomoBig)
    }

    @Test
    fun with_less_motion_it_is_there_at_once() {
        val tomo = jam(OPEN, lessMotion = true)
        node("Tomo").performClick()
        compose.mainClock.advanceTimeBy(100)
        node(BIG).assertIsDisplayed()
        assertTrue(tomo.model.ui.value.tomoBig)
        node("Close").performClick()
        compose.mainClock.advanceTimeBy(100)
        node("Kick").assertExists()
    }

    @Test
    fun kid_lock_has_none() {
        val tomo = jam(OPEN)
        tomo.model.showTomo(true)
        tomo.model.lock()
        assertFalse(tomo.model.ui.value.tomoBig)
        tomo.model.showTomo(true)
        assertFalse(tomo.model.ui.value.tomoBig)
    }

    private companion object {
        const val BIG = "Tomo, all over the screen"
    }
}
