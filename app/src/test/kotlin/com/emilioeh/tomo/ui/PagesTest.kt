package com.emilioeh.tomo.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasStateDescription
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import com.emilioeh.tomo.TrackTab
import com.emilioeh.tomo.audio.tape.LoopState
import com.emilioeh.tomo.audio.fx.FxKnob
import com.emilioeh.tomo.contracts.DrumVoice
import com.emilioeh.tomo.contracts.ExportedWav
import com.emilioeh.tomo.contracts.FirmwareId
import com.emilioeh.tomo.contracts.Fm1Readout
import com.emilioeh.tomo.contracts.GroovePart
import com.emilioeh.tomo.contracts.Quantize
import com.emilioeh.tomo.contracts.QuantizeTo
import com.emilioeh.tomo.contracts.PcmSource
import com.emilioeh.tomo.contracts.PlayGesture
import com.emilioeh.tomo.contracts.WavExporter
import com.emilioeh.tomo.groove.word
import com.emilioeh.tomo.profiles.Profiles
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The Groove, Sound and FM-1 pages under a finger. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = OPEN_SCREEN)
class PagesTest {
    @get:Rule
    val compose = createComposeRule()

    private fun tap(spoken: String, seen: Boolean = false) = (if (seen) compose.onNodeWithText(spoken) else compose.onNodeWithContentDescription(spoken)).performClick()

    // ---- Groove

    @Test
    fun a_sound_is_recorded_muted_and_erased_with_a_finger() {
        val tomo = OnScreen(compose, OPEN).show()
        tomo.openArrange()
        tomo.beatRuns()
        tomo.model.setMetronome(true)
        tomo.settle()
        tap("Set up the song: C major, 96 beats a minute, metronome on")
        tomo.settle()
        tap("Settings: recording, sound output, Kid Lock")
        tomo.settle()
        tap("Record as audio")
        tap("Close")
        tomo.settle()
        tap("Record Drums")
        assertEquals(LoopState.WAITING, tomo.rig.tape.loops[0].state)
        tomo.run(.1)
        compose.onAllNodesWithText("Get ready", substring = true).onFirst().assertIsDisplayed()
        tomo.run(tomo.rig.barSeconds + .2)
        compose.onAllNodesWithText("Recording", substring = true).onFirst().assertIsDisplayed()
        tap("Stop recording Drums")
        tomo.run(tomo.rig.barSeconds)
        // Holding a track opens its settings, and there is Mute.
        compose.onNodeWithContentDescription("Drums, settings").performTouchInput { longClick() }
        tomo.run(.2)
        tap("Mute Drums")
        tomo.run(.2)
        tap("Close the settings of Drums")
        tomo.run(.2)
        assertEquals(LoopState.MUTED, tomo.rig.tape.loops[0].state)
        compose.onNode(hasContentDescription("Drums, settings") and hasStateDescription("Muted")).assertIsDisplayed()

        // Erasing takes a long press, so a slip does nothing.
        compose.onNodeWithText("Hold to erase it").performClick()
        tomo.run(.2)
        assertEquals(LoopState.MUTED, tomo.rig.tape.loops[0].state)
        compose.onNodeWithText("Hold to erase it").performTouchInput { down(center); advanceEventTime(1_500) }
        repeat(6) { compose.mainClock.advanceTimeBy(250); compose.waitForIdle() }
        compose.onNodeWithText("Hold to erase it").performTouchInput { up() }
        tomo.run(.2)
        assertEquals(LoopState.EMPTY, tomo.rig.tape.loops[0].state)
    }

    private fun openSteps(part: GroovePart, size: androidx.compose.ui.unit.DpSize = OPEN): OnScreen {
        val tomo = OnScreen(compose, size).show(lessMotion = true)
        tomo.openArrange()
        tomo.model.groove.openSteps(part)
        tomo.settle()
        return tomo
    }

    private fun OnScreen.beats(part: GroovePart) = model.groove.state.value.of(part).timing.notes.map { it.beat }.sorted()
    private fun square(lane: String, beat: Int, square: Int) = compose.onNodeWithContentDescription("$lane, beat $beat, square $square")

    @Test
    fun squares_are_tapped_in_and_out() {
        val tomo = OnScreen(compose, OPEN).show(lessMotion = true)
        tomo.openArrange()
        tomo.settle()
        square("Kick", 1, 1).performTouchInput { click() }
        square("Kick", 2, 3).performTouchInput { click() }
        tomo.model.groove.pickLane(1)
        tomo.settle()
        square("Snare", 2, 1).performTouchInput { click() }
        tomo.model.groove.pickLane(0)
        tomo.settle()
        assertEquals(listOf(0.0, 1.0, 1.5), tomo.beats(GroovePart.DRUMS))
        square("Kick", 1, 1).performTouchInput { click() }
        tomo.settle()
        assertEquals(listOf(1.0, 1.5), tomo.beats(GroovePart.DRUMS))
        compose.onAllNodesWithContentDescription("Undo").onLast().performClick()
        tomo.settle()
        assertEquals(listOf(0.0, 1.0, 1.5), tomo.beats(GroovePart.DRUMS))
        tap("Bass")
        tomo.settle()
        assertEquals(GroovePart.BASS, tomo.model.groove.part)
    }

    @Test
    fun a_note_is_pulled_long_held_and_slid() {
        val tomo = openSteps(GroovePart.BASS)
        fun note() = tomo.model.groove.state.value.of(GroovePart.BASS).timing.notes.single()
        square("C", 1, 1).performTouchInput { swipe(center, center + androidx.compose.ui.geometry.Offset(width * 2f, 0f), 300) }
        tomo.settle()
        assertEquals(.75, note().note.beats, 1e-6)
        square("C", 1, 1).performTouchInput { longClick() }
        tomo.settle()
        assertNotNull(tomo.model.groove.state.value.picked)
        compose.onNodeWithText("Longer").performClick()
        tomo.settle()
        assertEquals(1.5, note().note.beats, 1e-6)
        square("C", 1, 1).performTouchInput { down(center); advanceEventTime(600) }
        compose.mainClock.advanceTimeBy(600)
        square("C", 1, 1).performTouchInput { moveBy(androidx.compose.ui.geometry.Offset(width * 1.3f, 0f)); up() }
        tomo.settle()
        assertTrue(note().beat in .2.. .5, "it goes where his finger goes, not to a square: ${note().beat}")
    }

    @Test
    fun a_beat_can_have_three_squares() {
        val tomo = openSteps(GroovePart.DRUMS)
        square("Kick", 2, 4).performTouchInput { longClick() }
        tomo.settle()
        assertEquals(emptyList(), tomo.beats(GroovePart.DRUMS), "holding puts nothing there")
        compose.onNodeWithText("3 squares").performClick()
        tomo.settle()
        square("Kick", 2, 4).assertDoesNotExist()
        square("Kick", 2, 3).performTouchInput { click() }
        tomo.settle()
        assertEquals(5 / 3.0, tomo.beats(GroovePart.DRUMS).single(), 1e-6)
    }

    /** Folded, with the smallest squares that there are. */
    @Test
    @Config(qualifiers = COVER_SCREEN)
    fun a_step_size_is_picked_and_32nds_can_be_hit() {
        val tomo = openSteps(GroovePart.DRUMS, COVER)
        square("Kick", 1, 2).performTouchInput { click() }
        tomo.settle()
        fun pick(name: String) {
            compose.onNodeWithContentDescription("Step size:", substring = true).performClick()
            tomo.settle()
            compose.onNodeWithContentDescription("$name,", substring = true).performClick()
            tomo.settle()
        }
        pick("32nds")
        tomo.everyButtonIsFine()
        square("Kick", 1, 3).assertExists()
        for (k in 5..8) { square("Kick", 2, k).performTouchInput { click() }; tomo.settle() }
        assertEquals(listOf(.25, 1.5, 1.625, 1.75, 1.875), tomo.beats(GroovePart.DRUMS))
        pick("4ths")
        square("Kick", 2, 2).assertDoesNotExist()
        compose.onNodeWithContentDescription("Kick, beat 1, between two squares").performTouchInput { click() }
        tomo.settle()
        assertEquals(listOf(1.5, 1.625, 1.75, 1.875), tomo.beats(GroovePart.DRUMS))
        pick("Triplets")
        square("Kick", 3, 3).performTouchInput { click() }
        tomo.settle()
        assertEquals(2 + 2 / 3.0, tomo.beats(GroovePart.DRUMS).last(), 1e-9)
    }

