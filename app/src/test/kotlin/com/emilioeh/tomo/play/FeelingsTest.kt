package com.emilioeh.tomo.play

import com.emilioeh.tomo.Rig
import com.emilioeh.tomo.audio.groove.midiNotes
import com.emilioeh.tomo.contracts.Chord
import com.emilioeh.tomo.contracts.ChordQuality
import com.emilioeh.tomo.contracts.ChordStep
import com.emilioeh.tomo.contracts.FirmwareId
import com.emilioeh.tomo.contracts.GrooveNote
import com.emilioeh.tomo.contracts.GroovePart
import com.emilioeh.tomo.contracts.GrooveTake
import com.emilioeh.tomo.contracts.LoadedSession
import com.emilioeh.tomo.contracts.PartPlayer
import com.emilioeh.tomo.fakes.InMemorySessionStore
import com.emilioeh.tomo.groove.Follow
import com.emilioeh.tomo.groove.chordsOf
import com.emilioeh.tomo.groove.jam
import com.emilioeh.tomo.groove.shown
import com.emilioeh.tomo.groove.string
import com.emilioeh.tomo.profiles.Profiles
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest

/** The progressions that may leave the key: what they are, what lies on the pads, and what goes along with them. */
@OptIn(ExperimentalCoroutinesApi::class)
class FeelingsTest {
    private class All(val scope: TestScope, firmware: FirmwareId? = null) {
        val store = InMemorySessionStore()
        val rig = Rig(scope.backgroundScope, UnconfinedTestDispatcher(scope.testScheduler), sessions = store, firmware = firmware)
        val model = rig.model
        val groove = model.groove
        val ui get() = groove.state.value
        val names get() = ui.progressionChords.map { it.name }
        fun later() = scope.testScheduler.advanceTimeBy(5_000)
        fun tap(pad: Int) { groove.padDown(1, pad, rig.phone.nanos); groove.padUp(1, rig.phone.nanos) }
        fun heard(part: GroovePart) = ui.heard(part).timing.notes.sortedBy { it.beat }.map { it.beat to it.note }
        val bass get() = heard(GroovePart.BASS).map { (beat, note) -> beat to ui.key.nameOf(ui.key.jam.note(note.place!!)) }
        val rhythm get() = heard(GroovePart.RHYTHM).map { (beat, note) -> beat to Chord(ui.key.jam.note(note.place!!).mod(12), note.chord!!).name }
    }

    private fun test(body: suspend All.() -> Unit) = runTest(UnconfinedTestDispatcher()) { All(this).body() }
    private fun named(name: String) = Scale.entries.flatMap(::feelingsOf).single { it.name == name }.steps
    private val every = Scale.entries.flatMap { scale -> feelingsOf(scale).flatMap { one -> List(12) { one to Key(it, scale) } } }

    @Test
    fun each_is_four_bars_and_fits_on_eight_pads() {
        val all = Scale.entries.flatMap(::feelingsOf)
        for (one in all) {
            assertEquals(one.steps, one.steps.sane(), one.name)
            assertTrue(one.steps.all { it.quality.isRich && it.beats in setOf(2, 4) }, one.name)
            assertTrue(one.steps.zipWithNext().all { (a, b) -> a.up != b.up || a.quality != b.quality }, "${one.name}: a chord that stays is one chord")
        }
        assertEquals(all.size, all.map { it.steps }.toSet().size)
        assertEquals(all.size + 16, (all.map { it.name } + Scale.entries.flatMap(::progressionsOf).map { it.name }).toSet().size)
        for ((a, b) in feelingsOf(Scale.MAJOR).zip(feelingsOf(Scale.MINOR))) assertEquals(a.mood, b.mood, "${a.name} and ${b.name} are partners")
        assertTrue(all.count { it.mood.jazz } > all.size / 2)
        // He never has to read them to know them.
        assertTrue(all.all { it.line.length <= 46 && it.line.none(Char::isDigit) })
    }

    @Test
    fun its_chords_lie_on_the_pads_in_their_order_in_every_key() {
        for ((one, key) in every) {
            val pads = padsFor(one.steps, key)
            val chords = one.steps.map { it.chordIn(key) }
            assertEquals(MOST_STEPS, pads.toSet().size, "${one.name} in ${key.name}")
            assertEquals(chords.distinct(), pads.take(chords.distinct().size), "${one.name} in ${key.name}")
            // The others go with the key.
            val others = pads.drop(chords.distinct().size)
            assertTrue(others.all { it.quality.isRich } && others.map { it.root }.none { root -> chords.any { it.root == root } })
        }
    }

