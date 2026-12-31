package com.emilioeh.tomo.audio.groove

import com.emilioeh.tomo.contracts.DrumVoice
import com.emilioeh.tomo.contracts.Feel
import com.emilioeh.tomo.contracts.GrooveNote
import com.emilioeh.tomo.contracts.GroovePattern
import com.emilioeh.tomo.contracts.GrooveTake
import com.emilioeh.tomo.contracts.KeyPlace
import java.util.Random
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PatternTimingTest {
    private fun note(beat: Double) = GrooveNote(beat, .2, place = KeyPlace(0))
    private fun take(beats: List<Double>, feel: Feel = Feel.AS_PLAYED, tapped: Boolean = false) = GrooveTake(beats.map(::note), feel, tapped)
    private fun heard(beats: List<Double>, feel: Feel, bars: Int = 1) = GroovePattern(bars, listOf(take(beats, feel))).timing().notes.map { it.beat }

    private fun assertBeats(expected: List<Double>, heard: List<Double>) =
        assertTrue(expected.size == heard.size && expected.zip(heard).all { (a, b) -> abs(a - b) < 1e-9 }, "expected $expected, got $heard")

    @Test
    fun as_played_is_exactly_as_played() {
        val played = List(40) { it * .1937 }
        assertEquals(played, heard(played, Feel.AS_PLAYED, bars = 2))
    }

    @Test
    fun tight_goes_all_the_way_and_a_little_tighter_goes_half() {
        val played = listOf(.02, .27, .49, .74, 1.01, 1.53, 1.98, 3.03)
        assertBeats(listOf(.0, .25, .5, .75, 1.0, 1.5, 2.0, 3.0), heard(played, Feel.TIGHT))
        assertBeats(listOf(.01, .26, .495, .745, 1.005, 1.515, 1.99, 3.015), heard(played, Feel.A_LITTLE_TIGHTER))
    }

    @Test
    fun a_note_just_before_the_first_beat_goes_to_it() {
        assertBeats(listOf(0.0, 1.0, 2.0), heard(listOf(3.97, 1.01, 2.02), Feel.TIGHT))
        assertBeats(listOf(3.985, 1.005, 2.01), heard(listOf(3.97, 1.01, 2.02), Feel.A_LITTLE_TIGHTER))
    }

    @Test
    fun notes_struck_together_keep_their_spread_and_two_drums_do_not() {
        val grace = heard(listOf(.98, 1.02, 2.0, 3.01), Feel.TIGHT)
        assertEquals(.04, grace[1] - grace[0], 1e-9)
        assertEquals(1.0, (grace[0] + grace[1]) / 2, 1e-9)
        val drums = GrooveTake(listOf(GrooveNote(.98, .1, drum = DrumVoice.KICK), GrooveNote(1.02, .1, drum = DrumVoice.CLOSED_HAT)), Feel.TIGHT)
        assertBeats(listOf(1.0, 1.0), GroovePattern(1, listOf(drums)).timing().notes.map { it.beat })
    }

    @Test
    fun swung_bounces_straight_playing_and_leaves_threes_alone() {
        assertBeats(listOf(0.0, .3, .6, .8, 1.0, 1.6, 2.0, 2.6), heard(listOf(.01, .26, .5, .74, 1.0, 1.51, 2.01, 2.49), Feel.SWUNG))
        val threes = listOf(0.0, 1 / 3.0, 2 / 3.0, 1.0, 4 / 3.0, 5 / 3.0)
        assertBeats(threes, heard(threes.map { it + .01 }, Feel.SWUNG))
    }

    @Test
    fun tapped_steps_stay_where_they_are_but_can_swing() {
        val steps = listOf(0.0, .25, .75, 1 + 1 / 3.0, 2.5)
        fun tapped(feel: Feel) = GroovePattern(1, listOf(take(steps, feel, tapped = true)), beatsInThrees = listOf(1)).timing().notes.map { it.beat }
        assertBeats(steps, tapped(Feel.TIGHT))
        assertBeats(listOf(0.0, .3, .8, 1 + 1 / 3.0, 2.6), tapped(Feel.SWUNG))
    }

    /** Whatever squares they were tapped on. The first is what a jam from an older build has. */
    @Test
    fun more_or_less_swing_moves_what_swings_and_leaves_thirds() {
        val steps = listOf(0.0, .125, .25, .5, .75, .875, 1 + 1 / 3.0, 1 + 2 / 3.0, 2.0, 3.5)
        fun of(swing: Double, feel: Feel = Feel.SWUNG) = GroovePattern(1, listOf(take(steps, feel, tapped = true))).timing(swing).notes
        assertBeats(listOf(0.0, .15, .3, .6, .8, .9, 1 + 1 / 3.0, 1 + 2 / 3.0, 2.0, 3.6), of(.6).map { it.beat })
        assertBeats(steps, of(.5).map { it.beat })
        assertBeats(listOf(0.0, .1875, .375, .75, .875, .9375, 1 + 1 / 3.0, 1 + 2 / 3.0, 2.0, 3.75), of(.75).map { it.beat })
        assertBeats(steps, of(.75, Feel.AS_PLAYED).map { it.beat })
        // They stay on their squares, however late they come, and a place that is heard finds its square.
        assertBeats(steps, of(.75).map { it.drawn })
        for (at in listOf(0.0, .1, .5, .7, .99)) assertEquals(at, straight(GroovePattern(1, listOf(take(listOf(at), Feel.SWUNG, tapped = true))).timing(.7).notes.single().beat, .7), 1e-9)
        // What he played swings from the squares it was meant for.
        val played = GroovePattern(1, listOf(take(listOf(.01, .51, 1.0, 1.49, 2.01, 2.5, 3.0, 3.51), Feel.SWUNG))).timing(.7).notes
        assertBeats(listOf(0.0, .7, 1.0, 1.7, 2.0, 2.7, 3.0, 3.7), played.map { it.beat })
        assertBeats(listOf(0.0, .5, 1.0, 1.5, 2.0, 2.5, 3.0, 3.5), played.map { it.drawn })
    }

    @Test
    fun a_beat_played_in_threes_is_drawn_with_three_squares() {
        val timing = GroovePattern(1, listOf(take(listOf(0.0, .26, .51, 1.01, 1.34, 1.65, 2.0, 2.35, 2.66, 3.0)))).timing()
        assertEquals(listOf(4, 3, 3, 4), timing.squares)
        assertEquals(listOf(4, 4, 4, 3), GroovePattern(1, beatsInThrees = listOf(3)).timing().squares)
    }

    /** A pretend player, off by [wobble] beats. How many notes in a hundred end up somewhere else than he meant, and how many are left as played. */
    private fun played(pattern: List<List<Double>>, wobble: Double): Pair<Double, Double> {
        val random = Random(4)
        var wrong = 0
        var left = 0
        var all = 0
        repeat(400) {
            val meant = (pattern + pattern).flatMapIndexed { beat, parts -> parts.map { beat + it } }
            val real = meant.map { (it + random.nextGaussian() * wobble).coerceIn(it - .1, it + .1).mod(8.0) }
            val tight = heard(real, Feel.TIGHT, bars = 2)
            for (i in meant.indices) {
                all++
                val off = abs(tight[i] - meant[i]).let { minOf(it, 8 - it) }
                if (tight[i] == real[i]) left++ else if (off > .045) wrong++
            }
        }
        return 100.0 * wrong / all to 100.0 * left / all
    }

    @Test
    fun it_finds_the_rhythm_he_meant() {
        fun swung(at: Double) = listOf(listOf(0.0, at), listOf(0.0, at), listOf(0.0), listOf(0.0, at))
        fun swung16(at: Double) = listOf(listOf(0.0, at, .5, .5 + at), listOf(0.0, .5), listOf(at, .5, .5 + at), listOf(0.0, .5 + at))
        val rhythms = mapOf(
            "straight" to listOf(listOf(0.0, .25, .5, .75), listOf(0.0, .5, .75), listOf(0.0, .25, .75), listOf(.25, .5)),
            "syncopated" to listOf(listOf(0.0, .75), listOf(.5), listOf(.25, .75), listOf(.5, .75)),
            "triplets" to listOf(listOf(0.0, 1 / 3.0, 2 / 3.0), listOf(0.0, 1 / 3.0, 2 / 3.0), listOf(0.0, 2 / 3.0), listOf(1 / 3.0, 2 / 3.0)),
            "shuffle" to List(4) { listOf(0.0, 2 / 3.0) },
            "mixed" to listOf(listOf(0.0, .25, .5, .75), listOf(0.0, 1 / 3.0, 2 / 3.0), listOf(0.0, .5), listOf(0.0, 1 / 3.0, 2 / 3.0)),
            "light swing" to swung(.58), "lighter swing" to swung(.55), "light swing in 16ths" to swung16(.29),
        )
        for ((name, rhythm) in rhythms) for (wobble in listOf(.016, .03)) {
            val (wrong, left) = played(rhythm, wobble)
            println("%-22s off by %.3f: %4.1f%% wrong, %4.1f%% left as played".format(name, wobble, wrong, left))
            // A swing no bigger than twice his wobble can be taken for straight. Then a note moves by a twentieth of a beat.
            assertTrue(wrong < (if (name == "lighter swing") 13 else 9) && left < 10, "$name at $wobble: $wrong% wrong, $left% left")
        }
    }
}
