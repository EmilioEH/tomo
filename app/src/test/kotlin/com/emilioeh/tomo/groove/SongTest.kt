package com.emilioeh.tomo.groove

import com.emilioeh.tomo.ui.Page
import com.emilioeh.tomo.NoExporter
import com.emilioeh.tomo.Rig
import com.emilioeh.tomo.contracts.ExportedWav
import com.emilioeh.tomo.contracts.GrooveDoc
import com.emilioeh.tomo.contracts.GroovePart
import com.emilioeh.tomo.contracts.PcmSource
import com.emilioeh.tomo.contracts.SessionStore
import com.emilioeh.tomo.contracts.WavExporter
import com.emilioeh.tomo.fakes.InMemorySessionStore
import com.emilioeh.tomo.play.Key
import com.emilioeh.tomo.play.Scale
import com.emilioeh.tomo.Catches
import java.nio.ShortBuffer
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest

private const val A = 0
private const val B = 1
private const val C = 2
private const val D = 3

/** Letters in a row as a song, by what is heard. Each letter hits one drum on a beat of its own, so the ear can tell them apart. */
@OptIn(ExperimentalCoroutinesApi::class)
class SongTest {
    private fun test(body: suspend TestScope.() -> Unit) = runTest(UnconfinedTestDispatcher()) { body() }

    private class Shelf : WavExporter {
        var mix = FloatArray(0)
        override suspend fun export(title: String, mix: PcmSource): Result<ExportedWav> {
            val out = ShortBuffer.allocate(mix.frames * 2)
            var at = 0
            while (at < mix.frames) at += mix.read(at, out, minOf(5_000, mix.frames - at)).also { check(it > 0) }
            this.mix = FloatArray(mix.frames) { out.get(it * 2) / 32_767f }
            return Result.success(ExportedWav("content://mix", "$title.wav"))
        }
    }

    /** A hits on beat 1, B on beat 2, C on beat 3. D stays blank. */
    private fun TestScope.tomo(sessions: SessionStore = InMemorySessionStore(), exporter: WavExporter = NoExporter) =
        Rig(backgroundScope, UnconfinedTestDispatcher(testScheduler), sessions, exporter = exporter).also { tomo ->
            tomo.model.openPage(Page.ARRANGE)
            tomo.model.setBpm(120)
            tomo.model.tape.setBars(2)
            tomo.groove.openSteps(GroovePart.DRUMS)
            tomo.run(.1)
            tomo.groove.tapSquare(0, 0.0, .25)
            for (letter in listOf(B, C)) {
                tomo.groove.chooseLetter(letter)
                tomo.groove.erase()
                tomo.groove.tapSquare(0, letter.toDouble(), .25)
            }
            tomo.groove.chooseLetter(A)
            tomo.groove.close()
            tomo.run(1.0) // what he tapped in was heard, and has to be over
        }

    private val Rig.groove get() = model.groove
    private val Rig.ui get() = groove.state.value
    private fun Rig.song(vararg letters: Int) {
        groove.setSongOn(true)
        letters.forEach { assertTrue(groove.addToSong(it)) }
    }

    /** Plays until it stops by itself, or for so many rounds, and gives all of it. */
    private fun Rig.play(rounds: Double = 40.0, each: (Double) -> Unit = {}): FloatArray {
        groove.playOrPause()
        val pieces = ArrayList<FloatArray>()
        var seconds = 0.0
        while (seconds < rounds * ROUND) {
            run(.05)
            pieces += phone.heard
            seconds += phone.heard.size / 48_000.0
            each(seconds / ROUND)
            if (!tape.playing) break
        }
        repeat(5) { run(.05); pieces += phone.heard }
        val all = FloatArray(pieces.sumOf { it.size })
        var at = 0
        for (piece in pieces) { piece.copyInto(all, at); at += piece.size }
        return all
    }