    @Test
    @Config(qualifiers = COVER_SCREEN)
    fun octave_and_swing_are_a_few_taps_away() {
        val tomo = openSteps(GroovePart.BASS, COVER)
        square("C", 1, 3).performTouchInput { click() }
        tomo.settle()
        // Swing is with the squares, and the octave with the strings.
        tap("Quantize Bass: Off. Change")
        tomo.settle()
        compose.onNodeWithContentDescription("Swing Bass").performScrollTo().performClick()
        tomo.settle()
        compose.onNodeWithContentDescription("How much the song swings").performSemanticsAction(SemanticsActions.SetProgress) { it(.9f) }
        tomo.settle()
        assertTrue(tomo.model.groove.state.value.swing > .7)
        assertEquals(tomo.model.groove.state.value.swing, tomo.beats(GroovePart.BASS).single(), 1e-9)
        tap("Close the settings of Bass")
        tomo.openPlay()
        tomo.settle()
        fun octave() = tomo.model.groove.state.value.of(GroovePart.BASS).octave
        repeat(3) { tap("One octave up") }
        assertEquals(2, octave(), "and no higher")
        tap("One octave down")
        tomo.settle()
        assertEquals(1, octave())
        for (part in GroovePart.entries.take(5)) for (notes in listOf(false, true)) {
            tomo.model.groove.choose(part)
            tomo.model.groove.setAllNotes(notes)
            tomo.settle()
            val there = compose.onAllNodesWithContentDescription("One octave up").fetchSemanticsNodes().size
            assertEquals(if (part in listOf(GroovePart.DRUMS, GroovePart.SAMPLES)) 0 else 1, there, "$part, $notes")
        }
    }

    // ---- the red button keeps what is on the screen

    @Test
    @Config(qualifiers = COVER_SCREEN)
    fun in_the_mixer_the_red_button_keeps_slider_moves_and_never_notes() {
        val tomo = openSteps(GroovePart.BASS, COVER)
        val groove = tomo.model.groove
        val moves = tomo.model.sound.moves
        groove.tapSquare(0, 0.0, .25)
        tomo.beatRuns()
        tap("Open the mixer")
        tomo.settle()
        val before = groove.state.value.of(GroovePart.BASS).book
        tap("Record slider moves")
        tomo.run(.6)
        assertTrue(tomo.rig.tape.playing, "the jam starts by itself")
        assertTrue(moves.state.value.recording)
        assertTrue(!groove.isRecording)
        compose.onNodeWithText("Keeping slider moves").assertIsDisplayed()
        val slider = compose.onNodeWithContentDescription("Bass volume")
        slider.performTouchInput { down(center) }
        tomo.run(.3)
        assertEquals(setOf("level.1"), moves.state.value.held)
        slider.performTouchInput { up() }
        tomo.run(.1)
        assertEquals(setOf("level.1"), moves.state.value.moves.keys)
        // On to the effects and a track's own options, and it goes on.
        tap("Effects", true)
        tomo.run(.1)
        tomo.model.openTrack(GroovePart.BASS, TrackTab.EFFECTS)
        tomo.run(.1)
        assertTrue(moves.state.value.recording)
        // He came from the mixer, so that is where he goes back to.
        tap("Close the settings of Bass")
        tomo.run(.1)
        assertEquals(com.emilioeh.tomo.Over.MIXER, tomo.model.ui.value.over)
        assertTrue(moves.state.value.recording)
        // Away from the sliders there is nothing to keep, and the red button is for notes again.
        tap("Close the mixer")
        tomo.run(.1)
        assertTrue(!moves.state.value.recording)
        compose.onNodeWithContentDescription("Record Bass").assertExists()
        assertEquals(before, groove.state.value.of(GroovePart.BASS).book, "no note came or went")
        // And the way back, in both places.
        tomo.model.openTrack(GroovePart.BASS)
        tomo.run(.1)
        tap("Forget the moves of these sliders")
        assertTrue(moves.state.value.moves.isEmpty())
        tap("Undo the last slider move")
        assertEquals(setOf("level.1"), moves.state.value.moves.keys)
        tap("Undo the last slider move")
        tomo.run(.1)
        assertTrue(moves.state.value.moves.isEmpty())
        assertTrue(!moves.state.value.canUndo)
    }

    @Test
    fun a_take_goes_on_into_the_mixer_and_the_red_button_ends_it_there() {
        val tomo = OnScreen(compose, OPEN).show()
        tomo.beatRuns()
        tomo.model.setMetronome(true)
        tomo.settle()
        tap("Record Drums")
        tomo.run(tomo.rig.barSeconds + .2)
        tap("Open the mixer")
        tomo.run(.1)
        compose.onNodeWithText("Recording Drums").assertIsDisplayed()
        tap("Stop recording Drums")
        tomo.run(.1)
        assertTrue(!tomo.model.groove.isRecording)
        assertTrue(!tomo.model.sound.moves.state.value.recording, "one tap only ends it")
        compose.onNodeWithContentDescription("Record slider moves").assertExists()
    }

    @Test
    @Config(qualifiers = COVER_SCREEN)
    fun a_slider_always_gets_back_to_nothing() {
        val tomo = OnScreen(compose, COVER).show()
        tomo.model.openTrack(GroovePart.DRUMS, TrackTab.EFFECTS)
        tomo.settle()
        fun now() = tomo.model.sound.state.value.trackFx(0, FxKnob.WARMTH)
        val slider = compose.onNodeWithContentDescription("Saturation on Drums")
        tomo.reach("Saturation on Drums")
        slider.performTouchInput { down(Offset(width - 4f, height * .7f)); up() }
        tomo.settle()
        assertEquals(1f, now())
        // From the middle of the bar, far behind its end.
        slider.performTouchInput { down(Offset(width * .5f, height * .7f)); repeat(12) { moveBy(Offset(-width * .04f, 0f)) }; up() }
        tomo.settle()
        assertEquals(0f, now())
        // From nothing, at the very edge.
        slider.performTouchInput { down(Offset(4f, height * .7f)); repeat(5) { moveBy(Offset(width * .1f, 0f)) }; up() }
        tomo.settle()
        assertTrue(now() in .4f..(.6f), "${now()}")
        slider.performTouchInput { down(Offset(8f, height * .7f)); up() }
        tomo.settle()
        assertEquals(0f, now())
    }

    @Test
    @Config(qualifiers = COVER_SCREEN)
    fun one_drum_alone_ends_when_he_goes_on() {
        val tomo = OnScreen(compose, COVER).show()
        fun alone() = tomo.model.groove.state.value.soloDrum?.second
        tomo.model.openTrack(GroovePart.DRUMS, TrackTab.SOUND)
        tomo.settle()
        tap("Only Kick")
        tomo.settle()
        tap("Hear only Kick")
        tomo.settle()
        assertEquals(DrumVoice.KICK, alone())
        tap("Only Snare")
        tomo.settle()
        assertNull(alone())
        tap("Hear only Snare")
        tomo.settle()
        assertEquals(DrumVoice.SNARE, alone())
        tap("Close the settings of Drums")
        repeat(3) { tomo.settle() }
        assertNull(alone())
    }

    @Test
    fun with_the_options_beside_the_pads_it_keeps_both() {
        val tomo = OnScreen(compose, OPEN).show()
        tomo.model.groove.openSteps(GroovePart.BASS)
        tomo.model.groove.tapSquare(0, 0.0, .25)
        tomo.beatRuns()
        tomo.model.openTrack(GroovePart.DRUMS)
        tomo.settle()
        tap("Record Drums")
        tomo.run(tomo.rig.barSeconds + .3)
        val slider = compose.onNodeWithContentDescription("Volume of Drums")
        slider.performTouchInput { down(center); repeat(5) { moveBy(Offset(-width * .05f, 0f)) } }
        tomo.run(.2)
        slider.performTouchInput { up() }
        compose.onNodeWithContentDescription("Kick").performTouchInput { down(center) }
        tomo.run(.2)
        compose.onNodeWithContentDescription("Kick").performTouchInput { up() }
        tomo.run(.1)
        tap("Stop recording Drums")
        tomo.run(.1)
        assertEquals(1, tomo.model.groove.state.value.of(GroovePart.DRUMS).count)
        assertEquals(setOf("level.0"), tomo.model.sound.moves.state.value.moves.keys)
        assertTrue(!tomo.model.sound.moves.state.value.recording, "both end together")
    }

