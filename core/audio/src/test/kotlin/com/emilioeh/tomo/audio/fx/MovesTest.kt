package com.emilioeh.tomo.audio.fx

import com.emilioeh.tomo.audio.assertMakesNoObjects
import com.emilioeh.tomo.audio.mixdown
import com.emilioeh.tomo.audio.rmsDb
import com.emilioeh.tomo.audio.tape.Desk
import com.emilioeh.tomo.audio.tape.SetTapePlaying
import com.emilioeh.tomo.audio.tape.SetTrack
import com.emilioeh.tomo.fakes.TonePcmSource
import java.nio.ShortBuffer
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Knobs that go along with the jam. At 120 a beat has 24,000 frames. */
class MovesTest {
    private val beat = 24_000

    /** One bar: loud, then quiet for the third beat, and the last one is not touched. */
    private fun oneBar(vararg beats: Float) = Move(1, FloatArray(4 * Move.PER_BEAT) { beats[it / Move.PER_BEAT] })
    private fun desk(vararg moves: SetMove) = Desk().apply {
        engine.loadTrack(1, TonePcmSource(275.0, 2, 96_000), 1, 120.0, .4f, false, 1f, hasPhone = true, hasFm1 = false)
        post(*moves)
        run(beat)
    }

    /** The middle of a beat, away from any gliding. */
    private fun FloatArray.beatDb(at: Int, number: Int) = rmsDb(at + number * beat + beat * 2 / 5, at + number * beat + beat * 4 / 5)

    @Test
    fun a_slider_that_moves_does_the_same_in_every_round() {
        val desk = desk(SetMove(levelOf(1), oneBar(.4f, .4f, .2f, Move.STILL)))
        val at = desk.frame.toInt() + desk.limiter
        desk.post(SetTapePlaying(true))
        desk.run(beat * 9)
        val loud = desk.left.beatDb(at, 0)
        for (round in 0..1) {
            assertEquals(loud, desk.left.beatDb(at, round * 4 + 1), .1)
            assertEquals(loud - 12, desk.left.beatDb(at, round * 4 + 2), .2, "half the way is a quarter as loud")
            assertEquals(loud, desk.left.beatDb(at, round * 4 + 3), .1, "where he did not touch it, it stands where he left it")
        }
        assertEquals(.4f, desk.loop(1).volume, "his slider itself stays")
    }

    @Test
    fun forgetting_a_move_puts_the_slider_back() {
        val desk = desk(SetMove(levelOf(1), oneBar(.1f, .1f, .1f, .1f)))
        val at = desk.frame.toInt() + desk.limiter
        desk.post(SetTapePlaying(true))
        desk.run(beat * 2)
        desk.post(SetTrack(1, .4f, false), SetMove(levelOf(1), null))
        desk.run(beat * 3)
        assertTrue(desk.left.beatDb(at, 3) - desk.left.beatDb(at, 1) > 20)
    }

    @Test
    fun effects_of_a_part_and_of_all_move_too() {
        val dark = desk(SetMove(FxKnob.FILTER.id, oneBar(.5f, .5f, .02f, .5f)))
        val at = dark.frame.toInt() + dark.limiter
        dark.post(SetTapePlaying(true))
        dark.run(beat * 5)
        assertTrue(dark.left.beatDb(at, 1) - dark.left.beatDb(at, 2) > 1.5, "the third beat is dark")
        val warm = desk(SetMove(FxKnob.WARMTH.idOn(1), oneBar(0f, 0f, 1f, 0f)))
        val plain = desk()
        for (one in listOf(warm, plain)) { one.post(SetTapePlaying(true)); one.run(beat * 5) }
        fun differs(number: Int) = (at + number * beat + beat / 2 until at + number * beat + beat * 4 / 5).any { abs(warm.left[it] - plain.left[it]) > .005f }
        assertTrue(differs(2), "warm in the third beat")
        assertTrue(!differs(1), "and not in the second")
    }

    @Test
    fun a_shared_mix_has_the_moves() {
        val move = oneBar(.4f, .4f, .2f, .4f)
        desk().engine.freezeTracks().use { frozen ->
            val mix = mixdown(frozen, emptyMap(), 120.0, 2, moves = mapOf(levelOf(1) to move))
            val out = ShortBuffer.allocate(mix.frames * 2)
            var got = 0
            while (got < mix.frames) got += mix.read(got, out, mix.frames - got)
            val left = FloatArray(mix.frames) { out.get(it * 2) / 32_767f }
            assertEquals(12.0, left.beatDb(0, 1) - left.beatDb(0, 2), .2)
            assertEquals(12.0, left.beatDb(0, 5) - left.beatDb(0, 6), .2)
        }
    }

    @Test
    fun with_no_moves_nothing_changes() {
        val plain = desk().apply { post(SetTapePlaying(true)); run(beat * 4) }
        val back = desk(SetMove(levelOf(1), oneBar(.1f, .1f, .1f, .1f)), SetMove(levelOf(1), null)).apply { post(SetTapePlaying(true)); run(beat * 4) }
        assertContentEquals(plain.left.copyOf(beat * 4), back.left.copyOf(beat * 4))
    }

    @Test
    fun moving_makes_no_objects() {
        val desk = Desk()
        for (what in MOVABLE) desk.post(SetMove(what, oneBar(.2f, .8f, .1f, Move.STILL)))
        desk.post(SetTapePlaying(true))
        desk.run(beat)
        val out = FloatArray(256)
        assertMakesNoObjects(stretch = 1_500) { desk.engine.renderBlock(out, 128, desk.nanos) }
    }
}
