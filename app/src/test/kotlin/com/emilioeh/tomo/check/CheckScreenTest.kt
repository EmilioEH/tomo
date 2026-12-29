package com.emilioeh.tomo.check

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.emilioeh.tomo.PlayedSoFar
import com.emilioeh.tomo.contracts.MidiCheckReport
import com.emilioeh.tomo.contracts.OutputRoute
import com.emilioeh.tomo.data.audio.CaptureOwner
import com.emilioeh.tomo.data.audio.DelayCheck
import com.emilioeh.tomo.data.audio.LongRunCheck
import com.emilioeh.tomo.data.audio.PhoneCheckReport
import com.emilioeh.tomo.ui.theme.TomoTheme
import com.github.takahirom.roborazzi.captureRoboImage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = COVER)
class CheckScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val facts = PhoneFacts("17", 256, 512, "test")
    private val fresh = CheckState(facts)
    private val pressed = mutableListOf<String>()
    private val run = LongRunCheck(600, 600, 0, 3.0, OutputRoute.SPEAKER, null, CaptureOwner.USB_FM1, 1, 402.0)
    private val done = CheckState(
        facts,
        phone = PhoneCheckReport(DelayCheck(41.3, 0.8, 35.0, 20, 20), longRun = run.copy(listenedTo = CaptureOwner.FOLD_MIC)),
        midi = MidiCheckReport("FoMni FM-1", "FM-1_800", "FM-1_8000501", 40, 0.6, emptyList()),
        fm1 = PhoneCheckReport(noteToFm1Sound = DelayCheck(17.5, 2.0, 10.0, 19, 20), longRun = run),
    )

    private fun show(state: CheckState, fontScale: Float = 1f) = compose.setContent {
        CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale)) {
            TomoTheme {
                CheckScreen(state, { pressed += "phone" }, { pressed += "fm1" }, { pressed += "stop" }, { pressed += "share" })
            }
        }
    }

    private fun picture(name: String) = compose.onRoot().captureRoboImage("check-$name.png")

    @Test
    fun two_buttons_do_what_they_say() {
        show(fresh)
        compose.onNodeWithText("Check phone sound").performScrollTo().performClick()
        compose.onNodeWithText("Check FM-1").performScrollTo().performClick()
        assertEquals(listOf("phone", "fm1"), pressed)
        compose.onNodeWithText("Share results").assertDoesNotExist()
        picture("cover-fresh")
    }

    @Test
    fun nothing_plugged_in_is_explained() {
        show(fresh.copy(fm1NotFound = true))
        compose.onNodeWithText("can't find an FM-1", substring = true).performScrollTo().assertExists()
        compose.onNodeWithText("Check FM-1").assertIsEnabled()
        picture("cover-not-found")
    }

    @Test
    fun while_one_check_runs_the_other_waits() {
        show(fresh.copy(step = CheckStep.TONE, phone = PhoneCheckReport(longRun = run.copy(seconds = 75))))
        compose.onNodeWithText("Check FM-1").performScrollTo().assertIsNotEnabled()
        compose.onNodeWithText("1:15 of 10:00", substring = true).assertExists()
        compose.onNodeWithText("Stop and keep the results").performScrollTo().performClick()
        assertEquals(listOf("stop"), pressed)
        picture("cover-running")
    }

    @Test
    fun results_can_be_shared() {
        show(done)
        compose.onNodeWithText("From speaker to mic").assertTextContains("41 ms")
        compose.onNodeWithText("Share results").performScrollTo().performClick()
        assertEquals(listOf("share"), pressed)
        picture("cover-done")
    }

    @Test
    fun normal_playing_is_shown_and_can_be_shared() {
        compose.setContent {
            TomoTheme { CheckScreen(fresh.copy(played = PlayedSoFar(seconds = 750, gaps = 2)), {}, null, {}, { pressed += "share" }, onBack = { pressed += "back" }) }
        }
        compose.onNodeWithText("Played since you opened Tomo").assertTextContains("12 minutes")
        compose.onNodeWithText("Gaps in the sound").assertTextContains("2")
        compose.onNodeWithText("Check FM-1").assertDoesNotExist()
        compose.onNodeWithText("Share results").performScrollTo().performClick()
        compose.onNodeWithContentDescription("Back to playing").performScrollTo().performClick()
        assertEquals(listOf("share", "back"), pressed)
        picture("cover-played")
    }

    @Test
    fun every_button_is_big_enough_and_has_a_name_at_large_text() {
        show(done, fontScale = 1.5f)
        everyButtonIsFine()
        picture("cover-done-large-text")
    }

    @Test
    @Config(qualifiers = UNFOLDED)
    fun unfolded_shows_both_side_by_side() {
        show(done)
        everyButtonIsFine()
        val phone = compose.onNodeWithText("Phone sound").fetchSemanticsNode().boundsInRoot
        val fm1 = compose.onNodeWithText("FM-1").fetchSemanticsNode().boundsInRoot
        assertEquals(phone.top, fm1.top)
        assertTrue(phone.right < fm1.left)
        picture("unfolded-done")
    }

    @Test
    @Config(qualifiers = UNFOLDED)
    fun unfolded_large_text() {
        show(done, fontScale = 1.5f)
        everyButtonIsFine()
        picture("unfolded-done-large-text")
    }

    @Test
    @Config(qualifiers = UNFOLDED)
    fun unfolded_running() {
        show(fresh.copy(step = CheckStep.LISTENING_TO_FM1, midi = done.midi, fm1 = PhoneCheckReport(longRun = run.copy(seconds = 200))))
        picture("unfolded-running")
    }

    private fun everyButtonIsFine() {
        val buttons = compose.onAllNodes(hasClickAction())
        val count = buttons.fetchSemanticsNodes().size
        assertTrue(count >= 3, "found $count")
        for (i in 0 until count) {
            buttons[i].assertHeightIsAtLeast(48.dp)
            buttons[i].assert(SemanticsMatcher("has words") { node ->
                node.config.any { it.key.name == "Text" || it.key.name == "ContentDescription" }
            })
        }
    }
}

const val COVER = "w411dp-h752dp-420dpi"
const val UNFOLDED = "w840dp-h680dp-420dpi"