    /** From each chord to the next, also from the last one to the first, the fingers move only a little: it never jumps. */
    @Test
    fun the_hand_moves_in_small_steps() {
        for ((one, key) in every) {
            val hands = one.steps.map { it.chordIn(key).midiNotes().drop(1).sorted() }
            val steps = hands.indices.map { i -> hands[i].zip(hands[(i + 1) % hands.size]).map { (a, b) -> abs(a - b) }.average() }
            assertTrue(steps.average() < 6 && steps.max() < 9, "${one.name} in ${key.name}: $steps")
        }
    }

    @Test
    fun the_strings_fit_each_chord_and_do_not_growl() {
        for ((one, key) in every) for (step in one.steps) {
            val chord = step.chordIn(key)
            for (kind in listOf(GroovePart.BASS, GroovePart.RHYTHM, GroovePart.LEAD)) {
                val strings = List(12) { chord.string(kind, it) }
                assertTrue(strings.all { (it - chord.root).mod(12) in chord.quality.steps } && strings == strings.sorted() && strings.toSet().size == 12)
                assertTrue(strings.zipWithNext().none { (a, b) -> b < 52 && b - a < 2 }, "${chord.name} $strings")
            }
        }
        // The plain ones are as they were.
        assertEquals(listOf(40, 43, 48, 52), List(4) { Chord(0, ChordQuality.MAJOR).string(GroovePart.RHYTHM, it) })
    }

    @Test
    fun it_goes_from_major_to_minor_and_back() = test {
        for ((i, one) in feelingsOf(Scale.MAJOR).withIndex()) {
            groove.setFeeling(one.steps)
            model.play.setKey(Key(3, Scale.MAJOR))
            assertEquals(one.steps, ui.feeling, "another key leaves it what it is")
            model.play.setKey(Key(3, Scale.MINOR))
            assertEquals(feelingsOf(Scale.MINOR)[i].name, ui.progressionWord)
            model.play.setKey(Key(0, Scale.MAJOR))
            assertEquals(one.name, ui.progressionWord)
        }
        val his = named("Strut").toMutableList().also { it[0] = it[0].copy(up = 5) }
        groove.setFeeling(his)
        model.play.setKey(Key(0, Scale.MINOR))
        model.play.setKey(Key(0, Scale.MAJOR))
        assertEquals(his, ui.feeling)
        assertEquals("Your own", ui.progressionWord)
    }

    @Test
    fun the_lights_know_how_long_each_lasts_and_go_along_with_his_fingers() = test {
        val stairs = named("Crooked stairs") // 4 4 2 2 2 2
        assertEquals(listOf(0, 0, 1, 2, 3, 4, 5, 0), listOf(0.0, 3.9, 4.0, 8.0, 10.0, 12.0, 15.9, 16.0).map { stepOnBeat(it, stairs, 4) })
        assertEquals(listOf(0, 1, 2, 5, 0), listOf(16.0, 20.0, 24.0, 31.0, 32.0).map { stepOnBeat(it, stairs, 8) }, "twice in eight bars")
        assertEquals(listOf(0, 1, 2, 3, 4, 5, 0), listOf(1.9, 2.0, 4.0, 5.0, 6.0, 7.0, 8.0).map { stepOnBeat(it, stairs, 2) }, "a beat each in two bars, and none is left out")
        assertEquals(0, stepOnBeat(-1.0, stairs, 4))
        groove.choose(GroovePart.RHYTHM)
        groove.setFeeling(named("Street lamp")) // Dm9 G13 Dm9 G13 Fm9 Bb13 Ebmaj9 A7alt
        assertEquals(listOf("Dm9", "G13", "Fm9", "Bb13", "Ebmaj9", "A7alt"), groove.pads().map { it.label }.take(6))
        assertEquals(listOf(0, 1, 0, 1, 2, 3, 4, 5), ui.progressionPads)
        for ((pad, at) in listOf(0 to 0, 1 to 1, 0 to 2, 1 to 3, 2 to 4, 6 to 4, 3 to 5, 4 to 6, 5 to 7, 0 to 0)) {
            tap(pad)
            assertEquals(at, ui.progressionAt, "pad $pad")
        }
        assertEquals("Fm9", groove.stringChord(8.5).name)
    }

