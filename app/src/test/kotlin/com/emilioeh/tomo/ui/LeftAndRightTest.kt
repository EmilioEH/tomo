package com.emilioeh.tomo.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.DpSize
import com.emilioeh.tomo.TrackTab
import com.emilioeh.tomo.audio.fx.FxKnob
import com.emilioeh.tomo.audio.fx.SetTrackFx
import com.emilioeh.tomo.contracts.GroovePart
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Each track to the left or right, in the mixer and among its own options. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = OPEN_SCREEN)
class LeftAndRightTest {
    @get:Rule
    val compose = createComposeRule()

    private fun node(part: String) = compose.onNodeWithContentDescription("Left or right of $part")
    private fun OnScreen.place(part: GroovePart) = model.sound.state.value.trackFx(part.ordinal, FxKnob.PAN)

    private fun eight(size: DpSize): OnScreen {
        val tomo = OnScreen(compose, size)
        for (kind in listOf(GroovePart.DRUMS, GroovePart.BASS, GroovePart.RHYTHM)) tomo.model.addTrack(kind)
        tomo.model.groove.choose(GroovePart.BASS)
        tomo.show(1.15f)
        tomo.model.showMixer(true)
        tomo.settle()
        return tomo
    }

    private fun in_the_mixer(size: DpSize, name: String) {
        val tomo = eight(size)
        for (part in tomo.model.groove.state.value.tracks) assertEquals(.5f, tomo.place(part))
        tomo.everyButtonIsFine(least = 20)
        // A drag goes on past the edge of its narrow place, and only his finger's way counts.
        val dp = compose.density.density
        node("Bass").performTouchInput { down(center); repeat(10) { moveBy(Offset(-9 * dp, 0f), 20) }; up() }
        tomo.settle()
        assertTrue(tomo.place(GroovePart.BASS) < .2f, "${tomo.place(GroovePart.BASS)}")
        assertTrue("to the left" in node("Bass").fetchSemanticsNode().config[SemanticsProperties.StateDescription])
        assertTrue(tomo.phone.posted.filterIsInstance<SetTrackFx>().last { it.knob == FxKnob.PAN }.let { it.track == GroovePart.BASS.ordinal && it.value == tomo.place(GroovePart.BASS) })
        node("Lead").performSemanticsAction(SemanticsActions.SetProgress) { it(.9f) }
        tomo.settle()
        tomo.noWordIsCut("left and right $name")
        tomo.picture("sides-$name")
        // A tap puts it back.
        node("Bass").performTouchInput { down(centerRight - Offset(4 * dp, 0f)); up() }
        tomo.settle()
        assertEquals(.5f, tomo.place(GroovePart.BASS))
        assertEquals("In the middle", node("Bass").fetchSemanticsNode().config[SemanticsProperties.StateDescription])
        assertEquals(.9f, tomo.place(GroovePart.LEAD))
    }

    @Test fun open_in_the_mixer() = in_the_mixer(OPEN, "open")
    @Test @Config(qualifiers = COVER_SCREEN) fun folded_in_the_mixer() = in_the_mixer(COVER, "cover")
    @Test @Config(qualifiers = COVER_SIDEWAYS) fun sideways_in_the_mixer() = in_the_mixer(SIDEWAYS, "sideways")

    private fun among_its_options(size: DpSize, name: String) {
        val tomo = OnScreen(compose, size)
        tomo.show(1.15f)
        tomo.model.openTrack(GroovePart.LEAD, TrackTab.MIX)
        tomo.settle()
        compose.onNodeWithContentDescription("Pan of Lead").performSemanticsAction(SemanticsActions.SetProgress) { it(.25f) }
        tomo.settle()
        assertEquals(.25f, tomo.place(GroovePart.LEAD))
        tomo.everyButtonIsFine(least = 5)
        tomo.noWordIsCut("options $name")
        tomo.picture("sides-options-$name")
    }

    @Test fun open_among_its_options() = among_its_options(OPEN, "open")
    @Test @Config(qualifiers = COVER_SCREEN) fun folded_among_its_options() = among_its_options(COVER, "cover")
    @Test @Config(qualifiers = COVER_SIDEWAYS) fun sideways_among_its_options() = among_its_options(SIDEWAYS, "sideways")
}
