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

    /** What it did while it watched. */
    private class Seen {
        val heads = ArrayList<Float>()
        val tops = ArrayList<Float>()
        var bass = 0f
        var drums = 0f
        var chords = 0f
        var tune = 0f
        val wide get() = heads.max() - heads.min()

        /** The strongest change of speed between two pictures. */
        val jolt get() = maxOf(jolt(heads), jolt(tops))
        private fun jolt(way: List<Float>) = way.zipWithNext { a, b -> b - a }.zipWithNext { a, b -> abs(b - a) }.maxOrNull() ?: 0f

        /** How often its head turns round. Less than a hair's breadth does not count. */
        val turns: Int get() {
            var turns = 0
            var way = 0
            var far = heads.first()
            for (x in heads) {
                val now = if (x > far) 1 else -1
                if (now == way || way == 0 && abs(x - far) > 2) { far = x; way = now } else if (abs(x - far) > 2) { far = x; way = now; turns++ }
            }
            return turns
        }
    }

    private val beat: Double get() = rig.phone.clock.let { if (it.running) (rig.phone.nanos - it.barOneNanos) / 1e9 * it.bpm / 60 else -1.0 }

    private fun watch(seconds: Double): Seen {
        val seen = Seen()
        repeat((seconds * 60).toInt()) {
            rig.run(1 / 60.0)
            dance.listen(rig.phone.levels, rig.phone.fm1Levels, rig.phone.nanos) { GroovePart.entries.getOrNull(it)?.let(groove.state.value::kind) }
            dance.step(1 / 60f)
            being.advance(1 / 60f, beat, rig.phone.clock.bpm)
            for (form in listOf(being.left, being.right)) for (b in form.balls) assertTrue(b.seenX.isFinite() && b.seenX in -40f..296f && b.seenY in -10f..266f, "${b.role}: ${b.seenX}, ${b.seenY}")
            seen.heads += being.left.balls[0].seenX
            seen.tops += being.left.balls[0].seenY
            seen.bass = maxOf(seen.bass, being.bass)
            seen.drums = maxOf(seen.drums, being.drums)
            seen.chords = maxOf(seen.chords, being.chords)
            seen.tune = maxOf(seen.tune, being.tune)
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

    /** Every track full of quick notes. */
    private fun everything() {
        steps(GroovePart.DRUMS, *Array(16) { it % 4 to it * .25 })
        steps(GroovePart.BASS, 0 to 0.0, 0 to .75, 5 to 2.0, 3 to 2.75)
        steps(GroovePart.RHYTHM, 1 to 0.0, 5 to 1.5, 2 to 2.0, 0 to 3.25)
        steps(GroovePart.LEAD, *Array(12) { it * 5 % 7 to it * .25 })
        rig.model.addTrack(GroovePart.DRUMS)
        steps(GroovePart.SIXTH, *Array(12) { it % 3 to it * .25 + 1 })
        rig.model.addTrack(GroovePart.LEAD)
        steps(GroovePart.SEVENTH, *Array(8) { it * 3 % 7 to it * .5 + .25 })
    }

    /** What he asked for: however much goes on, one smooth sway. */
    @Test
    fun a_busy_song_is_still_one_smooth_sway() {
        everything()
        play()
        watch(4.0)
        val from = beat
        val seen = watch(10.0)
        val beats = beat - from
        assertTrue(abs(seen.turns - beats) <= 1.5, "${seen.turns} turns in $beats beats")
        assertTrue(seen.wide > 45, "and it can be seen: ${seen.wide}")
        assertTrue(seen.jolt < .7f, "no jump between two pictures: ${seen.jolt}")
    }

    @Test
    fun it_begins_and_ends_softly() {
        val before = watch(3.0)
        assertFalse(dance.hears)
        everything()
        play()
        val with = watch(5.0)
        assertTrue(with.wide > before.wide + 25, "${with.wide} against ${before.wide}")
        assertTrue(dance.hears)
        groove.playOrPause()
        val after = watch(2.0)
        assertTrue(being.sway.much > .05f, "it settles, it does not stop")
        assertTrue(maxOf(with.jolt, after.jolt) < .7f, "${with.jolt}, ${after.jolt}")
        watch(6.0)
        assertFalse(dance.hears)
        assertTrue(being.sway.still)
        assertTrue(being.loud < .02f)
    }

    @Test
    fun it_knows_what_plays_and_a_muted_track_does_nothing() {
        steps(GroovePart.BASS, 0 to 0.0, 0 to 2.0)
        play()
        val low = watch(4.0)
        assertTrue(low.bass > .45f && low.chords < .05f && low.tune < .05f, "${low.bass}, ${low.chords}, ${low.tune}")
        rig.phone.post(SetTrack(GroovePart.BASS.ordinal, .8f, true))
        watch(5.0)
        assertTrue(watch(1.0).bass < .05f, "a muted track moves nothing")

        steps(GroovePart.RHYTHM, 1 to 0.0, 5 to 2.0)
        val chords = watch(4.0)
        assertTrue(chords.chords > .45f && chords.bass < .05f, "${chords.chords}, ${chords.bass}")
        rig.phone.post(SetTrack(GroovePart.RHYTHM.ordinal, .8f, true))
        watch(5.0)

        steps(GroovePart.LEAD, 0 to 0.0, 3 to 1.0, 1 to 2.0, 4 to 3.0)
        val tune = watch(4.0)
        assertTrue(tune.tune > .45f && tune.chords < .05f, "${tune.tune}, ${tune.chords}")
    }

    @Test
    fun more_music_makes_a_bigger_sway() {
        kicks()
        play()
        watch(4.0)
        val drums = being.sway.much
        everything()
        watch(5.0)
        val all = being.sway.much
        assertTrue(all > drums + .08f, "$all against $drums")
        for (part in GroovePart.entries) rig.phone.post(SetTrack(part.ordinal, .1f, false))
        watch(6.0)
        assertTrue(being.sway.much < all - .15f, "${being.sway.much} against $all")
    }

    @Test
    fun it_knows_what_only_the_fm1_plays() {
        watch(1.0)
        repeat(8) {
            dance.told(GroovePart.RHYTHM, low = false)
            dance.told(GroovePart.DRUMS, low = true)
            assertTrue(watch(.6).jolt < .7f)
        }
        assertTrue(being.chords > .3f && being.drums > .3f && being.sway.much > .3f, "${being.chords}, ${being.drums}, ${being.sway.much}")
        watch(8.0)
        assertTrue(being.chords < .02f && being.sway.still)
    }

    @Test
    fun music_never_touches_its_colors() {
        val quiet = Being(0f, Random(4))
        kicks()
        steps(GroovePart.RHYTHM, 1 to 0.0, 5 to 2.0)
        play()
        repeat(300) {
            quiet.advance(1 / 60f)
            watch(1.01 / 60)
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
        watch(5.0)
        assertTrue(being.apart < .4f, "${being.apart}")
        groove.playOrPause()
        watch(8.0)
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
        assertTrue(watch(1.0).jolt < .7f)
        assertEquals(0f, Dance.loudness(0f))
        assertTrue(Dance.loudness(.02f) < Dance.loudness(.1f) && Dance.loudness(1f) == 1f)
    }
}
