package com.emilioeh.tomo.groove

import com.emilioeh.tomo.Rig
import com.emilioeh.tomo.audio.groove.swings
import com.emilioeh.tomo.contracts.Chord
import com.emilioeh.tomo.contracts.ChordStep
import com.emilioeh.tomo.contracts.GrooveNote
import com.emilioeh.tomo.contracts.GroovePart
import com.emilioeh.tomo.contracts.GroovePattern
import com.emilioeh.tomo.play.Key
import com.emilioeh.tomo.play.Scale
import com.emilioeh.tomo.play.chordIn
import com.emilioeh.tomo.play.feelingsOf
import com.emilioeh.tomo.play.isRich
import com.emilioeh.tomo.play.progressionsOf
import com.emilioeh.tomo.play.scaleIn
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest

/** What "Try an idea" makes of a progression. */
@OptIn(ExperimentalCoroutinesApi::class)
class ChordIdeasTest {
    private class Over(val name: String, val follow: Follow, val style: Style, val key: Key)

    private fun over(steps: List<ChordStep>, key: Key, bars: Int) = Follow(steps.map { it.chordIn(key) }, chordsOf(key), key.jam, bars, steps)

    /** Every progression in every key, in songs of four bars and of two. */
    private val every = Scale.entries.flatMap { scale -> List(12) { Key(it, scale) } }.flatMap { key ->
        listOf(2, 4, 8).flatMap { bars ->
            progressionsOf(key.scale).map { Over("${it.name} in ${key.name}, $bars bars", Follow(it.pads.map(chordsOf(key)::get), chordsOf(key), key.jam, bars), Style.POP, key) } +
                feelingsOf(key.scale).map { Over("${it.name} in ${key.name}, $bars bars", over(it.steps, key, bars), Style.of(it.steps), key) }
        }
    }
    private val tuned = listOf(GroovePart.BASS, GroovePart.RHYTHM, GroovePart.LEAD)

    private fun each(kinds: List<GroovePart> = tuned, look: Over.(GroovePart, GroovePattern, String) -> Unit) = every.forEach { over ->
        for (kind in kinds) chordIdeas(kind, over.follow, over.style)?.forEachIndexed { i, idea -> over.look(kind, idea, "$kind ${i + 1} over ${over.name}") }
    }

    private val GroovePattern.notes get() = takes.single().notes
    private fun Over.pitch(note: GrooveNote) = key.jam.note(note.place!!)
    private fun Over.above(note: GrooveNote, chord: Chord) = (pitch(note) - chord.root).mod(12)

    @Test
    fun there_are_four_for_each_and_no_two_are_the_same() = every.forEach { over ->
        for (kind in tuned) assertEquals(4, chordIdeas(kind, over.follow, over.style)!!.toSet().size, "$kind over ${over.name}")
        chordIdeas(GroovePart.DRUMS, over.follow, over.style)?.let { assertEquals(4, it.toSet().size) }
    }

    @Test
    fun notes_lie_in_the_song_and_where_the_part_plays() = each(tuned + GroovePart.DRUMS) { kind, idea, name ->
        assertTrue(idea.bars in listOf(2, 4) && idea.bars <= follow.loopBars, name)
        for (note in idea.notes) {
            assertTrue(note.beat >= 0 && note.beat < idea.bars * 4 && note.beats > 0 && note.velocity in 20..127, "$name: $note")
            if (kind == GroovePart.BASS) assertTrue(pitch(note) in 31..64, "$name: ${pitch(note)}")
            if (kind == GroovePart.LEAD) assertTrue(pitch(note) in 60..84, "$name: ${pitch(note)}")
        }
        val beats = idea.notes.groupBy { it.beat to it.drum }
        assertTrue(beats.values.all { it.size == 1 }, "$name: two at once")
        if (kind != GroovePart.DRUMS) idea.notes.zipWithNext().forEach { (a, b) -> assertTrue(a.beat + a.beats <= b.beat + 1e-9, "$name: $a runs into $b") }
    }