    @Test
    fun an_empty_jam_has_no_moves_to_keep() {
        val tomo = OnScreen(compose, OPEN).show(lessMotion = true)
        tap("Open the mixer")
        tomo.settle()
        tap("Record slider moves")
        tomo.settle()
        assertTrue(!tomo.model.sound.moves.state.value.recording)
        assertNotNull(tomo.model.ui.value.message)
    }

    @Test
    @Config(qualifiers = COVER_SCREEN)
    fun folded_all_notes_of_a_melody_are_there_to_tap() {
        val tomo = openSteps(GroovePart.BASS, COVER)
        square("C", 1, 1).performTouchInput { click() }
        tomo.model.groove.pickLane(2)
        tomo.settle()
        square("E", 2, 1).performTouchInput { click() }
        tomo.settle()
        assertEquals(listOf(0.0, 1.0), tomo.beats(GroovePart.BASS))
        square("E", 1, 1).performTouchInput { click() } // the C is there, although E is picked
        tomo.settle()
        assertEquals(listOf(1.0), tomo.beats(GroovePart.BASS))
    }

    @Test
    fun a_take_is_played_on_the_pads() {
        val tomo = OnScreen(compose, OPEN).show()
        tomo.beatRuns()
        tomo.model.setMetronome(true)
        tomo.settle()
        tap("Record Drums")
        tomo.run(tomo.rig.barSeconds + .2)
        compose.onNodeWithText("Recording Drums").assertIsDisplayed()
        compose.onNodeWithContentDescription("Kick").performTouchInput { down(center) }
        tomo.run(.1)
        compose.onNodeWithContentDescription("Kick").performTouchInput { up() }
        tomo.run(.3)
        tap("Stop recording Drums")
        tomo.run(.1)
        assertEquals(1, tomo.model.groove.state.value.of(GroovePart.DRUMS).count)
        compose.onNodeWithContentDescription("Undo take").assertExists()
        // One tap opens how it sits on the beat, and each choice is heard at once.
        compose.onNodeWithContentDescription("Quantize Drums: Off. Change").performClick()
        tomo.settle()
        for ((to, word) in listOf(QuantizeTo.QUARTER to "1/4", QuantizeTo.SIXTEENTH to "1/16", QuantizeTo.OFF to "Off", QuantizeTo.AUTO to "Auto")) {
            compose.onNodeWithText(word).performClick()
            tomo.settle()
            assertEquals(to, tomo.model.groove.state.value.of(GroovePart.DRUMS).quantize?.to)
        }
        tap("Close the settings of Drums")
        tomo.settle()
        compose.onNodeWithContentDescription("Quantize Drums: Auto. Change").assertIsDisplayed()
    }

    /** Everything about how a track sits on the beat is in one place, on each screen. */
    @Test
    @Config(qualifiers = COVER_SCREEN)
    fun timing_has_quantize_first_and_the_rest_below() {
        val tomo = openSteps(GroovePart.BASS, COVER)
        square("C", 1, 2).performTouchInput { click() }
        tomo.model.openTrack(GroovePart.BASS, TrackTab.TIMING)
        tomo.settle()
        fun now() = tomo.model.groove.state.value.of(GroovePart.BASS)
        fun slide(name: String, to: Float) { compose.onNodeWithContentDescription(name).performSemanticsAction(SemanticsActions.SetProgress) { it(to) }; tomo.settle() }
        tap("Quantize Bass: Quarter notes")
        tap("Triplets, three notes where there are two")
        slide("Strength of Quantize on Bass", .5f)
        assertEquals(Quantize(QuantizeTo.QUARTER, triplets = true, strength = 50), now().quantize)
        assertEquals((.25 + 0) / 2, tomo.beats(GroovePart.BASS).single(), 1e-9)
        tomo.noWordIsCut("timing")
        tomo.everyButtonIsFine()
        for (below in listOf("Step size Triplets, 3 a beat", "Bass is 2 bars long")) compose.onNodeWithContentDescription(below).performScrollTo().performClick()
        assertEquals(listOf(3, 2), listOf(now().steps.squares, now().bars))
        compose.onNodeWithContentDescription("Quantize Bass: Off, as you played it").performScrollTo().performClick()
        assertEquals(.25, tomo.beats(GroovePart.BASS).single(), 1e-9)
    }

    @Test
    @Config(qualifiers = COVER_SCREEN)
    fun a_held_note_has_one_volume_slider() {
        val tomo = openSteps(GroovePart.DRUMS, COVER)
        square("Kick", 3, 1).performTouchInput { click() }
        tomo.settle()
        val at = tomo.model.groove.state.value.of(GroovePart.DRUMS).timing.notes.single().at
        tomo.model.groove.pick(at)
        tomo.settle()
        compose.onNodeWithText("this hit, on beat 3").assertIsDisplayed()
        tomo.noWordIsCut("a held note")
        tomo.everyButtonIsFine()
        fun loud() = tomo.model.groove.state.value.of(GroovePart.DRUMS).timing.notes.single().note.velocity
        compose.onNodeWithContentDescription("Volume of this note").performTouchInput { swipe(center, center + Offset(-width * .3f, 0f), 200) }
        tomo.settle()
        assertTrue(loud() in 50..75, "${loud()}")
        tap("Done with this note")
        tomo.settle()
        compose.onNodeWithContentDescription("Volume of this note").assertDoesNotExist()
        tap("Undo")
        assertEquals(100, loud(), "all of one slide is one step back")
    }

    @Test
    fun groove_draws_without_cut_text() = grooveFits(OPEN, "open")

    @Test
    @Config(qualifiers = COVER_SCREEN)
    fun groove_draws_without_cut_text_on_the_cover() = grooveFits(COVER, "cover")

    @Test
    @Config(qualifiers = COVER_SIDEWAYS)
    fun groove_draws_without_cut_text_sideways() = grooveFits(SIDEWAYS, "sideways")

    /** His phone: words 15 percent bigger, and Android's own bars over and under the page. */
    @Test
    @Config(qualifiers = COVER_SCREEN)
    fun groove_draws_without_cut_text_on_his_cover() = grooveFits(COVER, "his cover", 1.15f, HIS_BARS)

    /** As big as Android makes them. */
    @Test
    @Config(qualifiers = COVER_SCREEN)
    fun groove_draws_without_cut_text_on_the_cover_with_the_biggest_words() = grooveFits(COVER, "biggest words", 2f, HIS_BARS)

