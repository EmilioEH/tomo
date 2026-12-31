package com.emilioeh.tomo.ui.being

import com.emilioeh.tomo.ui.theme.Side
import kotlin.math.abs
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Tomo by the numbers. How it looks is for eyes, but it may never break apart, freeze or jump. */
class BeingTest {
    private class Box : Pen {
        var left = Float.MAX_VALUE
        var right = -Float.MAX_VALUE
        var top = Float.MAX_VALUE
        var bottom = -Float.MAX_VALUE
        var pieces = 0
        private fun see(x: Float, y: Float) { left = minOf(left, x); right = maxOf(right, x); top = minOf(top, y); bottom = maxOf(bottom, y) }
        override fun moveTo(x: Float, y: Float) { pieces++; see(x, y) }
        override fun curveTo(x1: Float, y1: Float, x: Float, y: Float) = see(x, y)
        override fun close() = Unit
    }

    private val melter = Melter(40)
    private fun boxOf(form: Cluster) = Box().also { melter.trace(form.balls, null, it) }

    @Test
    fun at_rest_each_form_is_one_soft_piece() {
        for (side in Side.entries) {
            val box = boxOf(Cluster(side).apply { rest() })
            assertEquals(1, box.pieces)
            assertTrue(box.right - box.left in 80f..190f && box.bottom - box.top in 110f..230f, "${box.right - box.left} by ${box.bottom - box.top}")
        }
    }

    @Test
    fun whatever_happens_nothing_flies_away_and_it_always_calms_down() {
        val chance = Random(7)
        val being = Being(0f, chance)
        val moves = listOf(being::clap, being::spin, being::snap, being::catchTake, being::shake, being::unfold, { being.bounce() }, { being.stomp(1f) }, { being.hop(1f) }, { being.hug(1f) }, { being.lean(-1f) }, { being.stir(100f, 100f, 40f, -30f) })
        repeat(4_000) { i ->
            if (i % 37 == 0) moves[chance.nextInt(moves.size)]()
            if (i % 300 == 0) being.parted = chance.nextBoolean()
            if (i % 210 == 0) being.listening = chance.nextBoolean()
            if (i % 90 == 0) { being.bass = chance.nextFloat(); being.chords = chance.nextFloat(); being.tune = chance.nextFloat() * 2 - 1; being.loud = chance.nextFloat() }
            being.advance(1 / 60f, if (i % 600 < 300) i / 40f else -1f)
            for (form in listOf(being.left, being.right)) for (b in form.balls) assertTrue(b.seenX.isFinite() && b.seenY.isFinite() && b.seenX in -120f..380f && b.seenY in -120f..380f, "at step $i: ${b.seenX}, ${b.seenY}")
        }
        being.parted = false; being.listening = false
        being.bass = 0f; being.chords = 0f; being.tune = 0f; being.loud = 0f
        repeat(600) { being.advance(1 / 60f) }
        val calm = (0 until 600).count { being.advance(1 / 60f); !being.busy }
        assertTrue(calm > 400, "$calm of 600") // now and then it does something by itself
        for (form in listOf(being.left, being.right)) assertEquals(1, boxOf(form).pieces)
    }

    @Test
    fun a_spin_lets_the_two_change_places() {
        val being = Being(0f, Random(1))
        repeat(60) { being.advance(1 / 60f) }
        val before = being.swapped
        being.spin()
        repeat(240) { being.advance(1 / 60f) }
        assertEquals(!before, being.swapped)
        assertFalse(being.busy)
    }

    @Test
    fun without_an_fm1_they_wait_apart() {
        val being = Being(0f, Random(1))
        being.parted = true
        repeat(300) { being.advance(1 / 60f) }
        assertTrue(boxOf(being.left).right < boxOf(being.right).left, "there is air between them")
        being.parted = false
        being.snap()
        repeat(240) { being.advance(1 / 60f) }
        assertTrue(boxOf(being.left).right > boxOf(being.right).left + 20, "and together they overlap")
    }

    @Test
    fun its_colors_wander_slowly_and_never_come_too_close() {
        val hues = Hues(0f, Random(3))
        var last = hues.degrees()
        val seen = HashSet<Int>()
        repeat(60 * 600) {
            hues.drift(1 / 60f)
            val now = hues.degrees()
            fun apart(a: Float, b: Float) = abs((a - b + 540).mod(360f) - 180)
            assertTrue(apart(now.first, now.second) in 71f..139f, "${now.first} and ${now.second}")
            assertTrue(apart(now.first, last.first) < 3f && apart(now.second, last.second) < 3f, "a jump at $it")
            seen += (now.first / 60).toInt()
            last = now
        }
        assertTrue(seen.size >= 3, "ten minutes take it to other colors: $seen")
    }
}
