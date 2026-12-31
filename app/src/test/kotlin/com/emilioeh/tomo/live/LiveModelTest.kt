package com.emilioeh.tomo.live

import com.emilioeh.tomo.Over
import com.emilioeh.tomo.Rig
import com.emilioeh.tomo.Tries
import com.emilioeh.tomo.audio.tape.EVERYTHING
import com.emilioeh.tomo.contracts.GroovePart
import com.emilioeh.tomo.contracts.GroovePart.BASS
import com.emilioeh.tomo.contracts.GroovePart.DRUMS
import com.emilioeh.tomo.contracts.GroovePart.LEAD
import com.emilioeh.tomo.contracts.GroovePart.RHYTHM
import com.emilioeh.tomo.ui.Page
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers

/** What his fingers do to the shapes is what the mixer shows, and Tomo's turn leaves no trace. */
class LiveModelTest {
    private val rig = Rig(CoroutineScope(Dispatchers.Unconfined), Dispatchers.Unconfined).apply {
        for (part in listOf(DRUMS, BASS, RHYTHM, LEAD)) {
            model.groove.openSteps(part)
            model.groove.tapSquare(0, 0.0, .25)
        }
        model.groove.close()
        model.tryLive(true)
        model.showLive()
        run(.1)
    }
    private val model get() = rig.model
    private val live get() = model.live
    private fun loop(part: GroovePart) = rig.tape.loops[part.ordinal]
    private val out get() = listOf(DRUMS, BASS, RHYTHM, LEAD).filter { rig.tape.isQuiet(it.ordinal) }
    private fun soon() = rig.run(.1)
    private fun plays() { model.groove.playOrPause(); while (!rig.tape.playing) rig.run(.05) }

    @Test
    fun it_opens_only_with_its_switch_and_goes_with_it() {
        assertEquals(Over.LIVE, model.ui.value.over)
        model.tryLive(false)
        assertNull(model.ui.value.over)
        model.showLive()
        assertNull(model.ui.value.over)
        model.tryLive(true)
        model.showLive()
        model.openPage(Page.ARRANGE)
        assertNull(model.ui.value.over, "a tab leads to its page")
    }

    @Test
    fun a_tap_brings_one_in_or_takes_it_out() {
        assertTrue(live.tap(BASS)); soon()
        assertTrue(loop(BASS).muted)
        assertEquals(.8f, loop(BASS).volume)
        live.tap(BASS); soon()
        assertFalse(loop(BASS).muted)
        assertFalse(live.tap(GroovePart.SAMPLES), "there is nothing in it")
    }

    @Test
    fun all_out_and_all_in() {
        live.allOut(); soon()
        assertEquals(listOf(DRUMS, BASS, RHYTHM, LEAD), out)
        live.tap(LEAD); soon()
        assertEquals(listOf(DRUMS, BASS, RHYTHM), out)
        live.allIn(); soon()
        assertEquals(emptyList(), out)
    }

    @Test
    fun a_slide_is_its_loudness_and_one_that_is_out_fades_in_from_nothing() {
        live.slide(DRUMS)!!.run { to(-.3f); end() }; soon()
        assertEquals(.5f, loop(DRUMS).volume, .001f)
        live.tap(LEAD); soon()
        val slide = live.slide(LEAD)!!
        assertNull(slide.to(-.2f)); soon()
        assertTrue(loop(LEAD).muted, "further out than out")
        assertEquals(.1f, slide.to(.1f)); soon()
        assertFalse(loop(LEAD).muted)
        assertEquals(.1f, loop(LEAD).volume, .001f)
        slide.to(.9f); slide.end(); soon()
        assertEquals(.9f, loop(LEAD).volume, .001f)
        // All the way down it is not heard, and coming in again it is.
        live.slide(LEAD)!!.run { to(-1f); end() }; soon()
        assertEquals(0f, loop(LEAD).volume)
        live.tap(LEAD); soon(); live.tap(LEAD); soon()
        assertEquals(.8f, loop(LEAD).volume)
    }

    @Test
    fun as_long_as_he_holds_one_there_is_only_that_one() {
        live.tap(BASS); soon()
        live.hold(LEAD); soon()
        assertEquals(listOf(DRUMS, BASS, RHYTHM), out)
        live.letGo(LEAD); soon()
        assertEquals(listOf(BASS), out)
        // One that is out comes in for as long as that.
        live.hold(BASS); soon()
        assertEquals(listOf(DRUMS, RHYTHM, LEAD), out)
        live.hold(DRUMS); soon()
        assertEquals(listOf(BASS, RHYTHM, LEAD), out, "the last finger wins")
        live.letGo(DRUMS); soon()
        assertEquals(listOf(DRUMS, RHYTHM, LEAD), out)
        live.letGo(BASS); soon()
        assertEquals(listOf(BASS), out)
        assertEquals(EVERYTHING, rig.tape.only)
    }