    private fun grooveFits(size: androidx.compose.ui.unit.DpSize, name: String, words: Float = 1f, bars: androidx.compose.foundation.layout.PaddingValues = androidx.compose.foundation.layout.PaddingValues(0.dp)) {
        val tomo = OnScreen(compose, size).show(words, bars, lessMotion = true)
        tomo.openArrange()
        tomo.settle()
        tomo.noWordIsCut("all four $name")
        tomo.everyButtonIsFine()
        for (part in GroovePart.entries.take(5)) {
            tomo.model.groove.openSteps(part)
            tomo.settle()
            tomo.noWordIsCut("$part steps $name")
            tomo.everyButtonIsFine()
            tomo.openPlay()
            tomo.settle()
            tomo.noWordIsCut("$part $name")
            tomo.everyButtonIsFine()
            for (tab in TrackTab.entries) {
                tomo.model.openTrack(part, tab)
                tomo.settle()
                tomo.noWordIsCut("$part options, $tab $name")
                tomo.everyButtonIsFine()
            }
            if (part == GroovePart.SAMPLES) continue
            // With one of his own there is more to read.
            tomo.model.groove.shape(part, if (part == GroovePart.DRUMS) "tone" else "bright", .9f)
            tomo.model.own.keep(part, "WWWW WWWWWWWWWWWWW")
            tomo.model.groove.shape(part, "length", .1f)
            for (tab in TrackTab.entries) {
                tomo.model.openTrack(part, tab)
                tomo.settle()
                tomo.noWordIsCut("$part with his own, $tab $name")
                tomo.everyButtonIsFine()
            }
            if (part == GroovePart.DRUMS) {
                tomo.model.openTrack(part, TrackTab.SOUND)
                tomo.model.kit.open(part)
                for (drum in DrumVoice.entries) {
                    tomo.model.kit.choose(drum)
                    tomo.settle()
                    tomo.noWordIsCut("kit, $drum $name")
                    tomo.everyButtonIsFine()
                }
                tomo.model.kit.pick(com.emilioeh.tomo.groove.DrumOf(com.emilioeh.tomo.audio.groove.PartSound.DRUM_AND_BASS_KIT, DrumVoice.CLAP))
                tomo.settle()
                tomo.noWordIsCut("his kit $name")
                tomo.everyButtonIsFine()
                tomo.model.kit.close()
            }
            for (sheet in listOf(com.emilioeh.tomo.Sheet.KEEP_SOUND, com.emilioeh.tomo.Sheet.RENAME_KEPT)) {
                tomo.model.open(sheet)
                tomo.settle()
                tomo.noWordIsCut("$part $sheet $name")
                tomo.everyButtonIsFine()
            }
            tomo.model.closeSheet()
            tomo.model.tell(null)
            tomo.openArrange()
        }
        tomo.model.openPage(Page.SAMPLE)
        tomo.settle()
        tomo.noWordIsCut("sound $name")
        tomo.everyButtonIsFine()
        // The widest names that a key has.
        tomo.model.play.setKey(com.emilioeh.tomo.play.Key(6, com.emilioeh.tomo.play.Scale.MAJOR))
        for (one in com.emilioeh.tomo.play.Scale.entries) {
            tomo.model.play.setKey(com.emilioeh.tomo.play.Key(6, one))
            tomo.model.openSong()
            tomo.settle()
            tomo.noWordIsCut("song, $one $name")
            tomo.everyButtonIsFine()
        }
        tomo.model.play.setKey(com.emilioeh.tomo.play.Key(6, com.emilioeh.tomo.play.Scale.MAJOR))
        tomo.model.openSong(chords = true)
        tomo.settle()
        tomo.noWordIsCut("chords, none $name")
        tomo.everyButtonIsFine()
        tomo.model.groove.setProgression(listOf(4, 5, 6, 7))
        tomo.settle()
        tomo.noWordIsCut("chords $name")
        tomo.everyButtonIsFine()
        for (one in com.emilioeh.tomo.play.feelingsOf(com.emilioeh.tomo.play.Scale.MAJOR).filter { it.name in setOf("Paper kite", "Quick feet") }) {
            tomo.model.groove.setFeeling(one.steps)
            tomo.settle()
            tomo.noWordIsCut("${one.name} $name")
            tomo.everyButtonIsFine()
        }
        tomo.model.open(com.emilioeh.tomo.Sheet.SETUP)
        tomo.settle()
        tomo.noWordIsCut("setup $name")
        tomo.everyButtonIsFine()
        tomo.model.openPage(Page.SONGS)
        tomo.settle()
        tomo.noWordIsCut("songs $name")
        tomo.everyButtonIsFine()
        tomo.model.openAdd()
        tomo.settle()
        tomo.noWordIsCut("add $name")
        tomo.everyButtonIsFine()
        tomo.model.addTrack(GroovePart.RHYTHM)
        tomo.model.addTrack(GroovePart.SAMPLES)
        tomo.model.addTrack(GroovePart.RHYTHM)
        tomo.settle()
        tomo.noWordIsCut("eight tracks $name")
        tomo.everyButtonIsFine()
        tomo.model.sound.moves.load(listOf(com.emilioeh.tomo.contracts.MoveDoc("filter", 1, List(32) { .2f }), com.emilioeh.tomo.contracts.MoveDoc("level.7", 1, List(32) { .5f })))
        tomo.model.sound.moves.record(true)
        tomo.settle()
        tomo.noWordIsCut("moves $name")
        tomo.everyButtonIsFine()
        tomo.model.showMixer(true)
        tomo.settle()
        tomo.noWordIsCut("mixer $name")
        tomo.everyButtonIsFine()
        tomo.model.showLive()
        tomo.settle()
        tomo.noWordIsCut("live $name")
        tomo.everyButtonIsFine(least = 8)
        tomo.model.showMixer(true)
        tomo.settle()
        if (size == OPEN) return
        compose.onNodeWithText("Effects").performClick()
        tomo.settle()
        tomo.noWordIsCut("effects $name")
        tomo.everyButtonIsFine()
    }

    @Test
    fun letters_ideas_and_who_plays_it() {
        val tomo = OnScreen(compose, OPEN, FirmwareId.MELODEE).show(lessMotion = true)
        tomo.model.openTrack(GroovePart.DRUMS)
        tomo.settle()
        tap("Track of Drums")
        tomo.settle()
        compose.onNodeWithContentDescription("The FM-1 plays Drums").performClick()
        tomo.settle()
        assertEquals(com.emilioeh.tomo.contracts.PartPlayer.FM1, tomo.model.groove.state.value.of(GroovePart.DRUMS).player)
        tap("Effects of Drums")
        tomo.settle()
        compose.onNodeWithText("The FM-1 makes this sound, so phone effects miss it.").assertIsDisplayed()
        tap("Sound of Drums")
        tomo.settle()
        compose.onNodeWithText("The FM-1 makes this sound, so Tomo can't shape it.").assertIsDisplayed()
        tap("Track of Drums")
        tomo.settle()

        // Unplugged, the phone plays it, and Tomo says so.
        tomo.link.unplug()
        tomo.settle()
        compose.onNodeWithText("The phone plays it until the FM-1 is plugged in.").assertIsDisplayed()

        tomo.openArrange()
        tomo.settle()
        tap("Part B, starts as a copy of Part A")
        tomo.settle()
        assertEquals(1, tomo.model.groove.state.value.letter)

        tap("Bass")
        tomo.settle()
        compose.onAllNodesWithText("Try an idea").onFirst().performClick()
        tomo.beatRuns()
        assertTrue(tomo.model.groove.state.value.of(GroovePart.BASS).hasNotes)
    }

    // ---- one jam on every page

    @Test
    fun the_part_picked_on_the_bar_is_the_one_on_every_page() {
        val tomo = OnScreen(compose, OPEN).show(lessMotion = true)
        compose.onNodeWithContentDescription("Kick").assertExists()
        tap("Bass")
        tomo.settle()
        compose.onNodeWithContentDescription("Kick").assertDoesNotExist()
        compose.onNodeWithContentDescription("C major, lowest note").assertExists()
        compose.onNodeWithContentDescription("String 12").assertExists()
        // A tap on the one he picked opens its options, and another closes them.
        tap("Bass, settings")
        tomo.settle()
        tap("Instrument: Round bass. Change it")
        tomo.settle()
        compose.onNodeWithContentDescription("Buzzy bass").performClick()
        compose.onNodeWithContentDescription("Warm bass").assertExists("the list stays, so that he can try the next one")
        tap("Instrument: Buzzy bass. Change it")
        tomo.settle()
        compose.onNodeWithContentDescription("Warm bass").assertDoesNotExist()
        tap("Track of Bass")
        tomo.settle()
        compose.onNodeWithContentDescription("The phone plays Bass").assertExists()
        assertEquals("Buzzy bass", tomo.model.groove.state.value.of(GroovePart.BASS).sound.title)
        tap("Bass, settings")
        tomo.settle()
        compose.onNodeWithContentDescription("Rename Bass").assertDoesNotExist()
        compose.onNodeWithText("Bass steps").assertIsDisplayed()
        tap("Rhythm")
        tomo.settle()
        compose.onNodeWithText("Rhythm steps").assertIsDisplayed()
        compose.onNodeWithContentDescription("String 16").assertExists()
    }