    /** Which letter sounds in each round. Two hits come in each, a bar apart. */
    private fun letters(sound: FloatArray): String {
        val hits = ArrayList<Double>()
        var quietUntil = 0
        val loud = sound.maxOf { abs(it) } * .4f
        for (i in sound.indices) if (i >= quietUntil && abs(sound[i]) > loud) { hits += i / 24_000.0 + .2; quietUntil = i + 9_600 }
        val rounds = hits.groupBy { (it / 8).toInt() }
        return (0..(rounds.keys.maxOrNull() ?: -1)).joinToString("") { round ->
            val inBar = rounds[round].orEmpty().map { it.mod(4.0).toInt() }
            when {
                inBar.isEmpty() -> "-"
                inBar.distinct().size == 1 -> "ABC"[inBar[0]].toString() + if (inBar.size == 2) "" else "(${inBar.size})"
                else -> "?$inBar"
            }
        }
    }

    @Test
    fun it_plays_every_place_once_and_stops() = test {
        val tomo = tomo()
        tomo.song(A, A, B, A, C)
        val shown = LinkedHashSet<Int?>()
        assertEquals("AABAC", letters(tomo.play { shown += tomo.ui.songAt }))
        assertFalse(tomo.tape.playing)
        assertEquals(setOf(0, 1, 2, 3, 4), shown.filterNotNull().toSet())
        assertNull(tomo.ui.songAt)
        assertEquals(A, tomo.ui.letter, "ready for the next time")
        assertEquals("AABAC", letters(tomo.play()), "and once more")
    }

    @Test
    fun the_mix_is_what_play_does() = test {
        val shelf = Shelf()
        val tomo = tomo(exporter = shelf)
        tomo.song(B, B, A, C, C, A)
        val played = tomo.play()
        tomo.model.jams.mix(2, wholeSong = true)
        advanceUntilIdle()
        assertEquals("BBACCA", letters(played))
        assertEquals("BBACCA", letters(shelf.mix))
        assertEquals(6 * ROUND + .1, shelf.mix.size / 48_000.0, .001)
        assertEquals(6 * ROUND.toInt(), tomo.model.jams.secondsOfSong())
        // The last hit is as far from the first one in both, but for the blocks that a test misses with each message to the sound.
        fun ends(sound: FloatArray) = sound.maxOf { abs(it) }.let { top -> sound.indexOfFirst { abs(it) > top / 2 } to sound.indexOfLast { abs(it) > top / 2 } }
        val (a, b) = ends(played) to ends(shelf.mix)
        assertTrue(abs((a.second - a.first) - (b.second - b.first)) < 1_500, "$a and $b")
        tomo.model.jams.mix(1)
        advanceUntilIdle()
        assertEquals("B", letters(shelf.mix).dropLastWhile { it == '-' }, "just this loop")
    }

    @Test
    fun a_blank_letter_is_not_filled_by_the_song() = test {
        val tomo = tomo()
        tomo.groove.setSongOn(true)
        assertEquals(setOf(A, B, C), tomo.ui.opened)
        assertFalse(tomo.groove.addToSong(D))
        assertEquals(emptyList(), tomo.ui.song)
        assertEquals(4, tomo.groove.describe()!!.parts.first().patterns.size)
        assertTrue(tomo.groove.describe()!!.parts.first().patterns[D].takes.isEmpty())
    }

    @Test
    fun an_emptied_letter_is_a_rest_also_in_a_jam_that_is_opened() = test {
        val shelf = Shelf()
        val tomo = tomo(exporter = shelf)
        tomo.groove.chooseLetter(D)
        tomo.groove.openSteps(GroovePart.DRUMS)
        tomo.groove.erase()
        tomo.groove.close()
        tomo.song(A, D, B, D, C)
        assertEquals("A-B-C", letters(tomo.play()))
        tomo.groove.load(tomo.groove.describe())
        assertFalse(tomo.ui.songOn, "a jam opens as a loop")
        assertEquals(listOf(A, D, B, D, C), tomo.ui.song)
        assertTrue(D in tomo.ui.opened)
        tomo.groove.setSongOn(true)
        assertEquals("A-B-C", letters(tomo.play()))
        tomo.model.jams.mix(1, wholeSong = true)
        advanceUntilIdle()
        assertEquals("A-B-C", letters(shelf.mix))
    }