    @Test
    fun a_short_jam_becomes_four_bars_and_a_long_one_stays() = test {
        model.tape.setBars(2)
        rig.run(.1)
        groove.setFeeling(named("Tipsy"))
        rig.run(.1)
        assertEquals(4, ui.loopBars)
        model.tape.setBars(8)
        rig.run(.1)
        groove.setFeeling(named("Seaside"))
        rig.run(.1)
        assertEquals(8, ui.loopBars)
    }

    @Test
    fun only_one_kind_is_there_at_a_time_and_nonsense_is_none() = test {
        groove.setProgression(listOf(1, 2, 5, 0))
        groove.setFeeling(named("Smoke"))
        assertTrue(ui.progression.isEmpty())
        groove.setFollows(true)
        assertTrue(ui.follows && ui.feeling == named("Smoke"))
        groove.setProgression(listOf(1, 2, 5, 0))
        assertTrue(ui.feeling.isEmpty() && ui.follows)
        assertEquals(chordsOf(ui.key), ui.padChords, "and the pads are as always")
        val good = ChordStep(0, ChordQuality.THIRTEENTH, 4)
        for (bad in listOf(List(9) { good.copy(beats = if (it == 0) 0 else 2) }, List(3) { good }, List(4) { good.copy(up = 12) }, listOf(good.copy(beats = 20), good.copy(beats = -4)))) {
            groove.setFeeling(bad)
            assertTrue(!ui.hasChords && !ui.follows)
        }
    }

    // ---- tracks that follow

    private fun follow(steps: List<ChordStep>, key: Key, bars: Int = 4) = Follow(steps.map { it.chordIn(key) }, chordsOf(key), key.jam, bars, steps)

    @Test
    fun the_third_stays_the_third_and_there_and_back_is_the_same_note() {
        for (scale in Scale.entries) for (root in listOf(0, 4, 7, 11)) {
            val key = Key(root, scale)
            val chords = feelingsOf(scale).flatMap { it.steps }.map { it.chordIn(key) }.distinct()
            for (from in chords) for (to in chords) {
                val old = from.scaleIn(key)
                val new = to.scaleIn(key)
                assertTrue(old.toList().zipWithNext().all { (a, b) -> a < b } && old.last() < 12, from.name)
                for (i in 0..6) {
                    val note = 48 + from.root + old[i]
                    val moved = movedOver(note, from, key, to, key)
                    assertEquals(new[i], (moved - to.root).mod(12), "${from.name} to ${to.name}")
                    assertEquals(note, movedOver(moved, to, key, from, key), "${from.name} to ${to.name} and back")
                    assertTrue(abs(moved - note) <= 9, "${from.name} to ${to.name}: $note $moved")
                }
            }
        }
    }

    /** Root, third, fifth and seventh of a line in C are those of every chord of every progression, in every key. */
    @Test
    fun a_line_over_the_first_chord_fits_all_of_them() {
        for ((one, key) in every) {
            val follow = follow(one.steps, key)
            val first = follow.chords.first()
            val under = follow.under(0)
            for (place in listOf(0, 2, 4, 6)) {
                val note = GrooveNote(.0, .5, place = key.jam.place(36 + first.root + first.scaleIn(key)[place]))
                val take = GrooveTake(listOf(note), over = under.over, overMinor = under.minor)
                var beat = .0
                for (step in one.steps) {
                    val chord = step.chordIn(key)
                    val heard = (key.jam.note(follow.fitted(take, note, beat) { 0 }.place!!) - chord.root).mod(12)
                    assertEquals(chord.scaleIn(key)[place], heard, "${one.name} in ${key.name}, ${chord.name}")
                    if (place == 0) assertEquals(0, heard)
                    beat += step.beats
                }
            }
        }
    }

