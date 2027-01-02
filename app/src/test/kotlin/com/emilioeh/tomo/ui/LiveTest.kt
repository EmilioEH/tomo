package com.emilioeh.tomo.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.DpSize
import com.emilioeh.tomo.TipsInMemory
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

/** Live, with fingers: a tap on Tomo, the big pads, and the way back. */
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

    private fun jam(size: DpSize, tips: TipsInMemory = TipsInMemory()): OnScreen {
        val tomo = OnScreen(compose, size, tips = tips)
        val groove = tomo.model.groove
        groove.openSteps(DRUMS); for (beat in 0..3) groove.tapSquare(beat % 2, beat.toDouble(), .25)
        groove.openSteps(BASS); groove.tapSquare(0, 0.0, .25); groove.tapSquare(4, 2.0, .25)
        groove.openSteps(RHYTHM); groove.tapSquare(1, 0.0, .25); groove.tapSquare(5, 2.0, .25)
        groove.openSteps(LEAD); for (beat in 0..3) groove.tapSquare(beat, beat.toDouble(), .25)
        groove.close()
        groove.choose(RHYTHM)
        tomo.beatRuns()
        tomo.show(1.15f, if (size == COVER) HIS_BARS else androidx.compose.foundation.layout.PaddingValues())
        tomo.settle()
        return tomo
    }

    private fun tapTomo() = node("Tomo").performTouchInput { down(center); up() }

    private fun OnScreen.pull(from: String, by: Int) {
        val at = where(from).center
        compose.onRoot().performTouchInput { down(at) }
        repeat(12) { compose.onRoot().performTouchInput { moveBy(Offset(0f, by * dp / 12), 30) }; compose.mainClock.advanceTimeBy(30) }
        compose.onRoot().performTouchInput { up() }
        settle()
    }

    /** This clock hands Tomo only a few frames for each second, so its glide takes longer here than on a phone. */
    private fun OnScreen.tomoArrives() = repeat(8) { settle() }

    // ---- the way there

    private fun tip(size: DpSize, name: String) {
        val tips = TipsInMemory(live = false)
        val tomo = jam(size, tips)
        compose.onNodeWithText(TIP).assertIsDisplayed()
        tomo.noWordIsCut("tip $name")
        tomo.everyButtonIsFine()
        tomo.picture("live-tip-$name")
        tapTomo()
        tomo.tomoArrives()
        assertTrue(tomo.model.ui.value.live && tips.live)
        compose.onNodeWithText(TIP).assertDoesNotExist()
        tomo.model.closeOver()
        tomo.tomoArrives()
        compose.onNodeWithText(TIP).assertDoesNotExist()
    }

    @Test fun a_line_tells_him_open() = tip(OPEN, "open")
    @Test @Config(qualifiers = COVER_SCREEN) fun a_line_tells_him_folded() = tip(COVER, "cover")
    @Test @Config(qualifiers = COVER_SIDEWAYS) fun a_line_tells_him_sideways() = tip(SIDEWAYS, "sideways")

    @Test
    @Config(qualifiers = COVER_SCREEN)
    fun he_can_close_the_line() {
        val tips = TipsInMemory(live = false)
        val tomo = jam(COVER, tips)
        node("Close").performClick()
        tomo.settle()
        compose.onNodeWithText(TIP).assertDoesNotExist()
        assertTrue(tips.live)
        assertNull(tomo.model.ui.value.over)
    }

    @Test
    @Config(qualifiers = COVER_SCREEN)
    fun a_swipe_up_on_the_tracks_opens_nothing() {
        val tomo = jam(COVER)
        tomo.pull("Lead", -260)
        assertNull(tomo.model.ui.value.over)
        assertFalse(tomo.model.ui.value.tracksHidden)
        assertEquals(RHYTHM, tomo.model.groove.part)
        node("F major").assertExists()
    }

    @Test
    fun there_is_no_switch_any_more() {
        val tomo = jam(OPEN)
        tomo.model.openSong()
        tomo.settle()
        node("Settings: recording, sound output, Kid Lock").performClick()
        tomo.settle()
        node("Kid Lock").assertExists()
        compose.onNodeWithText("Try it").assertDoesNotExist()
        compose.onNodeWithText("Live").assertDoesNotExist()
    }

    // ---- Live

    private fun up_and_down(size: DpSize, name: String) {
        val tomo = jam(size)
        val home = where("Tomo")
        tapTomo()
        compose.mainClock.advanceTimeBy(120)
        assertTrue(tomo.model.ui.value.live)
        assertFalse(tomo.model.ui.value.tomoBig, "Live takes the place of the big Tomo")
        tomo.tomoArrives()
        assertTrue(tomo.model.ui.value.live)
        assertEquals(RHYTHM, tomo.model.groove.part, "it picks nothing")
        node("F major").assertDoesNotExist()
        // The way back lies where he tapped, and the line says where the song is.
        assertTrue((where("Close Live").center - home.center).getDistance() < 6 * dp, "$home, ${where("Close Live")}")
        node("4 bars long").assertIsDisplayed()
        node("Drums").assertIsDisplayed()
        // It is a place of its own: no tab is there, and no parts, as his song has only one.
        for (word in listOf("Play", "Arrange", "Songs", "Part A")) node(word).assertDoesNotExist()
        // There is one Tomo, in the middle of the pads.
        val stage = where("Tomo")
        assertTrue(abs(stage.center.y - (where("Drums").center.y + 0f)) > 40 * dp && stage.width > 1.3f * home.width, "$stage")
        tomo.everyButtonIsFine(least = 8)
        tomo.noWordIsCut("live $name")
        tomo.model.groove.playOrPause()
        tomo.run(1.0)
        tomo.picture("live-$name")

        node("Close Live").performTouchInput { down(center); up() }
        tomo.tomoArrives()
        assertNull(tomo.model.ui.value.over)
        node("F major").assertExists()
        assertTrue(abs(where("Tomo").center.y - home.center.y) < 4 * dp && abs(where("Tomo").width - home.width) < 4 * dp, "Tomo is home: $home, ${where("Tomo")}")
    }

    /** Two quick taps are one: the second neither closes what the first opened, nor is it Tomo's turn. */
    private fun twice(size: DpSize, page: Page = Page.PLAY) {
        val tomo = jam(size)
        tomo.model.openPage(page)
        tomo.tomoArrives()
        tomo.model.groove.playOrPause()
        tomo.run(1.0)
        val corner = where("Tomo").center
        fun tap() { compose.onRoot().performTouchInput { down(corner); advanceEventTime(40); up() }; compose.mainClock.advanceTimeBy(160) }
        tap(); tap()
        assertTrue(tomo.model.ui.value.live)
        assertNull(tomo.phone.tape.turn)
        tomo.tomoArrives()
        assertTrue(tomo.model.ui.value.live)
        assertNull(tomo.phone.tape.turn)
        if (page != Page.PLAY) return
        tap(); tap()
        tomo.tomoArrives()
        assertNull(tomo.model.ui.value.over, "and back, just as calmly")
    }

    @Test @Config(qualifiers = COVER_SCREEN) fun two_quick_taps_are_one() = twice(COVER)

    /** There the big Tomo already stands where the pads come up, so it would feel the second tap at once. */
    @Test @Config(qualifiers = COVER_SCREEN) fun two_quick_taps_are_one_where_tomo_waits_for_the_fm1() = twice(COVER, Page.FM1)

    @Test
    @Config(qualifiers = COVER_SCREEN)
    fun from_the_mixer_a_tap_on_tomo_opens_live_too() {
        val tomo = jam(COVER)
        tomo.model.showMixer(true)
        tomo.settle()
        tapTomo()
        tomo.tomoArrives()
        assertTrue(tomo.model.ui.value.live)
        node("Close Live").performTouchInput { down(center); up() }
        tomo.tomoArrives()
        assertNull(tomo.model.ui.value.over)
    }

    @Test fun open_up_and_down() = up_and_down(OPEN, "open")
    @Test @Config(qualifiers = COVER_SCREEN) fun folded_up_and_down() = up_and_down(COVER, "cover")
    @Test @Config(qualifiers = COVER_SIDEWAYS) fun sideways_up_and_down() = up_and_down(SIDEWAYS, "sideways")

    private fun says(name: String) = node(name).fetchSemanticsNode().config[SemanticsProperties.StateDescription]

    @Test
    @Config(qualifiers = COVER_SCREEN)
    fun a_pad_is_tapped_and_slid() {
        val tomo = jam(COVER)
        tomo.model.showLive()
        tomo.settle()
        node("Bass").performTouchInput { down(center); up() }
        tomo.run(.2)
        assertTrue(tomo.quiet(BASS))
        assertEquals("Muted", says("Bass"))
        tomo.noWordIsCut("live, one muted")
        tomo.picture("live-one-out")
        node("Bass").performTouchInput { down(center); up() }
        tomo.run(.2)
        assertFalse(tomo.quiet(BASS))

        node("Lead").performTouchInput { down(center); repeat(8) { moveBy(Offset(0f, 12 * dp), 20) } }
        tomo.run(.2)
        tomo.picture("live-slides")
        node("Lead").performTouchInput { up() }
        tomo.run(.2)
        assertTrue(tomo.loud(LEAD) in .3f..<.6f, "softer: ${tomo.loud(LEAD)}")
        assertFalse(tomo.quiet(LEAD))

        compose.onNodeWithText("Mute all").performClick()
        tomo.run(.2)
        assertTrue(listOf(DRUMS, BASS, RHYTHM, LEAD).all { tomo.quiet(it) })
        compose.onNodeWithText("Unmute all").performClick()
        tomo.run(.2)
        assertTrue(listOf(DRUMS, BASS, RHYTHM, LEAD).none { tomo.quiet(it) })
        // The mixer shows the same.
        tomo.model.showMixer(true)
        tomo.settle()
        assertEquals(tomo.loud(LEAD), node("Lead volume").fetchSemanticsNode().config[SemanticsProperties.ProgressBarRangeInfo].current, .02f)
    }

    @Test
    @Config(qualifiers = COVER_SCREEN)
    fun while_it_plays_a_tap_waits_for_the_bar_and_shows_it() {
        val tomo = jam(COVER)
        tomo.model.showLive()
        tomo.model.groove.playOrPause()
        tomo.run(2.6 + tomo.rig.barSeconds * .4)
        node("Bass").performTouchInput { down(center); up() }
        tomo.run(.2)
        assertFalse(tomo.quiet(BASS))
        assertEquals("Muted from the next bar on", says("Bass"))
        tomo.noWordIsCut("live, one waits")
        tomo.picture("live-waits")
        node("Bass").performTouchInput { down(center); up() }
        tomo.run(.2)
        assertTrue(says("Bass").startsWith("Volume"))
        node("Bass").performTouchInput { down(center); up() }
        tomo.run(tomo.rig.barSeconds * 1.2)
        assertEquals("Muted", says("Bass"))
    }

    @Test
    @Config(qualifiers = COVER_SCREEN)
    fun solo_is_a_tap_or_as_long_as_he_stays_on_it() {
        val tomo = jam(COVER)
        tomo.model.showLive()
        tomo.settle()
        node("Solo Drums").performTouchInput { down(center); up() }
        tomo.run(.2)
        assertTrue(tomo.quiet(BASS) && tomo.quiet(LEAD) && !tomo.quiet(DRUMS), "only that one")
        tomo.picture("live-solo")
        node("Solo Drums").performTouchInput { down(center); up() }
        tomo.run(.2)
        assertFalse(tomo.quiet(BASS) || tomo.quiet(LEAD) || tomo.quiet(DRUMS))
        node("Solo Lead").performTouchInput { down(center) }
        tomo.run(.2)
        assertTrue(tomo.quiet(DRUMS))
        node("Solo Lead").performTouchInput { advanceEventTime(900); up() }
        tomo.run(.2)
        assertFalse(tomo.quiet(DRUMS))
        assertFalse(tomo.rig.tape.loops[LEAD.ordinal].muted, "the pad under it felt nothing")
    }

    private fun held(size: DpSize, name: String) {
        val tomo = jam(size)
        tomo.model.showLive()
        tomo.settle()
        val before = tomo.rig.tape.loops.map { it.volume to it.muted }
        for (pad in listOf("Bass", "Drums")) {
            node(pad).performTouchInput { down(center) }
            tomo.run(.2)
            node(pad).performTouchInput { advanceEventTime(600); move() }
            compose.mainClock.advanceTimeBy(700)
            tomo.run(.1)
            // Its settings never come up here.
            assertEquals(Over.LIVE, tomo.model.ui.value.over)
            node("Solo $pad").assertDoesNotExist()
            tomo.noWordIsCut("live, $pad held, $name")
            node(pad).performTouchInput { repeat(6) { moveBy(Offset(-9 * dp, -11 * dp), 20) } }
            tomo.run(.1)
            tomo.noWordIsCut("live, $pad bent, $name")
            tomo.picture("live-held-$pad-$name")
            node(pad).performTouchInput { up() }
            tomo.run(.2)
            node("Solo $pad").assertExists()
        }
        assertEquals(before, tomo.rig.tape.loops.map { it.volume to it.muted }, "no tap, no slide, and nothing is kept")
    }

    @Test @Config(qualifiers = COVER_SCREEN) fun a_held_pad_plays_with_its_sound_folded() = held(COVER, "cover")
    @Test @Config(qualifiers = COVER_SIDEWAYS) fun a_held_pad_plays_with_its_sound_sideways() = held(SIDEWAYS, "sideways")
    @Test fun a_held_pad_plays_with_its_sound_open() = held(OPEN, "open")

    @Test
    @Config(qualifiers = COVER_SCREEN)
    fun an_empty_pad_leads_to_its_pads() {
        val tomo = jam(COVER)
        tomo.model.showLive()
        tomo.settle()
        node("Samples").performClick()
        tomo.settle()
        assertNull(tomo.model.ui.value.over)
        assertEquals(GroovePart.SAMPLES, tomo.model.groove.part)
        // A second part of his song can be played from here, and a third one is made on Arrange.
        tomo.model.groove.chooseLetter(1)
        tomo.model.showLive()
        tomo.settle()
        node("Part A").performClick()
        tomo.settle()
        assertEquals(0, tomo.model.groove.state.value.letter)
        node("Part C, starts as a copy of Part A").assertDoesNotExist()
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


    private companion object { const val TIP = "Tap Tomo to play live." }
}