    @Test
    fun without_song_a_letter_goes_round_as_before() = test {
        val tomo = tomo()
        tomo.song(A, B)
        tomo.groove.setSongOn(false)
        assertEquals("AAA", letters(tomo.play(3.0)).take(3))
        assertTrue(tomo.tape.playing)
    }

    @Test
    fun places_come_and_go_while_it_plays() = test {
        val tomo = tomo()
        tomo.song(A, B, C)
        var step = 0
        fun at(now: Double, rounds: Double, number: Int, what: () -> Unit) { if (step == number && now >= rounds) { step++; what() } }
        val heard = letters(tomo.play { now ->
            at(now, .5, 0) { tomo.groove.takeOutOfSong(1) } // B was next
            at(now, 1.5, 1) { tomo.groove.addToSong(B); assertEquals(1, tomo.ui.songAt) } // C is heard and was the last one
            at(now, 2.5, 2) { tomo.groove.takeOutOfSong(2); assertNull(tomo.ui.songAt) } // what he hears, and it is the end
        })
        assertEquals("ACB", heard)
        assertEquals(listOf(A, C), tomo.ui.song)
        assertEquals("AC", letters(tomo.play()))
    }

    @Test
    fun a_place_before_the_one_he_hears_changes_nothing_that_comes() = test {
        val tomo = tomo()
        tomo.song(A, B, C, A)
        var done = false
        val heard = letters(tomo.play { if (!done && it >= 1.5) { done = true; tomo.groove.takeOutOfSong(0); assertEquals(0, tomo.ui.songAt) } })
        assertEquals("ABCA", heard)
    }

    @Test
    fun the_last_place_taken_out_in_the_last_moment_never_plays_on_past_the_end() = test {
        for (late in listOf(.5, .9, .97, .99, 1.0, 1.01, 1.05)) {
            val tomo = tomo()
            tomo.song(A, B)
            var done = false
            val heard = letters(tomo.play(12.0) { if (!done && it >= late) { done = true; tomo.groove.takeOutOfSong(tomo.ui.song.lastIndex) } })
            assertTrue(heard == "A" || heard == "AB", "$late: $heard")
            assertFalse(tomo.tape.playing)
        }
    }

    @Test
    fun an_emptied_song_goes_round_until_he_stops_it() = test {
        val tomo = tomo()
        tomo.song(A, B)
        var done = false
        tomo.play(4.0) { if (!done && it >= 1.5) { done = true; tomo.groove.takeOutOfSong(0); tomo.groove.takeOutOfSong(0) } }
        assertTrue(tomo.tape.playing)
        assertEquals(B, tomo.ui.letter)
    }

    @Test
    fun turned_on_while_it_plays_it_begins_at_the_next_bar_1() = test {
        val tomo = tomo()
        tomo.song(B, C)
        tomo.groove.setSongOn(false)
        tomo.groove.chooseLetter(A)
        var done = false
        assertEquals("ABC", letters(tomo.play { if (!done && it >= .5) { done = true; tomo.groove.setSongOn(true) } }))
        assertFalse(tomo.tape.playing)
    }

    @Test
    fun turned_off_while_it_plays_the_letter_goes_round() = test {
        val tomo = tomo()
        tomo.song(A, B)
        var done = false
        assertEquals("ABBBB", letters(tomo.play(5.0) { if (!done && it >= 1.5) { done = true; tomo.groove.setSongOn(false) } }).take(5))
    }

    @Test
    fun new_notes_a_new_key_and_a_new_tempo_reach_the_place_that_waits() = test {
        val tomo = tomo()
        tomo.song(A, A, B)
        var step = 0
        tomo.groove.openSteps(GroovePart.DRUMS)
        val heard = letters(tomo.play { now ->
            // From beat 1 to beat 3, for this round and for the same letter that waits.
            if (step == 0 && now >= .6) { step++; tomo.groove.remove(tomo.ui.of(GroovePart.DRUMS).timing.notes.single().at); tomo.groove.tapSquare(0, 2.0, .25) }
            if (step == 1 && now >= 1.6) { step++; tomo.model.play.setKey(Key(2, Scale.MINOR)); tomo.groove.setSwing(.7) }
        })
        assertEquals("CB", heard.takeLast(2), heard)
        assertFalse(tomo.tape.playing)

        val other = tomo()
        other.song(A, B)
        var done = false
        var stopped = 0.0
        other.play { if (!done && it >= .5) { done = true; other.model.setBpm(150) }; stopped = it }
        assertEquals(.5 + 1.5 * 120 / 150, stopped, .1)
    }