    @Test
    fun a_bass_line_and_chords_of_one_bar_go_along() = test {
        groove.setFeeling(named("Street lamp"))
        groove.openSteps(GroovePart.BASS)
        groove.tapSquare(1, .0, .25) // D, the root of Dm9
        groove.tapSquare(3, 1.0, .25) // F, its third
        groove.openSteps(GroovePart.RHYTHM)
        assertEquals("Dm9", groove.lanes()[0].label)
        groove.tapSquare(0, .5, .25)
        assertEquals(listOf(.0 to "D", 1.0 to "F"), bass)
        groove.setFollows(true)
        assertEquals(listOf("D", "F", "D", "F", "F", "G#", "D#", "G"), bass.map { it.second })
        assertEquals(listOf("Dm9", "Dm9", "Fm9", "Ebmaj9"), rhythm.map { it.second })
        groove.setProgression(listOf(1, 2, 5, 0)) // and over plain ones: C G Am F
        assertEquals(listOf("C", "E", "G", "B", "A", "C", "F", "A"), bass.map { it.second })
        assertEquals(listOf("C", "G", "Am", "F"), rhythm.map { it.second })
        groove.setProgression(emptyList())
        assertEquals(listOf("D", "F"), bass.map { it.second }, "without any it is what he put in")
    }

    /** The other way round: what he played over plain chords goes along with these. */
    @Test
    fun a_take_from_plain_chords_goes_along_too() = test {
        groove.setProgression(listOf(1, 2, 5, 0)) // C G Am F
        groove.openSteps(GroovePart.BASS)
        groove.setBars(4)
        for ((lane, beat) in listOf(0 to .0, 4 to 4.0, 5 to 8.0, 5 to 12.0)) groove.tapSquare(lane, beat, .25) // root, root, root, third
        groove.openSteps(GroovePart.RHYTHM)
        groove.tapSquare(1, 2.0, .25) // C
        groove.setFeeling(named("Rain on glass")) // Em11 Gm11 Bbmaj7#11 G9sus
        groove.setFollows(true)
        assertEquals(listOf("E", "G", "A#", "A#"), bass.map { it.second })
        assertEquals(listOf(2.0 to "Em11", 6.0 to "Gm11", 10.0 to "Bbmaj7#11", 14.0 to "G9sus"), rhythm)
        groove.setProgression(listOf(1, 2, 5, 0))
        assertEquals(listOf("C", "G", "A", "A"), bass.map { it.second }, "and back to the notes he tapped")
    }

    @Test
    fun what_was_there_before_any_chords_goes_along() = test {
        groove.openSteps(GroovePart.BASS)
        groove.tapSquare(0, .0, .25) // C
        groove.openSteps(GroovePart.RHYTHM)
        groove.tapSquare(1, .5, .25) // C
        groove.setFeeling(named("Slow tide")) // C9sus Ab9sus Bb9sus Ebmaj9 G9sus
        groove.setFollows(true)
        assertEquals(listOf("C", "G#", "A#", "D#"), bass.map { it.second })
        assertEquals(listOf("C9sus", "Ab9sus", "Bb9sus", "Ebmaj9"), rhythm.map { it.second })
    }

    @Test
    fun what_he_played_over_them_stays_as_it_was_and_changes_with_the_key() = test {
        groove.setFeeling(named("Stubborn"))
        groove.choose(GroovePart.LEAD)
        groove.setAllNotes(true)
        groove.record(rig.phone.nanos)
        rig.run(rig.barSeconds + .3)
        for (string in listOf(0, 3, 5, 2, 4, 6, 1, 7)) {
            groove.strum(3, string, rig.phone.nanos)
            rig.run(.35)
            groove.stringUp(3, rig.phone.nanos)
            rig.run(rig.barSeconds / 2 - .35)
        }
        groove.endTake()
        val played = heard(GroovePart.LEAD)
        assertEquals(8, played.size)
        assertEquals(16, ui.of(GroovePart.LEAD).book.now.takes.single().over.sumOf { it.beats })
        groove.setFollows(true)
        assertEquals(played, heard(GroovePart.LEAD))
        model.play.setKey(Key(5, Scale.MINOR))
        val minor = heard(GroovePart.LEAD)
        assertTrue(minor != played)
        fun fits(beat: Double, note: GrooveNote, key: Key, feeling: List<ChordStep>) = feeling[stepOnBeat(beat + .3, feeling, 4)].chordIn(key).let { chord ->
            (key.jam.note(note.place!!) - chord.root).mod(12) in chord.scaleIn(key)
        }
        val (one, other) = feelingsOf(Scale.MAJOR).zip(feelingsOf(Scale.MINOR)).single { it.first.name == "Stubborn" }
        // What fits still fits.
        for (i in played.indices) if (fits(played[i].first, played[i].second, Key(0, Scale.MAJOR), one.steps)) assertTrue(fits(minor[i].first, minor[i].second, ui.key, other.steps), "${minor[i]}")
        model.play.setKey(Key(0, Scale.MAJOR))
        assertEquals(played, heard(GroovePart.LEAD), "major again, and each note is back")
    }

