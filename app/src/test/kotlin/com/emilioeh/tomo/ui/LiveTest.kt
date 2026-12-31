package com.emilioeh.tomo.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.DpSize
import com.emilioeh.tomo.Over
import com.emilioeh.tomo.Sheet
import com.emilioeh.tomo.contracts.DrumVoice
import com.emilioeh.tomo.contracts.GroovePart
import com.emilioeh.tomo.contracts.GroovePart.BASS
import com.emilioeh.tomo.contracts.GroovePart.DRUMS
import com.emilioeh.tomo.contracts.GroovePart.LEAD
import com.emilioeh.tomo.contracts.GroovePart.RHYTHM
import com.emilioeh.tomo.play.progressionsOf
import kotlin.math.abs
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

/** The two things he tries out, with fingers: the row that he pulls up into Live, and words that say their real names when he holds them. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = OPEN_SCREEN)
class LiveTest {
    @get:Rule
    val compose = createComposeRule()

    private val dp get() = compose.density.density
    private fun node(spoken: String) = compose.onNodeWithContentDescription(spoken)
    private fun where(spoken: String): Rect = node(spoken).fetchSemanticsNode().boundsInRoot
    private fun OnScreen.quiet(part: GroovePart) = phone.tape.isQuiet(part.ordinal)
    private fun OnScreen.loud(part: GroovePart) = phone.tape.loops[part.ordinal].volume

    private fun jam(size: DpSize, live: Boolean = true, words: Boolean = false): OnScreen {
        val tomo = OnScreen(compose, size)
        val groove = tomo.model.groove
        groove.openSteps(DRUMS); for (beat in 0..3) groove.tapSquare(beat % 2, beat.toDouble(), .25)
        groove.openSteps(BASS); groove.tapSquare(0, 0.0, .25); groove.tapSquare(4, 2.0, .25)
        groove.openSteps(RHYTHM); groove.tapSquare(1, 0.0, .25); groove.tapSquare(5, 2.0, .25)
        groove.openSteps(LEAD); for (beat in 0..3) groove.tapSquare(beat, beat.toDouble(), .25)
        groove.close()
        groove.choose(RHYTHM)
        if (live) tomo.model.tryLive(true)
        if (words) tomo.model.tryWords(true)
        tomo.beatRuns()
        tomo.show(1.15f, if (size == COVER) HIS_BARS else androidx.compose.foundation.layout.PaddingValues())
        tomo.settle()
        return tomo
    }

    private fun OnScreen.pull(from: String, by: Int, letsGo: Boolean = true) {
        val at = where(from).center
        compose.onRoot().performTouchInput { down(at) }
        repeat(12) { compose.onRoot().performTouchInput { moveBy(Offset(0f, by * dp / 12), 30) }; compose.mainClock.advanceTimeBy(30) }
        if (letsGo) { compose.onRoot().performTouchInput { up() }; settle() }
    }

    /** This clock hands Tomo only a few frames for each second, so its glide takes longer here than on a phone. */
    private fun OnScreen.tomoArrives() = repeat(8) { settle() }

    // ---- switched off

    @Test
    @Config(qualifiers = COVER_SCREEN)
    fun switched_off_the_row_cannot_be_pulled_up() {
        val tomo = jam(COVER, live = false)
        tomo.pull("Lead", -260)
        assertNull(tomo.model.ui.value.over)
        assertFalse(tomo.model.ui.value.tracksHidden)
        assertEquals(RHYTHM, tomo.model.groove.part)
        compose.onNode(hasContentDescription("Live", substring = true)).assertDoesNotExist()
        node("F major").assertExists()
    }

    @Test
    fun he_finds_both_switches_with_the_setup_of_the_song() {
        val tomo = jam(OPEN, live = false)
        node("Set up the song: 4 bars").performClick()
        tomo.settle()
        compose.onNodeWithText("Try it").assertExists()
        node("Live, your tracks as big shapes").performSemanticsAction(SemanticsActions.OnClick)
        compose.onNodeWithText("Friendlier words").performSemanticsAction(SemanticsActions.OnClick)
        tomo.settle()
        assertTrue(tomo.model.ui.value.tries.run { live && words })
        tomo.picture("tries-setup")
    }

    // ---- Live

    private fun up_and_down(size: DpSize, name: String) {
        val tomo = jam(size)
        val home = where("Tomo")
        // He thinks better of it.
        tomo.pull("Lead", -45)
        assertNull(tomo.model.ui.value.over)
        node("F major").assertExists()

        tomo.pull("Lead", if (size == SIDEWAYS) -150 else -260, letsGo = false)
        val underway = where("Tomo")
        assertTrue(underway.center.y > home.center.y && underway.width > home.width, "Tomo goes along: $home, $underway")
        compose.onRoot().performTouchInput { up() }
        tomo.settle()
        assertTrue(tomo.model.ui.value.live)
        assertEquals(RHYTHM, tomo.model.groove.part, "pulling picks nothing")
        node("F major").assertDoesNotExist()
        node("Drums").assertIsDisplayed()
        // There is one Tomo, in the middle of the shapes, and the tabs are where they were.
        val stage = where("Tomo")
        assertTrue(abs(stage.center.y - (where("Drums").center.y + 0f)) > 40 * dp && stage.width > 1.3f * home.width, "$stage")
        tomo.everyButtonIsFine(least = 10)
        tomo.noWordIsCut("live $name")
        tomo.model.groove.playOrPause()
        tomo.run(1.0)
        tomo.picture("live-$name")

        node("Back to the pads").performClick()
        tomo.tomoArrives()
        assertNull(tomo.model.ui.value.over)
        node("F major").assertExists()
        assertTrue(abs(where("Tomo").center.y - home.center.y) < 4 * dp && abs(where("Tomo").width - home.width) < 4 * dp, "Tomo is home: $home, ${where("Tomo")}")
    }

    @Test fun open_up_and_down() = up_and_down(OPEN, "open")
    @Test @Config(qualifiers = COVER_SCREEN) fun folded_up_and_down() = up_and_down(COVER, "cover")
    @Test @Config(qualifiers = COVER_SIDEWAYS) fun sideways_up_and_down() = up_and_down(SIDEWAYS, "sideways")

    @Test
    @Config(qualifiers = COVER_SCREEN)
    fun a_shape_is_tapped_slid_and_held() {
        val tomo = jam(COVER)
        tomo.model.showLive()
        tomo.settle()
        node("Bass").performClick()
        tomo.run(.2)
        assertTrue(tomo.quiet(BASS))
        assertEquals("Out", node("Bass").fetchSemanticsNode().config[SemanticsProperties.StateDescription])
        tomo.picture("live-one-out")
        node("Bass").performClick()
        tomo.run(.2)
        assertFalse(tomo.quiet(BASS))

        node("Lead").performTouchInput { down(center); repeat(8) { moveBy(Offset(0f, 12 * dp), 20) }; up() }
        tomo.run(.2)
        assertTrue(tomo.loud(LEAD) in .3f..<.6f, "softer: ${tomo.loud(LEAD)}")
        assertFalse(tomo.quiet(LEAD))

        node("Drums").performTouchInput { down(center); advanceEventTime(700); move() }
        tomo.run(.2)
        assertTrue(tomo.quiet(BASS) && tomo.quiet(LEAD) && !tomo.quiet(DRUMS), "only that one")
        node("Drums").performTouchInput { up() }
        tomo.run(.2)
        assertFalse(tomo.quiet(BASS) || tomo.quiet(LEAD) || tomo.quiet(DRUMS))

        compose.onNodeWithText("All out").performClick()
        tomo.run(.2)
        assertTrue(listOf(DRUMS, BASS, RHYTHM, LEAD).all { tomo.quiet(it) })
        compose.onNodeWithText("All in").performClick()
        tomo.run(.2)
        assertTrue(listOf(DRUMS, BASS, RHYTHM, LEAD).none { tomo.quiet(it) })
        // The mixer shows the same.
        tomo.model.showMixer(true)
        tomo.settle()
        assertEquals(tomo.loud(LEAD), node("Loudness of Lead").fetchSemanticsNode().config[SemanticsProperties.ProgressBarRangeInfo].current, .02f)
    }

    @Test
    @Config(qualifiers = COVER_SCREEN)
    fun an_empty_shape_leads_to_its_pads_and_a_pull_down_goes_back() {
        val tomo = jam(COVER)
        tomo.model.showLive()
        tomo.settle()
        tomo.pull("Back to the pads", 260)
        assertNull(tomo.model.ui.value.over)
        tomo.model.showLive()
        tomo.settle()
        node("Samples").performClick()
        tomo.settle()
        assertNull(tomo.model.ui.value.over)
        assertEquals(GroovePart.SAMPLES, tomo.model.groove.part)
        tomo.model.showLive()
        tomo.settle()
        node("Add a track").performClick()
        tomo.settle()
        assertEquals(Over.ADD, tomo.model.ui.value.over)
    }

    @Test
    @Config(qualifiers = COVER_SCREEN)
    fun a_tap_on_tomo_is_its_turn_and_the_recording_begins_from_here() {
        val tomo = jam(COVER)
        tomo.model.showLive()
        tomo.model.groove.playOrPause()
        tomo.run(2.6) // it counts in for a moment
        tomo.tomoArrives()
        val before = tomo.phone.tape.loops.map { it.volume to it.muted }
        node("Tomo").performTouchInput { down(center); up() }
        tomo.run(.1)
        assertFalse(tomo.model.ui.value.tomoBig, "here it does not fill the screen")
        assertTrue(tomo.phone.tape.turn != null, "plays: ${tomo.phone.tape.playing}, ${where("Tomo")}")
        var waited = 0
        while (!tomo.phone.tape.turnIsOn && waited++ < 60) tomo.run(.1)
        tomo.run(.3)
        assertEquals(3, listOf(DRUMS, BASS, RHYTHM, LEAD).count { tomo.quiet(it) })
        tomo.picture("live-turn")
        while (tomo.phone.tape.turnIsOn && waited++ < 120) tomo.run(.1)
        assertEquals(before, tomo.phone.tape.loops.map { it.volume to it.muted })
        assertEquals(0, listOf(DRUMS, BASS, RHYTHM, LEAD).count { tomo.quiet(it) })

        node("Record your song live").performClick()
        tomo.run(.3)
        assertTrue(tomo.model.performances.state.value.on)
        assertTrue(tomo.model.ui.value.live, "he stays where he is")
        tomo.picture("live-recording")
        node("End the recording").performClick()
        tomo.run(.5)
        Thread.sleep(300) // the file closes on another thread
        tomo.run(.5)
        assertFalse(tomo.model.performances.state.value.on)
    }

    // ---- friendlier words

    @Test
    @Config(qualifiers = COVER_SCREEN)
    fun held_words_say_their_real_names() {
        val tomo = jam(COVER, live = false, words = true)
        tomo.model.groove.setProgression(progressionsOf(com.emilioeh.tomo.play.Scale.MAJOR).first { it.name == "Sunny" }.pads)
        tomo.settle()
        for (word in listOf("Sunny", "Sunbeam", "Stroll", "Floaty", "Lower", "Loop")) if (word != "Stroll" || tomo.model.ui.value.bpm in 70..99) compose.onNodeWithText(word).assertExists()
        node("Home, C major").assertExists()
        // A tap still opens it, and holding only tells.
        node("Key: C major").performTouchInput { down(center) }
        compose.mainClock.advanceTimeBy(500)
        compose.onNodeWithText("major").assertExists()
        node("Key: C major").performTouchInput { advanceEventTime(500); up() }
        tomo.settle()
        assertNull(tomo.model.ui.value.sheet)
        compose.onNodeWithText("Sunny").assertExists()
        node("Key: C major").performClick()
        tomo.settle()
        assertEquals(Sheet.KEY, tomo.model.ui.value.sheet)
        tomo.model.closeSheet()
        tomo.settle()
        tomo.picture("words-cover")
        // The pads play as ever, and a drum is what it sounds like.
        tomo.model.groove.choose(DRUMS)
        tomo.settle()
        node("Boom, Kick").performTouchInput { down(center) }
        tomo.settle()
        assertEquals(setOf(DrumVoice.KICK.ordinal), tomo.model.groove.state.value.down.toSet())
        node("Boom, Kick").performTouchInput { up() }
        tomo.settle()
        tomo.openArrange()
        tomo.settle()
        tomo.picture("words-steps-cover")
    }
}