    @Test
    fun rhythm_plays_those_very_chords_and_all_of_them() = each(listOf(GroovePart.RHYTHM)) { _, idea, name ->
        val played = idea.notes.map { Chord(pitch(it).mod(12), it.chord!!) }
        idea.notes.zip(played).forEach { (note, chord) -> assertEquals(follow.on(note.beat), chord, name) }
        assertEquals(follow.chords.toSet(), played.toSet(), name)
    }

    @Test
    fun bass_starts_each_chord_on_its_own_note() = each(listOf(GroovePart.BASS)) { _, idea, name ->
        val chords = List(idea.bars * 4) { follow.on(it.toDouble()) }
        chords.forEachIndexed { beat, chord ->
            if (beat != 0 && chords[beat - 1] == chord) return@forEachIndexed
            assertEquals(chord.root, pitch(idea.notes.first { it.beat == beat.toDouble() }).mod(12), "$name, beat $beat")
        }
        // Between the roots only steps into the next one may leave what goes with the chord.
        val strange = idea.notes.filter { above(it, follow.on(it.beat)) !in follow.on(it.beat).scaleIn(key) }
        assertTrue(strange.all { note -> (note.beat % 4).let { it in 1.0..1.5 || it in 3.0..3.5 || it % 1 == .5 || it % 1 == 0.0 } && style != Style.POP }, "$name: $strange")
        for (note in strange) {
            val next = idea.notes[(idea.notes.indexOf(note) + 1) % idea.notes.size]
            assertTrue((pitch(next) - pitch(note)).mod(12) in setOf(1, 11), "$name: $note does not lead to $next")
        }
    }

    @Test
    fun a_lead_goes_with_the_chords_and_its_long_notes_are_theirs() = each(listOf(GroovePart.LEAD)) { _, idea, name ->
        for (note in idea.notes) {
            val chord = follow.on(note.beat)
            assertTrue(above(note, chord) in chord.scaleIn(key).toSet() + chord.quality.steps.map { it % 12 }, "$name: $note over $chord")
            if (note.beats >= 1) assertTrue(above(note, chord) in chord.quality.steps.map { it % 12 }, "$name: $note over $chord")
        }
        val leaps = (idea.notes + idea.notes.first()).zipWithNext { a, b -> kotlin.math.abs(pitch(a) - pitch(b)) }
        assertTrue(leaps.all { it <= 19 }, "$name: $leaps")
    }

    @Test
    fun it_sounds_as_made_when_tracks_follow_and_goes_along_with_other_chords() {
        val others = every.filter { it.follow.loopBars == 4 }.groupBy { it.key }.mapValues { (_, all) -> listOf(all[0], all[8], all[14], all[20]) }
        each { kind, idea, name ->
            val long = maxOf(idea.bars, minOf(4, follow.loopBars))
            assertEquals(long, idea.bars, name)
            assertEquals(idea, idea.following(kind, follow, emptyList(), 16), "$name: following the chords it is made of changes nothing")
            if (follow.loopBars != 4 || key.root % 5 != 0) return@each
            for (new in others.getValue(key)) {
                val moved = idea.following(kind, new.follow, emptyList(), 16)
                for ((was, note) in idea.notes.zip(moved.notes)) {
                    val chord = new.follow.on(note.beat)
                    if (kind == GroovePart.RHYTHM) assertEquals(chord.root, above(note, Chord(0, chord.quality)), "$name to ${new.name}")
                    if (kind == GroovePart.BASS && above(was, follow.on(was.beat)) == 0) assertEquals(0, above(note, chord), "$name to ${new.name}")
                }
            }
        }
    }

    // ---- in the app