    @Test
    fun chords_of_the_key_change_with_it_and_come_back() = test {
        groove.setFeeling(named("Quick feet"))
        groove.openSteps(GroovePart.RHYTHM)
        val lanes = groove.lanes().map { it.label }
        groove.setBars(2)
        groove.tapSquare(lanes.indexOf("Cmaj9"), .0, .25)
        groove.tapSquare(lanes.indexOf("G13"), 4.0, .25)
        assertEquals(listOf("Cmaj9", "G13"), rhythm.map { it.second })
        model.play.setKey(Key(0, Scale.MINOR))
        assertEquals(listOf("Cm9", "G7alt"), rhythm.map { it.second })
        model.play.setKey(Key(0, Scale.MAJOR))
        assertEquals(listOf("Cmaj9", "G13"), rhythm.map { it.second })
    }

    @Test
    fun a_flavor_keeps_a_rich_chord_what_it_is() {
        fun Chord.all() = Flavor.entries.map { copy(quality = quality.with(it)).name }
        assertEquals(listOf("Csus", "C6/9", "Cmaj7", "Cmaj9"), Chord(0, ChordQuality.MAJOR_SHARP_ELEVENTH).all())
        assertEquals(listOf("G9sus", "G13", "G7", "G9"), Chord(7, ChordQuality.ALTERED).all())
        assertEquals(listOf("D9sus", "Dm6/9", "Dm7", "Dm9"), Chord(2, ChordQuality.MINOR_ELEVENTH).all())
        assertEquals(listOf("B9sus", "Bdim7", "Bm7b5", "Bm7b5"), Chord(11, ChordQuality.HALF_DIMINISHED).all())
        for (quality in ChordQuality.entries) for (flavor in Flavor.entries) assertEquals(quality.with(flavor), quality.with(flavor).with(flavor), "twice is once")
        assertEquals("C9", Chord(0, ChordQuality.MAJOR.with(Flavor.NINTH)).name)
    }

    // ---- saved, sung and sent

    @Test
    fun it_is_saved_with_the_jam() = test {
        groove.setFeeling(named("Paper kite"))
        groove.setFollows(true)
        groove.openSteps(GroovePart.BASS)
        groove.tapSquare(3, .0, .25)
        val before = bass
        model.jams.save("Kite")
        later()
        val id = model.jams.state.value.saved.single().id
        val doc = store.load(id).getOrThrow().doc
        assertEquals(named("Paper kite"), doc.groove!!.chords)
        assertTrue("chords.0" !in doc.fx)
        model.jams.startNew()
        later()
        assertTrue(!ui.follows && ui.progressionWord == "Paper kite", "a new jam keeps the chords, and nothing follows yet")
        groove.setProgression(listOf(1, 2, 5, 0))
        model.jams.open(id)
        later()
        assertEquals(before, bass)
        assertTrue(ui.follows && ui.progressionWord == "Paper kite")

        // One that cannot be, together with four pads: the pads count. A take that says nonsense about its chords only knows less.
        val odd = doc.copy(id = "jam-odd", groove = doc.groove!!.copy(chords = List(9) { ChordStep(40, ChordQuality.THIRTEENTH) }, parts = doc.groove!!.parts.map { part ->
            part.copy(patterns = part.patterns.map { pattern -> pattern.copy(takes = pattern.takes.map { it.copy(over = listOf(ChordStep(-3, ChordQuality.ALTERED, 7))) }) })
        }), fx = doc.fx + mapOf("chords.0" to 1f, "chords.1" to 2f, "chords.2" to 5f, "chords.3" to 0f))
        store.save(odd, emptyMap<String, com.emilioeh.tomo.contracts.PcmSource>())
        model.jams.open("jam-odd")
        later()
        assertEquals(listOf("C", "G", "Am", "F"), names)
        assertEquals(4, bass.size)
        // Both kinds, and both make sense: the new one.
        store.save(doc.copy(id = "jam-both", fx = odd.fx), emptyMap<String, com.emilioeh.tomo.contracts.PcmSource>())
        model.jams.open("jam-both")
        later()
        assertTrue(ui.progression.isEmpty() && ui.progressionWord == "Paper kite")
    }

