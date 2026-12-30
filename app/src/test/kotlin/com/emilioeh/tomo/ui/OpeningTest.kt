package com.emilioeh.tomo.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.emilioeh.tomo.Rig
import com.emilioeh.tomo.contracts.PlayGesture
import com.emilioeh.tomo.ui.theme.TomoTheme
import com.github.takahirom.roborazzi.captureRoboImage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = OPEN_SCREEN)
class OpeningTest {
    @get:Rule
    val compose = createComposeRule()

    private var ended = 0

    private fun show(lessMotion: Boolean): Rig {
        val rig = Rig(CoroutineScope(Dispatchers.Unconfined), Dispatchers.Unconfined)
        compose.mainClock.autoAdvance = false
        compose.setContent {
            TomoTheme(lessMotion) {
                Box(Modifier.requiredSize(OPEN)) {
                    TomoShell(rig.model, ShellActions())
                    Opening(PaddingValues(0.dp)) { ended++ }
                }
            }
        }
        return rig
    }

    @Test
    fun it_ends_by_itself_and_he_can_play_right_away() {
        val rig = show(lessMotion = false)
        for (ms in listOf(200, 300, 250, 200)) {
            compose.mainClock.advanceTimeBy(ms.toLong())
            compose.onRoot().captureRoboImage("opening-${compose.mainClock.currentTime}.png")
        }
        assertEquals(0, ended)
        compose.onNodeWithContentDescription("C major").performClick()
        assertTrue(rig.phone.performed.any { it is PlayGesture.PlayChord })
        compose.mainClock.advanceTimeBy(300)
        assertEquals(1, ended)
    }

    @Test
    fun it_is_not_there_with_less_motion() {
        show(lessMotion = true)
        compose.mainClock.advanceTimeBy(50)
        assertEquals(1, ended)
    }

    @Test
    fun it_starts_and_ends_as_the_icon() {
        for (t in listOf(0f, OpeningPose.CLAP, 1f)) assertEquals(0f, OpeningPose(t).gap, .001f)
        assertEquals(1f, OpeningPose(0f).night)
        assertEquals(0f, OpeningPose(1f).night)
        assertEquals(0f, OpeningPose(OpeningPose.CLAP).hue)
    }
}
