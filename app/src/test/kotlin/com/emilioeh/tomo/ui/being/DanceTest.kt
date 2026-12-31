package com.emilioeh.tomo.ui.being

import com.emilioeh.tomo.Rig
import com.emilioeh.tomo.audio.tape.SetTrack
import com.emilioeh.tomo.contracts.GroovePart
import kotlin.math.abs
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers

/** Tomo dances to what the phone really plays. */
class DanceTest {
    private val rig = Rig(CoroutineScope(Dispatchers.Unconfined), Dispatchers.Unconfined)
    private val groove get() = rig.model.groove
    private val being = Being(0f, Random(4))
    private val dance = Dance(being)

    /** How far things went while it watched. */
    private class Seen {
        var top = Float.MAX_VALUE
        var bottom = -Float.MAX_VALUE
        var leaned = 0f
        var hopped = 0f
        var fastest = 0f
        var bass = 0f
        var chords = 0f
        val tall get() = bottom - top
    }

    private fun watch(seconds: Double, late: Long = 0): Seen {
        val seen = Seen()
        var before = being.left.balls[0].seenY
        repeat((seconds * 60).toInt()) {
            rig.run(1 / 60.0)
            dance.listen(rig.phone.levels, rig.phone.fm1Levels, rig.phone.nanos - late) { GroovePart.entries.getOrNull(it)?.let(groove.state.value::kind) }
            dance.step(1 / 60f)
            being.advance(1 / 60f)
            for (form in listOf(being.left, being.right)) for (b in form.balls) assertTrue(b.seenX.isFinite() && b.seenX in -40f..296f && b.seenY in -10f..266f, "${b.role}: ${b.seenX}, ${b.seenY}")
            val y = being.left.balls[0].seenY
            seen.top = minOf(seen.top, y)
            seen.bottom = maxOf(seen.bottom, y)
            seen.leaned = maxOf(seen.leaned, abs(being.tune))
            seen.hopped = maxOf(seen.hopped, -being.sparks.minOf { it.jump.y })
            seen.fastest = maxOf(seen.fastest, abs(y - before))
            seen.bass = maxOf(seen.bass, being.bass)
            seen.chords = maxOf(seen.chords, being.chords)
            before = y
        }
        return seen
    }

    private fun steps(part: GroovePart, vararg at: Pair<Int, Double>) {
        groove.openSteps(part)
        for ((row, beat) in at) groove.tapSquare(row, beat, .25)
        groove.close()
    }

    private fun kicks() = steps(GroovePart.DRUMS, 0 to 0.0, 0 to 1.0, 0 to 2.0, 0 to 3.0)

    private fun play() {
        groove.playOrPause()
        assertTrue(rig.tape.playing)
    }

    @Test
    fun drums_make_it_jump_and_quiet_brings_it_back() {
        val before = watch(3.0)
        assertTrue(before.hopped < 1f)
        assertFalse(dance.hears)
        kicks()
        play()
        val with = watch(4.0)
        assertTrue(with.tall > before.tall + 25, "${with.tall} against ${before.tall}")
        assertTrue(with.hopped > 15, "the triangles hop: ${with.hopped}")
        assertTrue(with.fastest < 16, "and still nothing snaps: ${with.fastest} between two pictures")
        assertTrue(dance.hears)
        groove.playOrPause()
        watch(6.0)
        assertFalse(dance.hears)
        assertTrue(watch(2.0).hopped < 1f)
        assertTrue(being.loud < .02f)
    }