    @Test
    fun a_copied_track_follows_like_the_one_it_came_from() = test {
        model.play.setKey(Key(2, Scale.MINOR))
        groove.setFeeling(named("Smoke"))
        groove.openSteps(GroovePart.BASS)
        groove.tapSquare(0, .0, .25)
        groove.tapSquare(3, 1.5, .25)
        val copy = groove.copyTrack(GroovePart.BASS)!!
        val takes = ui.of(copy).book.now.takes
        assertEquals(ui.of(GroovePart.BASS).book.now.takes, takes)
        assertTrue(takes.all { it.over == named("Smoke") && it.overMinor })
        groove.setFollows(true)
        assertEquals(bass.size, 8)
        assertEquals(heard(GroovePart.BASS), heard(copy))
        model.play.setKey(Key(2, Scale.MAJOR))
        assertEquals(heard(GroovePart.BASS), heard(copy))
    }

    /** What a letter plays in the song and in a mix is worked out the same way as what he hears. */
    @Test
    fun every_letter_of_a_song_follows_the_same_chords() = test {
        groove.setFeeling(named("Night bus"))
        groove.setFollows(true)
        groove.openSteps(GroovePart.BASS)
        groove.tapSquare(0, .0, .25)
        groove.chooseLetter(1)
        groove.tapSquare(2, 1.0, .25)
        val b = heard(GroovePart.BASS).size
        groove.addToSong(0)
        groove.addToSong(1)
        val scores = groove.songScores().map { it[GroovePart.BASS.ordinal]!! }
        assertEquals(listOf(b / 2, b), scores.map { it.size })
        groove.chooseLetter(0)
        assertEquals(scores[0].size, heard(GroovePart.BASS).size)
    }

    @Test
    fun the_phone_plays_them_and_a_taste_of_all_when_he_picks_one() = test {
        groove.setFeeling(named("Hot night"))
        rig.phone.run(.2)
        assertTrue(rig.phone.heard.all { abs(it) < .001f }, "Tomo plays none of it by itself")
        groove.hearProgression()
        rig.phone.run(.2)
        assertTrue(rig.phone.heard.any { abs(it) > .01f })
    }

    @Test
    fun the_fm1_gets_every_one_of_them_as_notes_and_lets_all_go() = runTest(UnconfinedTestDispatcher()) {
        val all = All(this, FirmwareId.MELODEE)
        with(all) {
            groove.choose(GroovePart.RHYTHM)
            groove.setPlayer(GroovePart.RHYTHM, PartPlayer.FM1)
            for (scale in Scale.entries) {
                model.play.setKey(Key(if (scale == Scale.MAJOR) 0 else 9, scale))
                for (one in feelingsOf(scale)) {
                    groove.setFeeling(one.steps)
                    for (pad in ui.progressionPads.distinct()) {
                        val before = rig.link.partNotes.size
                        groove.padDown(1, pad, rig.phone.nanos)
                        val on = rig.link.partNotes.drop(before).filter { it.velocity > 0 }.map { it.note }
                        assertEquals(ui.padChords[pad].midiNotes().toList(), on, one.name)
                        assertTrue(on.size <= 4)
                        groove.padUp(1, rig.phone.nanos)
                    }
                }
            }
            fun open() = rig.link.partNotes.fold(mutableSetOf<Int>()) { held, note -> held.apply { if (note.velocity > 0) add(note.note) else remove(note.note) } }
            assertTrue(open().isEmpty(), "no key stays down")
            // And as a loop that goes along.
            groove.openSteps(GroovePart.RHYTHM)
            groove.tapSquare(0, .0, .25)
            groove.setFollows(true)
            groove.playOrPause()
            val before = rig.link.partNotes.size
            rig.run(rig.barSeconds * 4)
            groove.playOrPause()
            rig.run(.2)
            val sent = rig.link.partNotes.drop(before).filter { it.velocity > 0 }.map { it.note }.toSet()
            for (beat in listOf(.0, 4.0, 8.0, 12.0)) assertTrue(sent.containsAll(ui.progressionChords[ui.chordOn(beat)].midiNotes().toList()))
        }
    }
}