    @Test
    fun a_track_tapped_twice_opens_its_options_and_they_work() {
        for (size in listOf(OPEN)) {
            val tomo = OnScreen(compose, size).show(lessMotion = true)
            tap("Lead")
            tomo.settle()
            assertEquals(GroovePart.LEAD, tomo.model.groove.part)
            tap("Lead, settings")
            tomo.settle()
            assertEquals(com.emilioeh.tomo.Over.TRACK, tomo.model.ui.value.over)
            tap("Effects of Lead")
            tomo.settle()
            compose.onNodeWithContentDescription("Delay on Lead").slideBy(.45f)
            tomo.settle()
            val ui = tomo.model.sound.state.value
            assertTrue(ui.trackFx(3, com.emilioeh.tomo.audio.fx.FxKnob.ECHO) > .4f)
            assertEquals(0f, ui.trackFx(1, com.emilioeh.tomo.audio.fx.FxKnob.ECHO), "and only there")
            // Two taps put a slider back.
            repeat(2) { compose.onNodeWithContentDescription("Delay on Lead").performClick() }
            tomo.settle()
            assertEquals(0f, tomo.model.sound.state.value.trackFx(3, com.emilioeh.tomo.audio.fx.FxKnob.ECHO))
            tap("Close the settings of Lead")
            tomo.settle()
            assertNull(tomo.model.ui.value.over)
        }
    }

    @Test
    fun a_sound_is_shaped_kept_and_taken_back_with_a_finger() = shapeAndKeep(OPEN)

    @Test
    @Config(qualifiers = COVER_SCREEN)
    fun a_sound_is_shaped_kept_and_taken_back_on_the_cover() = shapeAndKeep(COVER)

    private fun shapeAndKeep(size: androidx.compose.ui.unit.DpSize) {
        val tomo = OnScreen(compose, size).show(lessMotion = true)
        tomo.beatRuns()
        val model = tomo.model
        fun bass() = model.groove.state.value.of(GroovePart.BASS)
        model.openTrack(GroovePart.BASS)
        tomo.settle()
        tap("Sound of Bass")
        tomo.settle()
        compose.onNodeWithContentDescription("Tone of Bass").slideBy(.3f)
        tomo.settle()
        assertTrue(bass().own!!.shape.getValue("bright") > .75f)
        compose.onNode(hasContentDescription("Tone of Bass") and hasStateDescription("80, dark to bright")).assertExists()
        // Close to the middle is the middle.
        compose.onNodeWithContentDescription("Decay of Bass").slideBy(.01f)
        tomo.settle()
        assertEquals(setOf("bright"), bass().own!!.shape.keys)
        tap("Effects of Bass")
        tomo.settle()
        tap("Fuzz distortion on Bass")
        tomo.settle()
        assertTrue(model.sound.state.value.trackFx(1, com.emilioeh.tomo.audio.fx.FxKnob.DIRT) > .3f, "one tap makes it dirty")
        tap("Sound of Bass")
        tomo.settle()
        tomo.reach("Save this sound, for any song")
        tap("Save this sound, for any song")
        tomo.settle()
        tap("Save it", true)
        tomo.settle()
        assertEquals("My round bass", bass().soundName)
        tap("Instrument: My round bass. Change it")
        tomo.settle()
        tap("Warm bass")
        tomo.settle()
        assertEquals(0f, model.sound.state.value.trackFx(1, com.emilioeh.tomo.audio.fx.FxKnob.DIRT))
        tap("Back to the sound from before")
        tomo.settle()
        assertEquals("My round bass", bass().soundName)
        assertTrue(model.sound.state.value.trackFx(1, com.emilioeh.tomo.audio.fx.FxKnob.DIRT) > .3f, "both came back")
        tap("Instrument: My round bass. Change it")
        tomo.settle()
        tap("Sound of Bass")
        tomo.settle()
        tomo.reach("Reset the sound to how it was made")
        tap("Reset the sound to how it was made")
        tomo.settle()
        assertNull(bass().own)
    }

    @Test
    @Config(qualifiers = COVER_SCREEN)
    fun a_tap_sets_a_slider_a_drag_moves_it_and_two_taps_reset_it() {
        val tomo = OnScreen(compose, COVER).show(lessMotion = true)
        fun volume() = tomo.rig.tape.loops[1].volume
        tomo.beatRuns()
        tomo.model.openTrack(GroovePart.BASS)
        tomo.settle()
        val before = volume()
        val slider = compose.onNodeWithContentDescription("Volume of Bass")
        // On the words over the bar it means nothing.
        slider.performTouchInput { click(androidx.compose.ui.geometry.Offset(width * .2f, 4f)) }
        tomo.run(.5)
        assertEquals(before, volume())
        slider.performTouchInput { click(androidx.compose.ui.geometry.Offset(width * .25f, height * .8f)) }
        tomo.run(.5)
        assertEquals(.25f, volume(), .03f)
        slider.slideBy(.3f)
        tomo.run(.5)
        assertEquals(.55f, volume(), .03f, "from where it was, and not from the finger")
        slider.performTouchInput { doubleClick(androidx.compose.ui.geometry.Offset(width * .1f, height * .8f)) }
        tomo.run(.5)
        assertEquals(before, volume())
    }

    /** Key, tempo and length, each right where it stands. */
    private fun setTheSong(size: androidx.compose.ui.unit.DpSize) {
        val tomo = OnScreen(compose, size).show()
        val model = tomo.model
        tap("Set up the song: C major, 96 beats a minute")
        tomo.settle()
        fun at(name: String, far: Float) { compose.onNodeWithContentDescription(name).performTouchInput { click(androidx.compose.ui.geometry.Offset(width * far, height / 2f)) }; tomo.settle() }
        at("Key", 7.5f / 12)
        assertEquals("G major", model.groove.state.value.key.name)
        tap("Key one half step up")
        tap("Major. Change to minor")
        tomo.settle()
        assertEquals(com.emilioeh.tomo.play.Key(8, com.emilioeh.tomo.play.Scale.MINOR), model.groove.state.value.key)
        at("Tempo", .5f)
        assertEquals(130, model.ui.value.bpm)
        compose.onNodeWithContentDescription("Tempo").slideBy(.25f)
        tomo.settle()
        assertEquals(165.0, model.ui.value.bpm.toDouble(), 4.0)
        at("Length", .9f)
        tomo.run(.2)
        assertEquals(16, tomo.rig.tape.loopBars)
        compose.onNodeWithContentDescription("Length").slideBy(-.5f)
        tomo.run(.2)
        assertEquals(4, tomo.rig.tape.loopBars)
        assertTrue(!model.ui.value.picksChords)
    }

    @Test fun the_song_is_set_right_on_its_tiles() = setTheSong(OPEN)
    @Test @Config(qualifiers = COVER_SCREEN) fun the_song_is_set_right_on_its_tiles_folded() = setTheSong(COVER)

    /** What stands under the sheet stays where it was, and the same tap closes it again. */
    @Test
    @Config(qualifiers = COVER_SCREEN)
    fun the_settings_stand_on_the_track_that_he_tapped() {
        val tomo = OnScreen(compose, COVER).show(lessMotion = true)
        fun top(what: String) = compose.onNodeWithContentDescription(what).fetchSemanticsNode().boundsInRoot
        val (row, line) = top("Drums, settings") to top("4 bars long")
        tap("Drums, settings")
        tomo.settle()
        assertEquals(row to line, top("Drums, settings") to top("4 bars long"))
        assertTrue(top("Mix of Drums").bottom < row.top)
        tap("Bass")
        tomo.settle()
        compose.onNodeWithContentDescription("Mix of Bass").assertIsDisplayed()
        tap("Bass, settings")
        tomo.settle()
        assertNull(tomo.model.ui.value.over)
    }

    @Test
    fun a_kit_is_put_together_with_a_finger() = makeAKit(OPEN)

    @Test
    @Config(qualifiers = COVER_SCREEN)
    fun a_kit_is_put_together_on_the_cover() = makeAKit(COVER)

