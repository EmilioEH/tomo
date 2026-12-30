package com.emilioeh.tomo.play

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.DpSize
import com.emilioeh.tomo.contracts.Chord
import com.emilioeh.tomo.contracts.ChordQuality
import com.emilioeh.tomo.contracts.DrumVoice
import com.emilioeh.tomo.contracts.FirmwareId
import com.emilioeh.tomo.contracts.PlayGesture
import com.emilioeh.tomo.contracts.PlayGesture.Pad
import com.emilioeh.tomo.contracts.PlayGesture.PlayChord
import com.emilioeh.tomo.contracts.PlayGesture.Strum
import com.emilioeh.tomo.ui.COVER
import com.emilioeh.tomo.ui.COVER_SCREEN
import com.emilioeh.tomo.ui.COVER_SIDEWAYS
import com.emilioeh.tomo.ui.OPEN
import com.emilioeh.tomo.ui.OPEN_SCREEN
import com.emilioeh.tomo.ui.OnScreen
import com.emilioeh.tomo.ui.SIDEWAYS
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
class PlayScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private fun middleOf(spoken: String): Offset = compose.onNodeWithContentDescription(spoken).fetchSemanticsNode().boundsInRoot.center

    @Test
    fun a_tapped_chord_sounds_and_stops() {
        val tomo = OnScreen(compose, OPEN, FirmwareId.FOMNI).show()
        compose.onNodeWithContentDescription("C major").performClick()
        assertEquals(listOf<PlayGesture>(PlayChord(Chord(0, ChordQuality.MAJOR)), PlayChord(null)), tomo.heard)
    }

    @Test
    fun ribbon_slide_plays_each_zone_once() {
        val tomo = OnScreen(compose, OPEN, FirmwareId.FOMNI).show()
        val from = middleOf("String 1")
        val to = middleOf("String 16")
        compose.onRoot().performTouchInput {
            down(from)
            moveTo(to, delayMillis = 16) // one fast swipe: Android tells only the start and the end
            up()
        }
        assertEquals((0..15).map<Int, PlayGesture> { Strum(it) }, tomo.heard)
    }

    @Test
    fun ten_fingers_down_and_up_leaves_nothing_sounding() {
        val tomo = OnScreen(compose, OPEN, FirmwareId.STOCK_V16).show()
        val pads = listOf("C", "D", "E", "F", "G", "A", "B", "C, higher", "Kick", "Clap").map(::middleOf)
        compose.onRoot().performTouchInput {
            pads.forEachIndexed { finger, at -> down(finger, at) }
        }
        compose.waitForIdle()
        assertEquals((0..7).toSet(), tomo.model.play.state.value.pads)
        assertEquals(setOf(DrumVoice.KICK, DrumVoice.CLAP), tomo.model.play.state.value.drums)
        tomo.picture("ten-fingers-stock-open")
        compose.onRoot().performTouchInput { pads.indices.reversed().forEach { up(it) } }
        assertNothingSounds(tomo)
    }

    @Test
    fun a_touch_the_system_cancels_lets_go() {
        val tomo = OnScreen(compose, OPEN, FirmwareId.STOCK_V16).show()
        val at = middleOf("E")
        compose.onRoot().performTouchInput { down(at) }
        assertEquals(setOf(2), tomo.model.play.state.value.pads)
        compose.onRoot().performTouchInput { cancel() }
        assertNothingSounds(tomo)
    }

    @Test
    fun folding_under_a_finger_lets_go() {
        val tomo = OnScreen(compose, OPEN, FirmwareId.FOMNI).show()
        val at = middleOf("G major")
        compose.onRoot().performTouchInput { down(at) }
        assertEquals(CHORD_PADS[2], tomo.model.play.state.value.chord)
        tomo.size = COVER
        compose.waitForIdle()
        compose.onRoot().performTouchInput { up() }
        assertNull(tomo.model.play.state.value.chord)
        assertEquals(PlayChord(null), tomo.heard.last())
    }

    @Test
    fun sliding_to_the_next_pad_moves_on() {
        val tomo = OnScreen(compose, OPEN, FirmwareId.FOMNI).show()
        val f = middleOf("F major")
        val c = middleOf("C major")
        compose.onRoot().performTouchInput { down(f); moveTo(c); up() }
        assertEquals(listOf(5, 0, null), tomo.heard.filterIsInstance<PlayChord>().map { it.chord?.root }.filterIndexed { i, r -> i == 0 || r != null || i == tomo.heard.lastIndex })
    }

    @Test
    fun a_screen_reader_can_play_too() {
        val tomo = OnScreen(compose, OPEN, FirmwareId.FOMNI).show()
        compose.onNodeWithContentDescription("A minor").fetchSemanticsNode().config.first { it.key.name == "OnClick" }.let {
            @Suppress("UNCHECKED_CAST")
            compose.runOnIdle { (it.value as androidx.compose.ui.semantics.AccessibilityAction<() -> Boolean>).action!!() }
        }
        compose.mainClock.advanceTimeBy(700)
        compose.waitForIdle()
        assertEquals(listOf<PlayGesture>(PlayChord(Chord(9, ChordQuality.MINOR)), PlayChord(null)), tomo.heard)
    }

    @Test
    fun fomnis_own_drums_have_a_switch_only_there() {
        val tomo = OnScreen(compose, OPEN).show()
        compose.onNodeWithText("Its drums").assertDoesNotExist()
        tomo.link.plugIn(com.emilioeh.tomo.profiles.Profiles.of(FirmwareId.FOMNI))
        compose.waitForIdle()
        compose.onNodeWithText("Its drums").performClick()
        assertTrue(PlayGesture.Rhythm(true) in tomo.link.performed)
        for (other in FirmwareId.entries - FirmwareId.FOMNI) {
            tomo.link.plugIn(com.emilioeh.tomo.profiles.Profiles.of(other))
            compose.waitForIdle()
            compose.onNodeWithText("Its drums").assertDoesNotExist()
        }
    }

    @Test
    fun an_fm1_without_parts_has_its_own_pads_and_a_take_brings_the_jams() {
        val tomo = OnScreen(compose, OPEN, FirmwareId.FOMNI).show(lessMotion = true)
        compose.onNodeWithContentDescription("Kick").assertDoesNotExist()
        compose.onNode(androidx.compose.ui.test.hasContentDescription("FoMni-1")).assertExists()
        compose.mainClock.autoAdvance = false
        compose.onNodeWithContentDescription("Record Drums").performClick()
        tomo.run(.1)
        compose.onNodeWithContentDescription("Kick").assertExists()
        compose.onNodeWithContentDescription("Stop recording Drums").performClick()
        tomo.run(.1)
        compose.onNodeWithContentDescription("Kick").assertDoesNotExist()
    }

    // ---- the pads of the chosen part

    @Test
    fun all_ten_fingers_play_the_part_and_let_go() {
        val tomo = OnScreen(compose, OPEN).show()
        compose.onNodeWithContentDescription("Lead").performClick()
        compose.waitForIdle()
        val pads = listOf("C", "D", "E", "F", "G", "A", "B", "C, higher").map(::middleOf)
        compose.onRoot().performTouchInput { pads.forEachIndexed { finger, at -> down(finger, at) } }
        compose.waitForIdle()
        assertEquals((0..7).toSet(), tomo.model.groove.state.value.down)
        tomo.rig.run(.2)
        assertTrue(tomo.phone.heard.any { kotlin.math.abs(it) > .01 })
        compose.onRoot().performTouchInput { pads.indices.reversed().forEach { up(it) } }
        compose.waitForIdle()
        assertEquals(emptySet(), tomo.model.groove.state.value.down)
    }

    @Test
    fun folding_under_a_finger_lets_go_of_a_part_too() {
        val tomo = OnScreen(compose, OPEN).show()
        val at = middleOf("Snare")
        compose.onRoot().performTouchInput { down(at) }
        assertEquals(setOf(1), tomo.model.groove.state.value.down)
        tomo.size = COVER
        compose.waitForIdle()
        compose.onRoot().performTouchInput { up() }
        assertEquals(emptySet(), tomo.model.groove.state.value.down)
    }

    @Test
    fun a_sound_of_his_own_lies_under_the_drums() {
        val tomo = OnScreen(compose, OPEN).show()
        tomo.rig.recordSound()
        compose.waitForIdle()
        val name = tomo.model.sound.state.value.sounds[0]!!.name
        compose.onNodeWithContentDescription(name).performTouchInput { down(center) }
        tomo.rig.run(.05)
        assertTrue(tomo.phone.now.soundsPlaying != 0)
        compose.onNodeWithContentDescription(name).performTouchInput { up() }
        compose.onNodeWithContentDescription("Empty sound 2").performTouchInput { down(center); up() }
        assertEquals(1, tomo.model.sound.state.value.chosen)
        assertTrue(tomo.model.sound.state.value.catching != null, "an empty one is filled right there")
    }

    @Test
    fun key_lights_show_only_on_v16() {
        val tomo = OnScreen(compose, OPEN).show()
        for (id in FirmwareId.entries) {
            tomo.link.plugIn(com.emilioeh.tomo.profiles.Profiles.of(id))
            compose.waitForIdle()
            compose.onNodeWithText("Key lights").let { if (id == FirmwareId.STOCK_V16) it.assertExists() else it.assertDoesNotExist() }
        }
    }

    // ---- pictures at the sizes of Emilio's phone

    @Test
    fun pictures_open() = pictures("open", OPEN)

    @Test
    fun pictures_open_large_text() = pictures("open-large-text", OPEN, 1.5f)

    @Test
    @Config(qualifiers = COVER_SCREEN)
    fun pictures_cover() = pictures("cover", COVER)

    @Test
    @Config(qualifiers = COVER_SCREEN)
    fun pictures_cover_large_text() = pictures("cover-large-text", COVER, 1.5f)

    @Test
    @Config(qualifiers = COVER_SIDEWAYS)
    fun pictures_cover_sideways() = pictures("cover-sideways", SIDEWAYS)

    private fun pictures(where: String, size: DpSize, text: Float = 1f) {
        val tomo = OnScreen(compose, size).show(text)
        compose.onNodeWithContentDescription("Rhythm").performClick()
        compose.waitForIdle()
        tomo.everyButtonIsFine()
        tomo.picture("play-$where-no-fm1")
        for (id in listOf(FirmwareId.FOMNI, FirmwareId.MELODEE, FirmwareId.LOOM8, FirmwareId.STOCK_V16)) {
            tomo.link.plugIn(com.emilioeh.tomo.profiles.Profiles.of(id))
            compose.waitForIdle()
            when (id) {
                FirmwareId.FOMNI -> tomo.model.play.chordDown(1, CHORD_PADS[1])
                FirmwareId.LOOM8 -> tomo.model.play.throwDown(1, 2)
                else -> { tomo.model.play.padDown(1, 4); tomo.model.play.drumDown(2, DrumVoice.KICK) }
            }
            compose.waitForIdle()
            tomo.everyButtonIsFine()
            tomo.picture("play-$where-${id.name.lowercase()}")
        }
    }

    private fun assertNothingSounds(tomo: OnScreen) {
        compose.waitForIdle()
        val on = mutableSetOf<Int>()
        tomo.heard.filterIsInstance<Pad>().forEach { if (it.velocity > 0) on += it.note else on -= it.note }
        assertEquals(emptySet<Int>(), on)
        assertEquals(emptySet<Int>(), tomo.model.play.state.value.pads)
        assertEquals(emptySet<DrumVoice>(), tomo.model.play.state.value.drums)
    }
}
