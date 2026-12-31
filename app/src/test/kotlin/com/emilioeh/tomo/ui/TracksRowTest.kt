package com.emilioeh.tomo.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasStateDescription
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.DpSize
import com.emilioeh.tomo.Over
import com.emilioeh.tomo.contracts.GroovePart
import kotlin.math.abs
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

/** His tracks in their row over the timeline, and the line that is left when he puts them away. Hiding is what he worried about most. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = OPEN_SCREEN)
class TracksRowTest {
    @get:Rule
    val compose = createComposeRule()

    private fun node(spoken: String) = compose.onNodeWithContentDescription(spoken)
    private fun where(spoken: String): Rect = node(spoken).fetchSemanticsNode().boundsInRoot
    private fun line(tomo: OnScreen) = node("Show the tracks. ${tomo.model.groove.state.value.name(tomo.model.groove.part)} is picked")
    private fun OnScreen.keptHidden() = runBlocking { rig.settings.settings.first().tracksHidden }
    private val OnScreen.part get() = model.groove.part
    private val OnScreen.hidden get() = model.ui.value.tracksHidden

    private fun OnScreen.hide() {
        node("Lead").performTouchInput { down(center); repeat(6) { moveBy(Offset(0f, 12f)) }; up() }
        settle()
        assertTrue(hidden)
    }

    // ---- putting it away and back

    @Test
    @Config(qualifiers = COVER_SCREEN)
    fun a_swipe_down_puts_it_away_and_a_swipe_up_brings_it_back() {
        val tomo = OnScreen(compose, COVER).show()
        assertFalse(tomo.hidden, "it begins there")
        tomo.hide()
        assertTrue(tomo.keptHidden())
        assertEquals(GroovePart.DRUMS, tomo.part, "the swipe began on Lead, and picked nothing")
        node("Lead").assertDoesNotExist()
        line(tomo).performTouchInput { down(center); repeat(4) { moveBy(Offset(0f, -10f)) }; up() }
        tomo.settle()
        assertFalse(tomo.hidden)
        assertFalse(tomo.keptHidden())
        node("Lead").assertIsDisplayed()
        assertEquals(GroovePart.DRUMS, tomo.part)
    }

    @Test
    @Config(qualifiers = COVER_SCREEN)
    fun a_tap_on_the_line_brings_it_back_and_picks_nothing() {
        val tomo = OnScreen(compose, COVER).show()
        tomo.hide()
        line(tomo).performTouchInput { down(centerRight - Offset(20f, 0f)); advanceEventTime(60); up() }
        tomo.settle()
        assertFalse(tomo.hidden)
        assertEquals(GroovePart.DRUMS, tomo.part)
    }

    @Test
    @Config(qualifiers = COVER_SCREEN)
    fun a_tap_that_slips_a_little_still_picks() {
        val tomo = OnScreen(compose, COVER).show()
        node("Bass").performTouchInput { down(center); moveBy(Offset(3f, 11f)); up() }
        tomo.settle()
        assertEquals(GroovePart.BASS, tomo.part)
        // And a swipe that he thinks better of leaves it all as it was.
        node("Lead").performTouchInput { down(center); repeat(10) { moveBy(Offset(0f, 4f), 30) }; repeat(10) { moveBy(Offset(0f, -4f), 30) }; advanceEventTime(300); up() }
        tomo.settle()
        assertFalse(tomo.hidden)
        assertEquals(GroovePart.BASS, tomo.part)
        node("Lead").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = COVER_SCREEN)
    fun putting_it_away_ends_no_take_and_is_remembered_on_every_page() {
        val tomo = OnScreen(compose, COVER).show()
        tomo.beatRuns()
        tomo.model.setMetronome(true)
        tomo.settle()
        node("Bass").performClick()
        tomo.settle()
        node("Record Bass").performClick()
        tomo.run(tomo.rig.barSeconds + .2)
        node("Hide the tracks").performSemanticsAction(SemanticsActions.OnClick)
        tomo.run(.2)
        assertTrue(tomo.model.groove.state.value.recording)
        for (page in listOf(Page.ARRANGE, Page.PLAY)) {
            tomo.model.openPage(page)
            tomo.run(.2)
            line(tomo).assertIsDisplayed()
        }
        line(tomo).performSemanticsAction(SemanticsActions.OnClick)
        tomo.run(.2)
        node("Drums").assertIsDisplayed()
        assertTrue(tomo.model.groove.state.value.recording)
        assertFalse(tomo.keptHidden())
    }

    // ---- switching while it is away

    @Test
    @Config(qualifiers = COVER_SCREEN)
    fun sliding_along_the_line_shows_the_names_and_letting_go_picks_one() {
        val tomo = OnScreen(compose, COVER).show()
        tomo.hide()
        compose.onNodeWithText("Bass").assertDoesNotExist()
        val wide = line(tomo).fetchSemanticsNode().size.width
        line(tomo).performTouchInput { down(Offset(wide * .1f, centerY)); moveTo(Offset(wide * .2f, centerY)); moveTo(Offset(wide * .3f, centerY)) }
        tomo.settle()
        for (name in listOf("Bass", "Rhythm", "Lead", "Samples")) compose.onNodeWithText(name).assertIsDisplayed()
        val names = compose.onNodeWithText("Bass").fetchSemanticsNode().boundsInRoot
        val finger = where("Show the tracks. Drums is picked")
        assertTrue(names.bottom < finger.top && names.bottom > finger.top - 60, "right over his finger: $names over $finger")
        assertEquals(GroovePart.DRUMS, tomo.part, "nothing is picked before he lets go")
        line(tomo).performTouchInput { moveTo(Offset(wide * .7f, centerY)); up() }
        tomo.settle()
        assertEquals(GroovePart.LEAD, tomo.part)
        assertTrue(tomo.hidden, "it stays away")
        compose.onNodeWithText("Bass").assertDoesNotExist()
    }

    @Test
    fun resting_on_the_line_shows_the_names_too_and_a_finger_that_climbs_onto_one_picks_it() {
        val tomo = OnScreen(compose, OPEN).show()
        tomo.hide()
        val wide = line(tomo).fetchSemanticsNode().size.width
        line(tomo).performTouchInput { down(Offset(wide * .5f, centerY)); advanceEventTime(400); move() }
        tomo.settle()
        compose.onAllNodesWithText("Rhythm")[0].assertIsDisplayed()
        line(tomo).performTouchInput { moveBy(Offset(4f, -30f)); up() }
        tomo.settle()
        assertEquals(GroovePart.RHYTHM, tomo.part)
        assertTrue(tomo.hidden)
    }

    @Test
    @Config(qualifiers = COVER_SCREEN)
    fun a_screen_reader_has_plain_words_for_all_of_it() {
        val tomo = OnScreen(compose, COVER).show(lessMotion = true)
        node("Hide the tracks").performSemanticsAction(SemanticsActions.OnClick)
        tomo.settle()
        val more = line(tomo).fetchSemanticsNode().config[SemanticsActions.CustomActions]
        assertEquals(listOf("Pick Bass", "Pick Rhythm", "Pick Lead", "Pick Samples"), more.map { it.label })
        compose.runOnUiThread { more.first { it.label == "Pick Lead" }.action() }
        tomo.settle()
        assertEquals(GroovePart.LEAD, tomo.part)
    }

    // ---- nothing moves under his fingers

    private fun padsStay(screen: DpSize) {
        val tomo = OnScreen(compose, screen).show()
        val pads = mapOf(
            GroovePart.DRUMS to listOf("Kick", "Clap", "Empty sound 4"), GroovePart.BASS to listOf("C major, lowest note", "Hold the chord", "Sus chord"), GroovePart.RHYTHM to listOf("C major", "Hold the chord", "One octave up"),
            GroovePart.LEAD to listOf("C major", "Hold the chord"), GroovePart.SAMPLES to listOf("Empty sound 1", "Empty sound 8"),
        )
        for ((part, all) in pads) {
            tomo.model.groove.choose(part)
            tomo.settle()
            val there = all.filter { compose.onAllNodes(hasContentDescription(it)).fetchSemanticsNodes().size == 1 }
            assertTrue(there.isNotEmpty(), "$part")
            val before = there.associateWith(::where)
            val strings = part in listOf(GroovePart.BASS, GroovePart.RHYTHM, GroovePart.LEAD)
            val string = if (strings) where("String 1") else null
            val time = where("Play the song")
            tomo.model.showTracks(false)
            // Also halfway, and not only when it has come to rest.
            for (moment in 1..5) {
                compose.mainClock.advanceTimeBy(48)
                for ((pad, place) in before) assertEquals(place, where(pad), "$pad of $part")
            }
            tomo.settle()
            for ((pad, place) in before) assertEquals(place, where(pad), "$pad of $part")
            assertEquals(time, where("Play the song"))
            if (string != null) where("String 1").let {
                assertEquals(string.top, it.top, "the strings begin where they did")
                assertTrue(it.height > string.height + 15, "and reach further down: ${string.height} to ${it.height}")
            }
            tomo.model.showTracks(true)
            tomo.settle()
            for ((pad, place) in before) assertEquals(place, where(pad), "$pad of $part, back again")
        }
    }

    @Test fun pads_stay_where_they_are_open() = padsStay(OPEN)
    @Test @Config(qualifiers = COVER_SCREEN) fun pads_stay_where_they_are_folded() = padsStay(COVER)
    @Test @Config(qualifiers = COVER_SIDEWAYS) fun pads_stay_where_they_are_sideways() = padsStay(SIDEWAYS)

    /** Every place around the line belongs to one thing only: the strings over it, the line, or the music under it. */
    @Test
    @Config(qualifiers = COVER_SCREEN)
    fun the_strings_the_line_and_the_music_never_catch_each_others_finger() {
        val tomo = OnScreen(compose, COVER).show()
        tomo.model.groove.openSteps(GroovePart.RHYTHM)
        tomo.model.groove.tapSquare(0, 0.0, .25)
        tomo.model.groove.close()
        tomo.beatRuns()
        tomo.model.groove.playOrPause()
        tomo.run(.2)
        tomo.model.showTracks(false)
        tomo.run(.2)
        val string = where("String 5")
        val line = line(tomo).fetchSemanticsNode().boundsInRoot
        assertTrue(string.bottom <= line.top, "$string over $line")
        assertTrue(line.height >= 28, "much taller than it looks: ${line.height}")

        // All the way along the lowest edge of the strings.
        compose.onRoot().performTouchInput { down(Offset(string.left, string.bottom - 2)); repeat(8) { moveBy(Offset(30f, 0f)) }; up() }
        tomo.settle()
        assertTrue(tomo.hidden && tomo.part == GroovePart.RHYTHM)
        // From the strings down over the line: they keep that finger.
        compose.onRoot().performTouchInput { down(Offset(string.left, string.bottom - 6)); repeat(5) { moveBy(Offset(6f, 9f)) }; up() }
        tomo.settle()
        assertTrue(tomo.hidden && tomo.part == GroovePart.RHYTHM)
        // From the line up over the strings, the line keeps it.
        compose.onRoot().performTouchInput { down(Offset(line.left + 20, line.top + 1)); advanceEventTime(400); moveBy(Offset(0f, -8f)); moveBy(Offset(line.width * .3f, 0f)); up() }
        tomo.settle()
        assertEquals(GroovePart.BASS, tomo.part)
        assertTrue(tomo.hidden)
        assertFalse(tomo.rig.tape.pulled, "the music runs on")
        // And under it, he holds the music.
        compose.onRoot().performTouchInput { down(Offset(line.center.x, line.bottom + 5)) }
        tomo.run(.1)
        assertTrue(tomo.rig.tape.pulled)
        compose.onRoot().performTouchInput { moveBy(Offset(0f, -20f)); up() }
        tomo.run(.1)
        assertFalse(tomo.rig.tape.pulled)
        assertTrue(tomo.hidden)
    }

    @Test
    @Config(qualifiers = COVER_SCREEN)
    fun one_hand_plays_while_the_other_slides() {
        val tomo = OnScreen(compose, COVER).show()
        tomo.model.groove.choose(GroovePart.RHYTHM)
        tomo.model.showTracks(false)
        tomo.settle()
        val pad = where("C major").center
        val line = line(tomo).fetchSemanticsNode().boundsInRoot
        compose.onRoot().performTouchInput { down(1, pad); down(2, Offset(line.left + 30, line.center.y)) }
        tomo.settle()
        val held = tomo.model.groove.state.value.down
        assertEquals(1, held.size)
        compose.onRoot().performTouchInput { moveTo(2, Offset(line.left + line.width * .3f, line.center.y)) }
        tomo.settle()
        assertEquals(held, tomo.model.groove.state.value.down, "his chord goes on")
        compose.onRoot().performTouchInput { up(1); up(2) }
        tomo.settle()
        assertEquals(GroovePart.BASS, tomo.part)
        assertEquals(emptySet(), tomo.model.groove.state.value.down)
    }

    // ---- the row itself

    @Test
    fun holding_a_track_mutes_it_on_every_page_and_what_he_plays_stays() {
        val tomo = OnScreen(compose, OPEN).show(lessMotion = true)
        tomo.model.groove.openSteps(GroovePart.BASS)
        tomo.model.groove.tapSquare(0, 0.0, .25)
        tomo.model.groove.choose(GroovePart.RHYTHM)
        for (page in listOf(Page.PLAY, Page.ARRANGE)) {
            tomo.model.openPage(page)
            tomo.settle()
            node("Bass").performTouchInput { longClick() }
            tomo.run(.1)
            assertTrue(tomo.rig.tape.loops[1].muted, "$page")
            compose.onNode(hasContentDescription("Bass") and hasStateDescription("Muted")).assertIsDisplayed()
            assertEquals(GroovePart.RHYTHM, tomo.part)
            assertNull(tomo.model.ui.value.over)
            node("Bass").performTouchInput { longClick() }
            tomo.run(.1)
            assertFalse(tomo.rig.tape.loops[1].muted)
        }
        node("Lead").performTouchInput { longClick() }
        tomo.run(.1)
        assertFalse(tomo.rig.tape.loops[3].muted, "an empty one has nothing to mute")
    }

    private fun namesUnderSliders(screen: DpSize) {
        val tomo = OnScreen(compose, screen).show()
        tomo.hide()
        for (more in listOf(null, GroovePart.DRUMS, GroovePart.BASS, GroovePart.LEAD)) {
            more?.let(tomo.model::addTrack)
            tomo.model.showMixer(true)
            tomo.settle()
            // They are the only names there, so in the mixer the row is there also when he put it away.
            val groove = tomo.model.groove.state.value
            for (part in groove.tracks) {
                val name = groove.name(part)
                val under = where(if (part == tomo.part) "$name, options" else name)
                val slider = where("Loudness of $name")
                assertTrue(abs(under.center.x - slider.center.x) < 1.5f, "$name under $slider: $under")
                assertTrue(under.top > slider.bottom)
                node("Mute $name").assertIsDisplayed()
                node("Hear only $name").assertIsDisplayed()
            }
            tomo.model.showMixer(false)
            tomo.settle()
            line(tomo).assertIsDisplayed()
        }
    }

    @Test fun in_the_mixer_each_name_is_under_its_slider_open() = namesUnderSliders(OPEN)
    @Test @Config(qualifiers = COVER_SCREEN) fun in_the_mixer_each_name_is_under_its_slider_folded() = namesUnderSliders(COVER)

    @Test
    @Config(qualifiers = COVER_SCREEN)
    fun from_the_mixer_a_track_tapped_twice_opens_its_sliders_and_leads_back() {
        val tomo = OnScreen(compose, COVER).show(lessMotion = true)
        node("Open the mixer").performClick()
        tomo.settle()
        node("Bass").performClick()
        tomo.settle()
        assertEquals(Over.MIXER to GroovePart.BASS, tomo.model.ui.value.over to tomo.part)
        node("Bass, options").performClick()
        tomo.settle()
        node("Echo on Bass").assertIsDisplayed()
        node("Bass, options").performClick()
        tomo.settle()
        assertEquals(Over.MIXER, tomo.model.ui.value.over)
    }

    @Test
    @Config(qualifiers = COVER_SCREEN)
    fun add_opens_and_closes() {
        val tomo = OnScreen(compose, COVER).show(lessMotion = true)
        node("Add a track").performClick()
        tomo.settle()
        assertEquals(Over.ADD, tomo.model.ui.value.over)
        node("Add a track").performClick()
        tomo.settle()
        assertNull(tomo.model.ui.value.over)
    }
}