    private fun makeAKit(size: androidx.compose.ui.unit.DpSize) {
        val tomo = OnScreen(compose, size).show(lessMotion = true)
        tomo.beatRuns()
        val model = tomo.model
        fun drums() = model.groove.state.value.of(GroovePart.DRUMS)
        fun press(what: String) { tap(what); tomo.settle() }
        model.openTrack(GroovePart.DRUMS)
        tomo.settle()
        press("Instrument: ${drums().sound.title}. Change it")
        press("Make your own kit from ${drums().sound.title}")
        press("Kick from Acoustic")
        press("Change Hi-hat")
        press("Hi-hat from Lo-fi")
        assertEquals(listOf("ACOUSTIC_KIT", "LO_FI_KIT"), drums().own!!.pads.map { it.kit })
        press("Save my kit, for any song")
        compose.onNodeWithText("Save this kit").assertIsDisplayed()
        tap("Save it", true)
        tomo.settle()
        assertEquals("My kit", drums().soundName)
        press("Back to all kits")
        compose.onNodeWithContentDescription("My kit, your own").assertExists()
        press("Change the drums of My kit")
        press("All drums from ${drums().sound.title} again")
        assertNull(drums().own)
        press("Back to all kits")
        press("Back to the sound from before")
        assertEquals("My kit", drums().soundName)
        // Another track's options, and it is closed.
        press("Change the drums of My kit")
        model.openTrack(GroovePart.BASS)
        tomo.settle()
        compose.onNodeWithContentDescription("Back to all kits").assertDoesNotExist()
    }

    @Test
    fun strings_play_the_chord_or_a_melody_on_every_part() {
        val tomo = OnScreen(compose, OPEN).show(lessMotion = true)
        for (part in GroovePart.entries.slice(1..3)) {
            tomo.model.groove.choose(part)
            tomo.settle()
            compose.onNodeWithContentDescription("String 1").assertExists()
            compose.onNodeWithText("Notes").performClick()
            tomo.settle()
            compose.onNodeWithContentDescription("String 2, D").assertExists()
            compose.onNodeWithText("Chords").performClick()
            tomo.settle()
        }
    }

    @Test
    fun a_take_goes_on_over_a_change_of_page_and_ends_with_another_part() {
        val tomo = OnScreen(compose, OPEN).show()
        tomo.beatRuns()
        tomo.model.setMetronome(true)
        tomo.settle()
        tap("Record Drums")
        tomo.run(tomo.rig.barSeconds + .2)
        for (page in listOf("Sample", "FM-1", "Songs", "Play")) {
            tap(page)
            tomo.run(.1)
            assertTrue(tomo.model.groove.state.value.recording, page)
            compose.onNodeWithText("Recording Drums").assertIsDisplayed()
        }
        compose.onNodeWithContentDescription("Kick").performTouchInput { down(center) }
        tomo.run(.1)
        compose.onNodeWithContentDescription("Kick").performTouchInput { up() }
        tap("Lead")
        tomo.run(.1)
        assertTrue(!tomo.model.groove.state.value.recording)
        assertEquals(1, tomo.model.groove.state.value.of(GroovePart.DRUMS).count, "and what he played is kept")
        assertTrue(tomo.rig.tape.playing)
    }

    /** Four kicks, half a second apart, with nothing to count him in. */
    private fun OnScreen.firstTake() {
        beatRuns()
        settle()
        tap("Record Drums")
        run(1.0)
        compose.onNodeWithText("Play when you're ready").assertIsDisplayed()
        repeat(4) {
            compose.onNodeWithContentDescription("Kick").performTouchInput { down(center) }
            run(.1)
            compose.onNodeWithContentDescription("Kick").performTouchInput { up() }
            compose.onNodeWithText("Recording Drums").assertIsDisplayed()
            run(.42)
        }
        tap("Stop recording Drums")
        run(.1)
    }

    @Test
    fun in_an_empty_jam_his_first_take_leads() {
        val tomo = OnScreen(compose, OPEN).show()
        tomo.firstTake()
        assertEquals(4, tomo.model.groove.state.value.of(GroovePart.DRUMS).count)
        assertTrue(tomo.rig.tape.playing)
        assertEquals(120.0, tomo.model.ui.value.tempo, 9.0)
        compose.onNodeWithContentDescription("Quantize Drums: Off. Change").assertIsDisplayed()
    }

    @Test
    fun what_he_reads_while_it_waits_is_never_cut() {
        val tomo = OnScreen(compose, OPEN).show(lessMotion = true)
        tomo.rig.recordSound()
        tomo.model.sound.setKeys(true)
        for ((where, size) in listOf("open" to OPEN, "cover" to COVER, "sideways" to SIDEWAYS)) {
            tomo.size = size
            tomo.model.groove.record(tomo.phone.nanos)
            for (page in Page.entries - Page.FM1) {
                tomo.model.openPage(page)
                tomo.settle()
                tomo.noWordIsCut("$where, $page")
                compose.onNodeWithText("Play when you're ready").assertExists()
            }
            tomo.model.groove.record(tomo.phone.nanos)
            tomo.model.sound.record(com.emilioeh.tomo.fxsample.SoundFrom.MIC)
            tomo.settle()
            compose.onNodeWithText("Start now").assertIsDisplayed()
            tomo.model.sound.throwAway()
        }
    }

    @Test
    fun the_music_is_dragged_like_tape() {
        val tomo = OnScreen(compose, OPEN).show()
        tomo.firstTake()
        tomo.run(.5)
        val strip = "2 bars long"
        val at = compose.onNodeWithContentDescription(strip)
        at.performTouchInput { down(center) }
        tomo.run(.1)
        assertTrue(tomo.rig.tape.pulled, strip)
        at.performTouchInput { moveBy(androidx.compose.ui.geometry.Offset(-width * .4f, 0f)) }
        tomo.run(.8)
        assertTrue(tomo.rig.tape.beatsBehind > 1.5, strip + tomo.rig.tape.beatsBehind)
        at.performTouchInput { up() }
        tomo.run(1.0)
        assertTrue(!tomo.rig.tape.pulled && tomo.rig.tape.playing)
        assertEquals(0.0, tomo.rig.tape.beatsBehind, .001)
        // While he records, the tape is not his to drag.
        tap("Record Drums")
        tomo.run(.1)
        at.performTouchInput { down(center) }
        tomo.run(.1)
        assertTrue(!tomo.rig.tape.pulled)
        at.performTouchInput { up() }
    }

    @Test
    fun the_mixer_opens_anywhere_and_the_bar_stays() {
        val tomo = OnScreen(compose, OPEN).show(lessMotion = true)
        tomo.model.groove.openSteps(GroovePart.BASS)
        tomo.model.groove.tapSquare(0, 0.0, .25)
        for (page in Page.entries) {
            tomo.model.openPage(page)
            tap("Open the mixer")
            tomo.settle()
            compose.onNodeWithContentDescription("Bass volume").assertIsDisplayed()
            compose.onNodeWithContentDescription("Play the song").assertIsDisplayed()
            tap("Close the mixer")
            tomo.settle()
            compose.onNodeWithContentDescription("Bass volume").assertDoesNotExist()
        }
        tap("Open the mixer")
        tomo.settle()
        tap("Mute Bass")
        tap("Solo Lead")
        tomo.run(.1)
        assertTrue(tomo.rig.tape.loops[1].muted)
        assertEquals(3, tomo.rig.tape.only)
        tap("Solo Lead")
        tomo.run(.1)
        assertEquals(-1, tomo.rig.tape.only)
        compose.onNodeWithContentDescription("Master volume", ignoreCase = true).performTouchInput { click(center.copy(y = height * .9f)) }
        tomo.settle()
        assertTrue(tomo.model.ui.value.levels.whole < .3f, "${tomo.model.ui.value.levels}")
    }

    @Test
    fun an_empty_jam_has_nothing_to_play() {
        val tomo = OnScreen(compose, OPEN).show(lessMotion = true)
        tap("Play the song")
        tomo.run(.1)
        assertTrue(!tomo.rig.tape.playing)
        tomo.openArrange()
        tomo.settle()
        tap("Lead")
        tomo.settle()
        assertEquals(Page.ARRANGE, tomo.model.ui.value.page, "its squares are right there")
        assertEquals(GroovePart.LEAD, tomo.model.groove.part)
        compose.onNodeWithText("Record Lead").assertDoesNotExist()
        compose.onNodeWithContentDescription("Record Lead").assertExists()
    }