    private class All(scope: TestScope) {
        val rig = Rig(scope.backgroundScope, UnconfinedTestDispatcher(scope.testScheduler))
        val groove = rig.model.groove
        val ui get() = groove.state.value
        fun idea(part: GroovePart): GroovePattern { groove.choose(part); groove.tryIdea(); return ui.of(part).book.now }
        fun names(part: GroovePart, heard: Boolean = false) = (if (heard) ui.heard(part) else ui.of(part)).timing.notes.sortedBy { it.beat }.map { it.beat to ui.key.nameOf(ui.key.jam.note(it.note.place!!)) }
    }

    private fun test(body: suspend All.() -> Unit) = runTest(UnconfinedTestDispatcher()) { All(this).body() }
    private fun named(name: String) = Scale.entries.flatMap(::feelingsOf).single { it.name == name }.steps

    @Test
    fun a_crooked_one_makes_the_bass_walk_and_everything_swing() = test {
        groove.setFeeling(named("Crooked stairs"))
        val bass = idea(GroovePart.BASS)
        assertEquals(4, bass.bars)
        assertEquals(listOf("C", "E", "G"), names(GroovePart.BASS).take(3).map { it.second })
        assertEquals("F", names(GroovePart.BASS)[4].second)
        for (part in listOf(GroovePart.BASS, GroovePart.RHYTHM, GroovePart.LEAD, GroovePart.DRUMS)) assertTrue(idea(part).swings, "$part")
        val offBeat = ui.of(GroovePart.DRUMS).timing.notes.first { it.note.beat == 1.5 }
        assertEquals(1 + ui.swing, offBeat.beat, 1e-9)
        assertTrue(ui.of(GroovePart.DRUMS).book.now.takes.single().run { on.isEmpty() && over.isEmpty() })
    }

    @Test
    fun following_on_or_off_is_the_same_until_the_chords_change() = test {
        groove.setFeeling(named("Seaside"))
        for (part in tuned) {
            idea(part)
            val made = names(part)
            groove.setFollows(true)
            assertEquals(made, names(part, heard = true), "$part")
            groove.setFeeling(named("Rain on glass"))
            assertNotEquals(made, names(part, heard = true), "$part")
            groove.setFeeling(named("Seaside"))
            assertEquals(made, names(part, heard = true), "$part")
            groove.setFollows(false)
        }
    }

    @Test
    fun another_progression_gives_other_ideas_and_its_own_feel() = test {
        groove.setFeeling(named("Tipsy"))
        assertTrue(idea(GroovePart.RHYTHM).swings)
        groove.setProgression(listOf(1, 2, 5, 0))
        assertFalse(idea(GroovePart.RHYTHM).swings, "the swing came with the jazz")
        assertTrue(ui.of(GroovePart.RHYTHM).book.now.takes.single().notes.none { it.chord!!.isRich })
        groove.undo()
        assertFalse(ui.of(GroovePart.RHYTHM).hasNotes, "one way back past all of them")
    }

    @Test
    fun what_comes_to_a_song_that_swings_swings_too() = test {
        idea(GroovePart.DRUMS)
        assertFalse(idea(GroovePart.BASS).swings)
        groove.letSwing(GroovePart.DRUMS, true)
        groove.letSwing(GroovePart.BASS, true)
        assertTrue(idea(GroovePart.LEAD).swings)
    }

    @Test
    fun without_a_progression_they_are_what_they_were() = test {
        assertEquals(ideasFor(GroovePart.BASS, ui.key)[0], idea(GroovePart.BASS))
        assertEquals(ideasFor(GroovePart.DRUMS, ui.key)[0], idea(GroovePart.DRUMS))
        assertTrue(ui.of(GroovePart.BASS).book.now.takes.single().run { on.isEmpty() && over.isEmpty() })
    }

    @Test
    fun one_that_he_changed_keeps_its_feel() {
        val changed = named("Strut").toMutableList().also { it[1] = it[1].copy(up = 7) }
        assertEquals(Style.FUNK, Style.of(changed))
        assertEquals(Style.POP, Style.of(emptyList()))
    }
}