    @Test
    fun coming_from_the_mixer_with_only_one_he_goes_on_with_what_he_hears() {
        model.setOnly(DRUMS.ordinal); soon()
        live.tap(BASS); soon()
        assertEquals(listOf(RHYTHM, LEAD), out)
        assertEquals(EVERYTHING, rig.tape.only)
        assertTrue(loop(LEAD).muted, "the mixer shows the same")
    }

    // ---- Tomo's turn

    private fun beat() = (rig.phone.nanos - rig.phone.clock.barOneNanos) * rig.phone.clock.bpm / 60e9 - rig.tape.zeroBeat
    private fun state() = rig.tape.loops.map { it.volume to it.muted }

    @Test
    fun tomo_keeps_one_for_a_bar_and_leaves_everything_as_it_was() {
        live.tap(BASS)
        live.slide(DRUMS)!!.run { to(-.25f); end() }
        plays()
        rig.run(rig.barSeconds * .4)
        val before = state()
        assertEquals(LiveModel.Answer.TURN, live.giveTurn())
        soon()
        assertEquals(LiveModel.Answer.NOT_NOW, live.giveTurn(), "one at a time")
        val turn = assertNotNull(rig.tape.turn)
        assertEquals(0.0, abs(turn.from - rig.tape.zeroBeat) % 4, 1e-6)
        assertEquals(4.0, turn.until - turn.from)
        assertFalse(turn.keeps(BASS.ordinal), "it was out, so it cannot be the one that stays")
        assertEquals(listOf(BASS), out, "until the bar begins nothing changes")
        while (!rig.tape.turnIsOn) rig.run(.02)
        assertEquals(4.0, beat(), .12)
        assertEquals(3, out.size)
        while (rig.tape.turnIsOn) rig.run(.02)
        assertEquals(8.0, beat(), .12)
        assertEquals(listOf(BASS), out)
        assertEquals(before, state())
        assertEquals(EVERYTHING, rig.tape.only)
    }

    @Test
    fun it_never_keeps_the_same_one_twice() {
        plays()
        val kept = List(5) {
            live.giveTurn(); soon()
            val which = GroovePart.entries.single { rig.tape.turn!!.keeps(it.ordinal) }
            while (rig.tape.turn != null) rig.run(.1)
            which
        }
        assertTrue(kept.zipWithNext().all { (a, b) -> a != b }, "$kept")
    }

    @Test
    fun his_finger_wins_over_the_turn() {
        plays()
        live.giveTurn(); while (!rig.tape.turnIsOn) rig.run(.02)
        val keeps = GroovePart.entries.single { rig.tape.turn!!.keeps(it.ordinal) }
        val (one, two) = out
        live.tap(one); soon()
        assertFalse(rig.tape.isQuiet(one.ordinal), "what Tomo left out he brings in")
        assertFalse(loop(one).muted)
        assertTrue(rig.tape.isQuiet(two.ordinal), "and the turn goes on for the others")
        live.slide(two)!!.run { to(-.3f); end() }; soon()
        assertFalse(rig.tape.isQuiet(two.ordinal))
        assertEquals(.5f, loop(two).volume, .001f, "from as loud as it was")
        live.tap(keeps); soon()
        assertTrue(rig.tape.isQuiet(keeps.ordinal))
        live.allIn(); soon()
        assertNull(rig.tape.turn)
        assertEquals(emptyList(), out)
    }

    @Test
    fun without_a_band_there_is_no_turn() {
        assertEquals(LiveModel.Answer.NOT_NOW, live.giveTurn(), "nothing plays")
        plays()
        live.allOut(); soon()
        assertEquals(LiveModel.Answer.NOT_NOW, live.giveTurn())
        live.tap(LEAD); soon()
        assertEquals(LiveModel.Answer.ALONE, live.giveTurn())
        soon()
        assertNull(rig.tape.turn)
    }

    // ---- the switches

    @Test
    fun the_switches_are_off_until_he_turns_them_on_and_each_goes_alone() {
        assertEquals(Tries(), Rig(CoroutineScope(Dispatchers.Unconfined), Dispatchers.Unconfined).model.ui.value.tries)
        assertFalse(Tries().live || Tries().words)
        model.tryWords(true)
        assertEquals(Tries(live = true, words = true), model.ui.value.tries)
        model.tryLive(false)
        assertEquals(Tries(words = true), model.ui.value.tries)
    }
}