    @Test
    fun another_length_moves_the_next_bar_1() = test {
        val tomo = tomo()
        tomo.song(A, B)
        var done = false
        var stopped = 0.0
        tomo.play { if (!done && it >= .5) { done = true; tomo.model.tape.setBars(4) }; stopped = it }
        assertEquals(4.0, stopped, .1)
        assertFalse(tomo.tape.playing)
    }

    @Test
    fun nothing_is_recorded_while_song_is_on() = test {
        val tomo = tomo()
        tomo.song(A, B)
        tomo.model.record(Catches.NOTES, tomo.phone.nanos)
        tomo.groove.record(tomo.phone.nanos)
        assertFalse(tomo.groove.isRecording)
        assertTrue("Tap a part on Arrange to record" in tomo.model.ui.value.message.orEmpty())
        tomo.model.record(Catches.BOTH, tomo.phone.nanos)
        assertTrue(tomo.model.sound.moves.state.value.recording, "sliders are fine")
        assertFalse(tomo.groove.isRecording)
        tomo.model.record(Catches.BOTH, tomo.phone.nanos)

        // A take that goes on ends, and is kept in the letter it was played in.
        tomo.groove.setSongOn(false)
        tomo.run(.2)
        tomo.groove.choose(GroovePart.BASS)
        tomo.groove.record(tomo.phone.nanos)
        tomo.run(.3)
        tomo.groove.padDown(1, 1, tomo.phone.nanos)
        tomo.run(.2)
        tomo.groove.padUp(1, tomo.phone.nanos)
        val letter = tomo.ui.letter
        tomo.groove.setSongOn(true)
        assertFalse(tomo.groove.isRecording)
        val doc = assertNotNull(tomo.groove.describe())
        assertEquals(listOf(letter), doc.parts.first { it.part == GroovePart.BASS }.patterns.withIndex().filter { it.value.takes.isNotEmpty() }.map { it.index })
    }

    @Test
    fun a_recorded_loop_goes_on_through_the_whole_song() = test {
        val tomo = tomo()
        tomo.groove.erase() // under A
        tomo.recordLoop(GroovePart.LEAD.ordinal)
        tomo.model.tape.pause()
        tomo.run(.3)
        tomo.song(A, B)
        val sound = tomo.play()
        fun loud(from: Double, to: Double) = (from * ROUND * 48_000).toInt().let { sound.copyOfRange(it, minOf(sound.size, (to * ROUND * 48_000).toInt())).maxOf { v -> abs(v) } }
        assertTrue(loud(0.0, .9) > .02 && loud(1.0, 1.9) > .02)
        assertFalse(tomo.tape.playing)
    }

    @Test
    fun bad_numbers_and_too_many_places_are_left_out_when_a_jam_opens() = test {
        val tomo = tomo()
        val doc = assertNotNull(tomo.groove.describe())
        tomo.groove.load(doc.copy(song = listOf(9, 0, -1, 1, 4)))
        assertEquals(listOf(0, 1), tomo.ui.song)
        tomo.groove.load(doc.copy(song = List(50) { it % 3 }))
        assertEquals(MOST_PLACES, tomo.ui.song.size)
        tomo.groove.setSongOn(true)
        assertFalse(tomo.groove.addToSong(A), "it is full")
        tomo.groove.load(null)
        assertEquals(emptyList(), tomo.ui.song)
        tomo.groove.load(GrooveDoc(song = listOf(2)))
        assertNotNull(tomo.groove.describe(), "a song alone is worth keeping")
    }

    private companion object {
        /** Two bars at 120. */
        const val ROUND = 4.0
    }
}
