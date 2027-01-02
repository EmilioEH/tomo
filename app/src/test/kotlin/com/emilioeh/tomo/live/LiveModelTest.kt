package com.emilioeh.tomo.live

import com.emilioeh.tomo.Over
import com.emilioeh.tomo.Rig
import com.emilioeh.tomo.TipsInMemory
import com.emilioeh.tomo.audio.tape.EVERYTHING
import com.emilioeh.tomo.contracts.GroovePart
import com.emilioeh.tomo.contracts.GroovePart.BASS
import com.emilioeh.tomo.contracts.GroovePart.DRUMS
import com.emilioeh.tomo.contracts.GroovePart.LEAD
import com.emilioeh.tomo.contracts.GroovePart.RHYTHM
import com.emilioeh.tomo.ui.Page
import com.emilioeh.tomo.ui.theme.words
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
    fun it_is_there_for_everyone_but_not_with_kid_lock() {
        assertEquals(Over.LIVE, model.ui.value.over)
        model.openPage(Page.ARRANGE)
        assertNull(model.ui.value.over, "a tab leads to its page")
        model.showLive()
        assertEquals(Over.LIVE, model.ui.value.over)
        model.lock()
        model.showLive()
        assertNull(model.ui.value.over)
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
    fun solo_leaves_only_that_one_and_afterwards_all_are_as_they_were() {
        live.tap(BASS); soon()
        live.solo(LEAD, true); soon()
        assertEquals(listOf(DRUMS, BASS, RHYTHM), out)
        live.solo(LEAD, false); soon()
        assertEquals(listOf(BASS), out)
        // One that is out comes in for as long as that.
        live.solo(BASS, true); soon()
        assertEquals(listOf(DRUMS, RHYTHM, LEAD), out)
        live.solo(DRUMS, true); soon()
        assertEquals(listOf(BASS, RHYTHM, LEAD), out, "the last one wins")
        live.solo(DRUMS, false); soon()
        assertEquals(listOf(BASS), out)
        assertEquals(EVERYTHING, rig.tape.only)
    }

    // ---- mutes wait for the bar

    @Test
    fun while_it_plays_a_tap_lands_with_the_next_bar() {
        plays()
        rig.run(rig.barSeconds * .4)
        live.tap(BASS); soon()
        assertEquals(emptyList(), out)
        val waits = assertNotNull(loop(BASS).waiting)
        assertTrue(waits.muted)
        assertEquals(4.0, waits.beat - rig.tape.zeroBeat, 1e-6)
        while (loop(BASS).waiting != null) rig.run(.02)
        assertEquals(4.0, beat(), .15)
        assertEquals(listOf(BASS), out)
        live.tap(BASS); soon()
        assertEquals(listOf(BASS), out)
        while (loop(BASS).waiting != null) rig.run(.02)
        assertEquals(8.0, beat(), .15)
        assertEquals(emptyList(), out)
    }

    @Test
    fun a_second_tap_before_the_bar_takes_it_back() {
        plays()
        rig.run(rig.barSeconds * .4)
        live.tap(BASS); soon()
        live.tap(BASS); soon()
        assertNull(loop(BASS).waiting)
        rig.run(rig.barSeconds)
        assertEquals(emptyList(), out)
    }

    @Test
    fun all_out_lands_together_and_one_of_them_can_stay() {
        plays()
        rig.run(rig.barSeconds * .4)
        live.allOut(); soon()
        live.tap(LEAD); soon()
        assertEquals(emptyList(), out)
        rig.run(rig.barSeconds * .7)
        assertEquals(listOf(DRUMS, BASS, RHYTHM), out)
    }

    @Test
    fun what_waits_is_saved_as_he_asked_for_it() {
        plays()
        rig.run(rig.barSeconds * .4)
        live.tap(BASS); soon()
        assertNotNull(loop(BASS).waiting)
        rig.phone.freezeTracks().use { frozen -> assertTrue(frozen.parts[BASS.ordinal].muted && !frozen.parts[LEAD.ordinal].muted) }
    }

    @Test
    fun a_turn_never_keeps_one_that_goes_out_with_its_bar() {
        repeat(4) {
            if (rig.tape.playing) model.groove.playOrPause().also { soon() }
            live.allIn(); soon()
            plays()
            rig.run(rig.barSeconds * .4)
            live.tap(BASS); live.tap(DRUMS); live.tap(RHYTHM); soon()
            assertEquals(LiveModel.Answer.ALONE, live.giveTurn())
        }
    }

    // ---- hold, then slide

    @Test
    fun a_hold_says_what_it_does_and_nothing_of_it_stays() {
        assertEquals(LiveModel.Hold.ROLL, live.holdOf(DRUMS))
        assertEquals(LiveModel.Hold.BEND, live.holdOf(BASS))
        assertEquals(LiveModel.Hold.NOTHING, live.holdOf(GroovePart.SAMPLES), "it is empty")
        val before = state()
        fun HeldNow.all() = Triple(filter, bend, roll)
        assertEquals(Triple(0f, 0f, null), live.held(BASS, .05f, -.1f).all(), "a finger that only rests")
        live.held(BASS, -1f, 1f).let { assertEquals(Triple(-1f, 2f, null), it.all()) }
        live.held(BASS, .5f, -1f).let { assertTrue(it.filter in .3f..<.5f && it.bend == -2f) }
        assertEquals(listOf(null, Roll.EIGHTH, Roll.SIXTEENTH, Roll.THIRTY_SECOND), listOf(0f, .3f, .6f, 1f).map { live.held(DRUMS, 0f, it).roll })
        assertEquals(null, live.held(DRUMS, 0f, -1f).roll, "down does nothing on drums")
        live.letGo(BASS); live.letGo(DRUMS); soon()
        assertEquals(before, state())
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
        assertFalse(rig.tape.isQuiet(keeps.ordinal), "that waits for the bar, and then everyone is back")
        rig.run(rig.barSeconds)
        assertNull(rig.tape.turn)
        assertEquals(listOf(keeps), out)
        live.allIn(); rig.run(rig.barSeconds * 1.1)
        assertEquals(emptyList(), out)
    }

    @Test
    fun without_a_band_there_is_no_turn() {
        assertEquals(LiveModel.Answer.NOT_NOW, live.giveTurn(), "nothing plays")
        plays()
        live.allOut(); soon()
        assertEquals(LiveModel.Answer.NOT_NOW, live.giveTurn(), "all go out with that very bar")
        rig.run(rig.barSeconds * 1.1)
        live.tap(LEAD); soon()
        assertEquals(LiveModel.Answer.ALONE, live.giveTurn())
        soon()
        assertNull(rig.tape.turn)
    }

    // ---- the line that tells him

    @Test
    fun it_tells_him_how_to_get_there_until_he_knows() {
        fun rig(tips: TipsInMemory) = Rig(CoroutineScope(Dispatchers.Unconfined), Dispatchers.Unconfined, tips = tips).model
        for (learns in listOf<(com.emilioeh.tomo.TomoModel) -> Unit>({ it.showLive() }, { it.hideLiveTip() })) {
            val tips = TipsInMemory(live = false)
            val first = rig(tips)
            assertTrue(first.ui.value.liveTip)
            first.lock(); first.showLive()
            assertTrue(first.ui.value.liveTip, "Kid Lock opened nothing, so he has not seen it")
            first.unlock()
            learns(first)
            assertFalse(first.ui.value.liveTip)
            assertFalse(rig(tips).ui.value.liveTip, "and not the next time either")
        }
    }

    @Test
    fun a_hold_keeps_to_the_way_it_went_first() {
        val way = OneWay()
        assertEquals(0f to 0f, way.of(5f, -6f, 8f), "so little shows nothing yet")
        assertEquals(20f to 0f, way.of(20f, -9f, 8f))
        // From here on, up and down are out of it, however far he goes.
        assertEquals(12f to 0f, way.of(12f, -90f, 8f))
        assertEquals(0f to 0f, way.of(0f, -90f, 8f))
        assertEquals(true, way.across)
        val other = OneWay()
        assertEquals(0f to -30f, other.of(10f, -30f, 8f))
        assertEquals(0f to 15f, other.of(80f, 15f, 8f))
    }
}