    @Test
    fun a_new_tempo_with_loops_asks_first() {
        val tomo = OnScreen(compose, OPEN).show()
        tomo.beatRuns()
        tomo.rig.recordLoop(0)
        tap("Set up the song: C major, 96 beats a minute")
        tomo.settle()
        tap("Faster")
        tomo.settle()
        assertEquals(96, tomo.model.ui.value.bpm)
        assertEquals(97, tomo.model.ui.value.askedBpm)
        tap("Faster")
        tomo.settle()
        assertEquals(98, tomo.model.ui.value.askedBpm)
        tomo.picture("tempo-asks-open")
        tap("Go to 98", true)
        tomo.settle()
        assertEquals(98, tomo.model.ui.value.bpm)
        tap("Slower")
        tomo.settle()
        assertEquals(97, tomo.model.ui.value.bpm, "once is enough")
    }

    @Test
    fun a_mix_is_made_and_sent() {
        val exporter = object : WavExporter {
            override suspend fun export(words: com.emilioeh.tomo.contracts.FileWords, mix: PcmSource, file: com.emilioeh.tomo.contracts.SoundFile) = Result.success(ExportedWav("content://7", words.title))
        }
        val tomo = OnScreen(compose, OPEN, exporter = exporter).show()
        tomo.beatRuns()
        tomo.rig.recordLoop(0)
        tomo.openArrange()
        tomo.settle()
        tap("Songs")
        tomo.settle()
        tap("Make the mix")
        repeat(5) { tomo.settle() }
        val share = compose.onNodeWithContentDescription("Share ", substring = true).fetchSemanticsNode().config[androidx.compose.ui.semantics.SemanticsProperties.ContentDescription].single()
        tomo.reach(share)
        tap(share)
        repeat(20) { if (tomo.sent == null) tomo.settle() } // it is written first
        assertEquals("content://7", assertNotNull(tomo.sent).contentUri)
    }

    private fun catalog(size: androidx.compose.ui.unit.DpSize, name: String, fontScale: Float = 1f) {
        val tomo = OnScreen(compose, size).show(fontScale)
        fun hit(square: Int) = tomo.model.groove.run { openSteps(GroovePart.DRUMS); tapSquare(0, square * .25, .25); close() }
        fun look(what: String) { tomo.settle(); tomo.noWordIsCut("$what $name", unlessName = LONG_SONG); tomo.everyButtonIsFine(); tomo.picture("catalog-$what-$name") }
        tomo.model.openPage(Page.SONGS)
        look("empty")
        val how = { compose.onAllNodesWithText("keeps your song here in Tomo", substring = true).fetchSemanticsNodes().size }
        assertEquals(1, how())
        hit(0)
        tomo.model.jams.save(LONG_SONG)
        tomo.settle()
        assertEquals(0, how(), "it is there, so nothing tells him how to get it there")
        tomo.model.startSong()
        hit(1)
        tomo.model.jams.save("Kettle")
        tomo.model.jams.mix(1)
        tomo.model.showSong(null)
        look("list")
        // Folded, a song has the page to itself.
        tap("This song: Kettle")
        look("this")
        compose.onNodeWithContentDescription("Name of this song").performTextReplacement("Kite")
        compose.onNodeWithContentDescription("Artist of this song").performClick() // on to the next one, so the first is kept
        tomo.settle()
        assertEquals("Kite", tomo.model.jams.state.value.open?.name)
        compose.onNodeWithContentDescription("Artist of this song").performTextReplacement("Mo")
        if (size == COVER) tap("Back to all songs") else tap("Look at $LONG_SONG")
        tomo.settle()
        assertEquals("Mo", tomo.model.ui.value.artist, "leaving it keeps it, too, and it is his name from now on")
        assertNull(tomo.model.jams.state.value.about.artist)
        if (size == COVER) tap("Look at $LONG_SONG")
        tomo.settle()
        assertEquals("Mo", compose.onNodeWithContentDescription("Artist of this song").fetchSemanticsNode().config[androidx.compose.ui.semantics.SemanticsProperties.EditableText].text, "on every song")
        look("other")
        tap("Open $LONG_SONG and keep jamming")
        tomo.settle()
        assertEquals(Page.PLAY to LONG_SONG, tomo.model.ui.value.page to tomo.model.jams.state.value.open?.name)
        tomo.model.openPage(Page.SONGS)
        tomo.settle()
        tap("All recordings")
        look("recordings")
    }

    @Test @Config(qualifiers = COVER_SCREEN) fun his_catalog_folded() = catalog(COVER, "cover")
    @Test @Config(qualifiers = COVER_SCREEN) fun his_catalog_folded_with_large_text() = catalog(COVER, "cover-large", 1.5f)
    @Test @Config(qualifiers = COVER_SIDEWAYS) fun his_catalog_sideways() = catalog(SIDEWAYS, "sideways")
    @Test fun his_catalog_open() = catalog(OPEN, "open")

    // ---- the FM-1

    private fun everyFirmware(size: androidx.compose.ui.unit.DpSize, name: String) {
        val tomo = OnScreen(compose, size).show(lessMotion = true)
        tomo.model.openPage(Page.FM1)
        for (id in FirmwareId.entries) {
            tomo.link.plugIn(Profiles.of(id))
            compose.waitForIdle()
            tomo.noWordIsCut("${id.name} $name")
            tomo.picture("fm1-${id.name.lowercase()}-$name")
        }
    }

    @Test
    fun every_firmware_draws_without_cut_text() = everyFirmware(OPEN, "open")

    @Test
    @Config(qualifiers = COVER_SCREEN)
    fun every_firmware_draws_without_cut_text_on_the_cover() = everyFirmware(COVER, "cover")