    @Test
    fun each_kind_of_track_has_a_move_of_its_own() {
        steps(GroovePart.BASS, 0 to 0.0, 0 to 2.0)
        play()
        val low = watch(3.0)
        assertTrue(low.bass > .5f && low.chords < .05f && low.leaned < .05f, "${low.bass}, ${low.chords}, ${low.leaned}")
        rig.phone.post(SetTrack(GroovePart.BASS.ordinal, .8f, true))
        watch(2.0)
        assertTrue(watch(2.0).bass < .05f, "a muted track moves nothing")

        steps(GroovePart.RHYTHM, 1 to 0.0, 5 to 2.0)
        val chords = watch(3.0)
        assertTrue(chords.chords > .5f && chords.bass < .05f, "${chords.chords}, ${chords.bass}")
        rig.phone.post(SetTrack(GroovePart.RHYTHM.ordinal, .8f, true))
        watch(2.0)

        steps(GroovePart.LEAD, 0 to 0.0, 3 to 1.0, 1 to 2.0, 4 to 3.0)
        val tune = watch(3.0)
        assertTrue(tune.leaned > .4f && tune.chords < .05f, "${tune.leaned}, ${tune.chords}")
    }

    @Test
    fun softer_music_makes_smaller_moves() {
        kicks()
        play()
        watch(1.0)
        val loud = watch(4.0)
        rig.phone.post(SetTrack(GroovePart.DRUMS.ordinal, .15f, false))
        watch(2.0)
        val soft = watch(4.0)
        assertTrue(soft.hopped < loud.hopped * .75f, "${soft.hopped} against ${loud.hopped}")
        assertTrue(soft.tall < loud.tall)
    }

    /** Over Bluetooth he hears everything a good while after it was made. */
    @Test
    fun it_waits_until_he_hears_it() {
        kicks()
        play()
        rig.run(2.0)
        val late = 180_000_000L
        val moves = mutableListOf<Long>()
        val times = listOf(0L, late).map { by ->
            val one = Being(0f, Random(1))
            val ears = Dance(one)
            moves.clear()
            repeat(180) {
                rig.run(1 / 60.0)
                val before = one.sparks[0].jump.vy
                ears.listen(rig.phone.levels, rig.phone.fm1Levels, rig.phone.nanos - by) { GroovePart.entries.getOrNull(it) }
                ears.step(1 / 60f)
                if (one.sparks[0].jump.vy < before - 50) moves += rig.phone.nanos
                one.advance(1 / 60f)
            }
            val clock = rig.phone.clock
            assertTrue(moves.size >= 3, "$moves")
            // Where in the beat it jumps.
            moves.drop(1).map { ((it - clock.barOneNanos) / 1e9 * clock.bpm / 60).mod(1.0) * 60 / clock.bpm }.average()
        }
        assertEquals(.18, times[1] - times[0], .03, "$times")
    }

    @Test
    fun it_knows_what_only_the_fm1_plays() {
        dance.told(GroovePart.RHYTHM, low = false)
        assertTrue(watch(.2).chords > .3f)
        watch(4.0)
        assertTrue(being.chords < .02f)
        dance.told(GroovePart.DRUMS, low = true)
        assertTrue(watch(.4).hopped > 10)
    }

    @Test
    fun music_never_touches_its_colors() {
        val quiet = Being(0f, Random(4))
        kicks()
        steps(GroovePart.RHYTHM, 1 to 0.0, 5 to 2.0)
        play()
        repeat(300) {
            quiet.advance(1 / 60f)
            watch(1 / 60.0)
            assertEquals(quiet.hues.degrees(), being.hues.degrees())
        }
    }

    @Test
    fun without_an_fm1_chords_bring_the_two_together() {
        being.parted = true
        watch(4.0)
        assertTrue(being.apart > .9f)
        steps(GroovePart.RHYTHM, 1 to 0.0, 5 to 2.0)
        play()
        watch(3.0)
        assertTrue(being.apart < .4f, "${being.apart}")
        groove.playOrPause()
        watch(6.0)
        assertTrue(being.apart > .9f)
    }

    @Test
    fun it_takes_no_notice_of_what_was_long_ago() {
        kicks()
        play()
        watch(1.0)
        rig.run(5.0) // the screen was off
        groove.playOrPause()
        rig.run(1.0)
        assertTrue(watch(1.0).hopped < 45)
        assertEquals(0f, Dance.loudness(0f))
        assertTrue(Dance.loudness(.02f) < Dance.loudness(.1f) && Dance.loudness(1f) == 1f)
    }
}
