package com.emilioeh.tomo.fxsample

import com.emilioeh.tomo.Rig
import com.emilioeh.tomo.audio.fx.FxKnob
import com.emilioeh.tomo.audio.fx.Move
import com.emilioeh.tomo.audio.fx.levelOf
import com.emilioeh.tomo.contracts.GroovePart
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest

private val BRIGHT = FxKnob.FILTER.id

/** Recording what he does with a slider. */
@OptIn(ExperimentalCoroutinesApi::class)
class MovesModelTest {
    private class All(val scope: TestScope) {
        val rig = Rig(scope.backgroundScope, UnconfinedTestDispatcher(scope.testScheduler))
        val model = rig.model
        val moves = model.sound.moves
        val ui get() = moves.state.value
        val bright get() = model.sound.state.value.fx.getValue(FxKnob.FILTER)
        fun later() = scope.testScheduler.advanceTimeBy(5_000)
        fun until(goal: Double) { while ((model.groove.heardBeat() ?: -9.0) < goal) { rig.phone.run(.02); model.look() } }
        fun slide(to: Float) { moves.touch(BRIGHT, to, bright) { model.sound.setFx(FxKnob.FILTER, it) }; model.sound.setFx(FxKnob.FILTER, to) }

        init {
            model.groove.openSteps(GroovePart.DRUMS)
            model.groove.tapSquare(0, 0.0, .25)
        }
    }

    private fun test(body: suspend All.() -> Unit) = runTest(UnconfinedTestDispatcher()) { All(this).body() }

    @Test
    fun what_a_finger_does_comes_back_in_the_next_round() = test {
        moves.record(true)
        until(1.0)
        slide(.5f)
        until(2.0)
        slide(.1f)
        until(3.0) // the finger rests
        moves.letGo(BRIGHT)
        assertEquals(.5f, bright, "the slider itself is back where it was")
        val move = assertNotNull(ui.moves[BRIGHT])
        assertEquals(rig.phone.now.tape.loopBars, move.bars)
        assertEquals(Move.STILL, move.at(.5))
        assertTrue(abs(move.at(2.7) - .1f) < .01f)
        assertEquals(Move.STILL, move.at(3.6))
        val round = move.bars * 4.0
        until(round + 2.5)
        assertTrue(abs(assertNotNull(moves.now(BRIGHT)) - .1f) < .01f, "and it does it again")
        until(round + 3.6)
        assertNull(moves.now(BRIGHT))
    }

    @Test
    fun a_finger_wins_until_it_lets_go() = test {
        moves.record(true)
        until(1.0); slide(.2f); until(6.0); moves.letGo(BRIGHT)
        moves.record(false)
        val move = assertNotNull(ui.moves[BRIGHT])
        slide(.9f)
        assertNull(moves.now(BRIGHT), "his finger has it")
        moves.letGo(BRIGHT)
        assertEquals(.9f, bright, "that is where it stands between the moves now")
        assertTrue(ui.moves[BRIGHT] === move, "nothing is recorded while he does not record")
        moves.forget(listOf(BRIGHT))
        assertTrue(ui.moves.isEmpty())
    }

    @Test
    fun a_second_pass_changes_only_what_it_touches() = test {
        moves.record(true)
        until(1.0); slide(.2f); until(2.0); moves.letGo(BRIGHT)
        until(4.0); slide(.8f); until(5.0); moves.letGo(BRIGHT)
        val move = assertNotNull(ui.moves[BRIGHT])
        assertTrue(abs(move.at(1.5) - .2f) < .01f)
        assertTrue(abs(move.at(4.5) - .8f) < .01f)
        assertEquals(Move.STILL, move.at(3.0))
    }

    @Test
    fun it_ends_with_the_jam_and_is_saved_with_it() = test {
        moves.record(true)
        until(1.0); slide(.2f); until(2.0); moves.letGo(BRIGHT)
        val level = levelOf(GroovePart.BASS.ordinal)
        moves.touch(level, .4f, .8f) { model.setPartVolume(GroovePart.BASS, it) }
        until(3.0)
        model.tape.pause()
        repeat(20) { rig.phone.run(.02); model.look() }
        assertTrue(!ui.recording, "the jam stopped, and so did this")
        assertEquals(setOf(BRIGHT, level), ui.moves.keys, "what he was doing is kept")
        model.jams.save("Moves")
        later()
        val id = model.jams.state.value.saved.single().id
        model.jams.startNew()
        later()
        assertTrue(ui.moves.isEmpty())
        model.jams.open(id)
        later()
        assertEquals(setOf(BRIGHT, level), ui.moves.keys)
        assertTrue(abs(ui.moves.getValue(BRIGHT).at(1.5) - .2f) < .01f)
        assertEquals(Move.STILL, ui.moves.getValue(BRIGHT).at(3.0))
    }

    @Test
    fun an_empty_jam_still_waits_for_his_first_take() = test {
        model.jams.startNew()
        later()
        moves.record(true)
        repeat(5) { rig.phone.run(.02); model.look() }
        assertTrue(!rig.phone.now.tape.playing && ui.recording, "nothing plays yet, and it waits")
        slide(.3f)
        moves.letGo(BRIGHT)
        assertEquals(.3f, bright, "so far it is a plain slider")
        assertTrue(ui.moves.isEmpty())
    }

    @Test
    fun a_track_taken_out_takes_its_moves_along() = test {
        model.addTrack(GroovePart.LEAD)
        moves.record(true)
        until(1.0)
        moves.touch(levelOf(5), .3f, .8f) {}
        until(2.0)
        moves.letGo(levelOf(5))
        assertEquals(1, ui.moves.size)
        model.removeTrack(GroovePart.SIXTH)
        assertTrue(ui.moves.isEmpty())
    }

    @Test
    fun undo_takes_back_one_move_at_a_time() = test {
        moves.record(true)
        until(1.0); slide(.2f); until(2.0); moves.letGo(BRIGHT)
        val first = assertNotNull(ui.moves[BRIGHT])
        until(4.0); slide(.8f); until(5.0); moves.letGo(BRIGHT)
        moves.undo()
        assertTrue(ui.moves[BRIGHT] === first, "the one before is back")
        until(rig.phone.now.tape.loopBars * 4 + 1.5)
        assertTrue(abs(assertNotNull(moves.now(BRIGHT)) - .2f) < .01f, "and it can be heard")
        moves.forget(listOf(BRIGHT))
        moves.undo()
        assertTrue(ui.moves[BRIGHT] === first, "forgetting can be taken back too")
        moves.undo()
        assertTrue(ui.moves.isEmpty() && !ui.canUndo)
        moves.undo()
    }
}