    @Test
    fun fomni_knobs_only_show_and_its_volume_warns() {
        val tomo = OnScreen(compose, OPEN, FirmwareId.FOMNI).show(lessMotion = true)
        tomo.model.openPage(Page.FM1)
        compose.waitForIdle()
        compose.onNodeWithText("Turn them on the FM-1", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Volume also turns down what Tomo records").assertIsDisplayed()
        compose.onNodeWithContentDescription("Shimmer, Knob 1 on the FM-1").performTouchInput { swipeUp() }
        assertTrue(tomo.link.performed.none { it is PlayGesture.Knob })
    }

    @Test
    fun a_live_knob_turns_the_fm1() {
        val tomo = OnScreen(compose, OPEN, FirmwareId.MELODEE).show(lessMotion = true)
        tomo.model.openPage(Page.FM1)
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Filter Cutoff, Knob 1 on the FM-1").performTouchInput { swipeUp() }
        assertTrue(tomo.link.performed.any { it is PlayGesture.Knob && it.knobId == "cutoff" })
    }

    @Test
    fun readout_follows_the_link() {
        val tomo = OnScreen(compose, OPEN, FirmwareId.FOMNI).show(lessMotion = true)
        tomo.model.openPage(Page.FM1)
        compose.waitForIdle()
        compose.onNodeWithContentDescription("No chord now").assertExists()
        tomo.link.show(Fm1Readout(chord = "Am", text = "Rhythm\nBossa", lastIn = "A3 C4 E4"))
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Chord Am").assertExists()
        compose.onNodeWithText("Same as on your FM-1").assertIsDisplayed()
    }

    @Test
    fun no_fm1_explains_how_to_plug_in() {
        val tomo = OnScreen(compose, OPEN).show(lessMotion = true)
        tomo.model.openPage(Page.FM1)
        compose.waitForIdle()
        compose.onNodeWithText("Plug in your FM-1").assertIsDisplayed()
        compose.onNodeWithText("Play without it").performClick()
        assertEquals(Page.PLAY, tomo.model.ui.value.page)
    }

    // ---- Sound

    @Test
    fun record_trim_play_in_three_taps() {
        val tomo = OnScreen(compose, OPEN).show()
        tomo.model.openPage(Page.SAMPLE)
        tomo.beatRuns()
        tomo.settle()
        tap("Record from the mic")
        tomo.settle()
        tomo.audio.value.let { assertTrue(it.running) }
        compose.onNodeWithText("Waiting for the first sound").assertIsDisplayed()
        tomo.rig.audio.hear(1.0)
        tomo.run(.1)
        compose.onNodeWithText("Recording from the mic").assertIsDisplayed()
        tomo.picture("catching-open")
        compose.onNodeWithText("Keep it").performClick()
        tomo.settle()
        assertNotNull(tomo.model.sound.state.value.sounds[0])
        compose.onNodeWithContentDescription("Mic 1").performTouchInput { down(center) }
        tomo.run(.05)
        assertTrue(tomo.phone.now.soundsPlaying != 0)
        compose.onNodeWithContentDescription("Mic 1").performTouchInput { up() }
    }

    @Test
    fun throwing_a_recording_away_keeps_nothing() {
        val tomo = OnScreen(compose, OPEN).show()
        tomo.model.openPage(Page.SAMPLE)
        tomo.beatRuns()
        tomo.settle()
        tap("Record from the mic")
        tomo.settle()
        compose.onNodeWithText("Never mind").assertIsDisplayed()
        tomo.rig.audio.hear(1.0)
        tomo.run(.1)
        compose.onNodeWithText("Throw away").performClick()
        tomo.settle()
        assertNull(tomo.model.sound.state.value.sounds[0])
        assertNull(tomo.model.sound.state.value.catching)
    }

    @Test
    fun a_sound_says_its_note_and_the_keys_go_by_it() {
        val tomo = OnScreen(compose, OPEN).show(lessMotion = true)
        tomo.rig.recordSound() // an A
        tomo.model.openPage(Page.SAMPLE)
        tomo.model.sound.setKeys(true)
        tomo.settle()
        tap("Pitch: as recorded. Change it")
        tomo.settle()
        compose.onNodeWithText("In tune: A").assertIsDisplayed()
        assertEquals(300, tomo.model.sound.state.value.sounds[0]!!.edits.tuneCents)
        tap("Keys in tune. This sound is A")
        tomo.settle()
        assertEquals(0, tomo.model.sound.state.value.sounds[0]!!.edits.tuneCents)
    }

    @Test
    fun a_sound_goes_up_and_back_and_gets_a_copy_and_a_name() {
        for (size in listOf(OPEN, COVER, SIDEWAYS)) moveAndCopy(size)
    }

    private var shown: OnScreen? = null

    /** The same few taps on each screen. */
    private fun moveAndCopy(size: androidx.compose.ui.unit.DpSize) {
        val tomo = shown ?: OnScreen(compose, size).show(lessMotion = true).also { shown = it }
        tomo.size = size
        val sound = tomo.model.sound
        if (sound.state.value.sounds[0] == null) tomo.rig.recordSound()
        sound.choose(0)
        tomo.model.openPage(Page.SAMPLE)
        tomo.settle()
        // Sideways the page is longer than the screen.
        fun reach(what: String, seen: Boolean = false) = (if (seen) compose.onNodeWithText(what) else compose.onNodeWithContentDescription(what)).run { if (size == COVER) this else performScrollTo() }.performClick()
        fun edits() = sound.state.value.sound!!.edits
        reach("Pitch: as recorded. Change it")
        tomo.settle()
        reach("A half step higher")
        tomo.settle()
        reach("A half step higher")
        reach("A tenth of a half step lower")
        tomo.settle()
        assertEquals(190, edits().pitchCents)
        tomo.everyButtonIsFine()
        tomo.noWordIsCut("pitch on $size")
        reach("Keep its length")
        assertTrue(edits().keepsLength)
        tomo.settle()
        tomo.noWordIsCut("keeps its length on $size")
        reach("Keep its length")
        // Two taps on the slider put it back.
        compose.onNodeWithContentDescription("Pitch in half steps").performTouchInput { doubleClick(centerLeft + Offset(width * .2f, 0f)) }
        assertEquals(0, edits().pitchCents)
        tomo.settle()
        reach("Done", seen = true)
        tomo.settle()
        val name = sound.state.value.sound!!.name
        val before = sound.state.value.sounds.count { it != null }
        reach("Put a copy of $name on an empty pad")
        tomo.settle()
        assertEquals(before + 1, sound.state.value.sounds.count { it != null })
        assertEquals(before, sound.state.value.chosen)
        tomo.everyButtonIsFine()
        tomo.noWordIsCut("a copy on $size")
        reach("${sound.state.value.sound!!.run { "${this.name}, " + "%.1f".format(edits.heardSeconds) }} seconds. Rename")
        tomo.settle()
        compose.onNodeWithContentDescription("Name of the sound").performTextReplacement("Whale $before")
        tap("Save", seen = true)
        tomo.settle()
        assertEquals("Whale $before", sound.state.value.sound!!.name)
    }

    @Test
    fun a_track_gets_his_name_and_a_copy() {
        val tomo = OnScreen(compose, OPEN).show(lessMotion = true)
        val groove = tomo.model.groove
        tomo.openArrange()
        for ((size, part) in listOf(OPEN to GroovePart.BASS, COVER to GroovePart.LEAD, SIDEWAYS to GroovePart.RHYTHM)) {
            tomo.size = size
            tomo.model.openTrack(part, TrackTab.TRACK)
            tomo.settle()
            tap("Rename ${part.word}")
            tomo.settle()
            compose.onNodeWithContentDescription("Name of the track").performTextReplacement("My long ${part.word} name")
            tomo.everyButtonIsFine()
            tap("Save", seen = true)
            tomo.settle()
            val name = groove.state.value.name(part)
            assertEquals("My long ${part.word} name".take(18), name)
            tomo.noWordIsCut("a track's name on $size", unlessName = name)
            tap("Make a copy of $name")
            tomo.settle()
            assertEquals(part, groove.state.value.kind(groove.part))
            assertTrue(groove.part > GroovePart.SAMPLES && groove.state.value.name(groove.part).endsWith(" 2"))
            tomo.everyButtonIsFine()
            tomo.model.closeOver()
        }
        assertEquals(8, groove.state.value.tracks.size)
        // Every page and both ways to hold it, with eight names.
        for (size in listOf(OPEN, COVER, SIDEWAYS)) for (page in Page.entries) {
            tomo.size = size
            tomo.model.openPage(page)
            tomo.settle()
            tomo.everyButtonIsFine()
        }
        tomo.size = OPEN
        tomo.model.openTrack(GroovePart.BASS, TrackTab.TRACK)
        tomo.settle()
        tap("Rename My long Bass name")
        tomo.settle()
        tap("Back to Bass", seen = true)
        assertEquals("Bass", groove.state.value.name(GroovePart.BASS))
    }

    @Test
    fun fomni_says_strum_and_the_others_say_keys() {
        val tomo = OnScreen(compose, OPEN, FirmwareId.FOMNI).show(lessMotion = true)
        tomo.rig.recordSound()
        tomo.model.openPage(Page.SAMPLE)
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Strum it on the FM-1").assertExists()
        tomo.link.plugIn(Profiles.of(FirmwareId.MELODEE))
        compose.waitForIdle()
        tap("Play it on the FM-1's keys")
        assertTrue(tomo.model.ui.value.keysPlaySounds)
        compose.onNodeWithContentDescription("The FM-1's keys play your sound. Stop that").performClick()
        assertTrue(!tomo.model.ui.value.keysPlaySounds)
    }

    // ---- Kid Lock

    @Test
    fun kid_lock_hides_everything_that_changes_something() {
        val tomo = OnScreen(compose, OPEN, FirmwareId.MELODEE).show()
        tomo.beatRuns()
        tomo.rig.recordLoop(0)
        for (page in Page.entries) {
            tomo.model.openPage(page)
            tomo.model.lock()
            tomo.settle()
            for (word in Page.entries.map { it.word } + listOf("Drums", "Drums, settings", "Record Drums", "Open the mixer", "Pause the song", "Hide the tracks", "Record it live", "Length: 4 bars. Change", "Record from the mic", "Kid Lock", "FM-1 details")) {
                assertEquals(0, compose.onAllNodes(hasContentDescription(word) and hasClickAction()).fetchSemanticsNodes().size, word)
            }
            tomo.model.unlock()
            tomo.settle()
        }
        assertEquals(LoopState.PLAYING, tomo.rig.tape.loops[0].state)
    }
}

private const val LONG_SONG = "Seven cranes over the river, very late at night"
