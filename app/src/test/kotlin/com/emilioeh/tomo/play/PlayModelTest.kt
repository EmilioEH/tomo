package com.emilioeh.tomo.play

import com.emilioeh.tomo.contracts.Chord
import com.emilioeh.tomo.contracts.ChordQuality.MAJOR
import com.emilioeh.tomo.contracts.ChordQuality.MINOR
import com.emilioeh.tomo.contracts.ChordQuality.MINOR_SEVENTH
import com.emilioeh.tomo.contracts.ChordQuality.SEVENTH
import com.emilioeh.tomo.contracts.DrumVoice
import com.emilioeh.tomo.contracts.PlayGesture
import com.emilioeh.tomo.contracts.PlayGesture.Drum
import com.emilioeh.tomo.contracts.PlayGesture.KeyLight
import com.emilioeh.tomo.contracts.PlayGesture.Pad
import com.emilioeh.tomo.contracts.PlayGesture.PlayChord
import com.emilioeh.tomo.contracts.PlayGesture.Rhythm
import com.emilioeh.tomo.contracts.PlayGesture.Scene
import com.emilioeh.tomo.contracts.PlayGesture.Strum
import com.emilioeh.tomo.contracts.PlayGesture.Throw
import com.emilioeh.tomo.contracts.PlayTarget
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PlayModelTest {
    /** Keeps what was played, and what would still be sounding. */
    private class Listener : PlayTarget {
        val heard = mutableListOf<PlayGesture>()
        val notes = mutableSetOf<Int>()
        val throws = mutableSetOf<Int>()
        var chord: Chord? = null

        override fun perform(gesture: PlayGesture): Boolean {
            heard += gesture
            when (gesture) {
                is PlayChord -> chord = gesture.chord
                is Pad -> if (gesture.velocity > 0) check(notes.add(gesture.note)) { "note ${gesture.note} started twice" } else notes -= gesture.note
                is Throw -> if (gesture.on) throws += gesture.note else throws -= gesture.note
                PlayGesture.LetGoOfEverything -> { chord = null; notes.clear(); throws.clear() }
                else -> Unit
            }
            return true
        }

        val silent get() = chord == null && notes.isEmpty() && throws.isEmpty()
    }

    private val out = Listener()
    private val play = PlayModel(out)

    // ---- chords

    @Test
    fun chord_buttons() {
        assertEquals(listOf("F", "C", "G", "Bb", "Dm", "Am", "Em", "G7"), CHORD_PADS.map { it.name })

        play.chordDown(1, CHORD_PADS[1])
        assertEquals(Chord(0, MAJOR), out.chord)
        play.chordUp(1)
        assertNull(out.chord)
    }

    @Test
    fun minor_turns_f_into_f_minor() {
        play.setMinor(true)
        play.chordDown(1, CHORD_PADS[0])
        assertEquals(Chord(5, MINOR), out.chord)
        assertEquals("Fm", play.state.value.changed(CHORD_PADS[0]).name)
        assertEquals("Dm", play.state.value.changed(CHORD_PADS[4]).name)
    }

    @Test
    fun seventh_turns_a_minor_into_a_minor_seventh() {
        play.setSeventh(true)
        play.chordDown(1, CHORD_PADS[5])
        assertEquals(Chord(9, MINOR_SEVENTH), out.chord)
        assertEquals(listOf("F7", "C7", "G7", "Bb7", "Dm7", "Am7", "Em7", "G7"), CHORD_PADS.map { play.state.value.changed(it).name })
    }

    @Test
    fun minor_changes_the_chord_that_is_sounding() {
        play.chordDown(1, CHORD_PADS[7])
        assertEquals(Chord(7, SEVENTH), out.chord)
        play.setMinor(true)
        assertEquals(Chord(7, MINOR_SEVENTH), out.chord)
    }

    @Test
    fun hold_keeps_the_last_chord_until_hold_ends() {
        play.setHold(true)
        play.chordDown(1, CHORD_PADS[0])
        play.chordUp(1)
        assertEquals(Chord(5, MAJOR), out.chord)
        assertEquals(CHORD_PADS[0], play.state.value.chord)
        play.chordDown(1, CHORD_PADS[2])
        play.chordUp(1)
        assertEquals(Chord(7, MAJOR), out.chord)
        play.setHold(false)
        assertNull(out.chord)
        assertNull(play.state.value.chord)
    }

    @Test
    fun hold_ending_under_a_finger_keeps_the_chord() {
        play.setHold(true)
        play.chordDown(1, CHORD_PADS[0])
        play.setHold(false)
        assertEquals(Chord(5, MAJOR), out.chord)
        play.chordUp(1)
        assertNull(out.chord)
    }

    @Test
    fun a_second_finger_takes_over_and_gives_back() {
        play.chordDown(1, CHORD_PADS[0])
        play.chordDown(2, CHORD_PADS[1])
        assertEquals(Chord(0, MAJOR), out.chord)
        play.chordUp(2)
        assertEquals(Chord(5, MAJOR), out.chord)
        play.chordUp(1)
        assertNull(out.chord)
    }

    @Test
    fun the_same_chord_again_is_struck_again() {
        play.setHold(true)
        play.chordDown(1, CHORD_PADS[0])
        play.chordUp(1)
        play.chordDown(1, CHORD_PADS[0])
        assertEquals(2, out.heard.count { it is PlayChord })
    }

    // ---- strings

    @Test
    fun strings_go_to_an_fm1_that_has_them_and_to_the_phone() {
        play.strum(1, 4)
        assertEquals(listOf<PlayGesture>(Strum(4)), out.heard)
    }

    @Test
    fun strings_become_notes_of_the_last_chord_on_a_keyboard_firmware() {
        play.stringsAreNotes = true
        play.chordDown(1, CHORD_PADS[1])
        play.chordUp(1)
        out.heard.clear()
        for (string in 0..3) play.strum(2, string)
        assertEquals(listOf(60, 64, 67, 72), out.heard.filterIsInstance<Pad>().filter { it.velocity > 0 }.map { it.note })
        assertEquals(setOf(72), out.notes)
        play.stringUp(2)
        assertTrue(out.silent)
    }

    // ---- scale pads

    @Test
    fun scale_pads_never_leave_the_key() {
        for (root in 0..11) for (scale in Scale.entries) {
            val key = Key(root, scale)
            play.setKey(key)
            out.heard.clear()
            for (pad in 0 until SCALE_PADS) {
                play.padDown(1, pad)
                play.padUp(1)
            }
            val notes = out.heard.filterIsInstance<Pad>().filter { it.velocity > 0 }.map { it.note }
            assertEquals(notes.sorted().distinct(), notes, "$key goes up")
            assertEquals(12, notes.last() - notes.first(), "$key spans one octave")
            assertEquals(root, notes.first() % 12)
            for (note in notes) assertTrue((note - root).mod(12) in scale.steps, "$note is not in $key")
        }
        assertTrue(out.silent)
    }

    @Test
    fun c_major_is_named_c_to_c() {
        assertEquals(Key(0, Scale.MAJOR), play.state.value.key)
        assertEquals(listOf("C", "D", "E", "F", "G", "A", "B", "C"), List(SCALE_PADS) { Key(0, Scale.MAJOR).label(it) })
        assertEquals(listOf("F", "G", "A", "Bb", "C", "D", "E", "F"), List(SCALE_PADS) { Key(5, Scale.MAJOR).label(it) })
        assertEquals(listOf("E", "F#", "G", "A", "B", "C", "D", "E"), List(SCALE_PADS) { Key(4, Scale.MINOR).label(it) })
        assertEquals("C major", Key(0, Scale.MAJOR).name)
        for (root in 0..11) for (scale in Scale.entries) {
            val key = Key(root, scale)
            assertEquals(key.label(0), key.rootName, "a key is written the same on its button and its first pad")
        }
    }

    @Test
    fun a_new_key_under_a_finger_leaves_no_note_behind() {
        play.padDown(1, 3)
        play.setKey(Key(2, Scale.MINOR))
        play.padUp(1)
        assertTrue(out.silent)
    }

    @Test
    fun two_fingers_on_one_pad_are_one_note() {
        play.padDown(1, 0)
        play.padDown(2, 0)
        play.padUp(1)
        assertEquals(setOf(60), out.notes)
        play.padUp(2)
        assertTrue(out.silent)
    }

    // ---- drums, rhythm, lights, LOOM-8

    @Test
    fun drum_pads_hit_once_per_touch() {
        DrumVoice.entries.forEachIndexed { i, voice -> play.drumDown(i.toLong(), voice) }
        assertEquals<List<PlayGesture>>(DrumVoice.entries.map { Drum(it) }, out.heard)
        assertEquals(DrumVoice.entries.toSet(), play.state.value.drums)
        DrumVoice.entries.forEachIndexed { i, _ -> play.drumUp(i.toLong()) }
        assertEquals(emptySet<Any>(), play.state.value.drums)
    }

    @Test
    fun the_beat_starts_and_stops() {
        play.setRhythm(true)
        play.setRhythm(false)
        assertEquals(listOf<PlayGesture>(Rhythm(true), Rhythm(false)), out.heard)
    }

    @Test
    fun a_beat_nobody_can_play_does_not_look_started() {
        val deaf = PlayModel(object : PlayTarget { override fun perform(gesture: PlayGesture) = false })
        deaf.setRhythm(true)
        assertFalse(deaf.state.value.rhythm)
    }

    @Test
    fun key_lights_follow_the_scale() {
        assertFalse(play.state.value.keyLights)
        play.setKeyLights(true)
        fun lit() = buildSet { out.heard.filterIsInstance<KeyLight>().forEach { if (it.on) add(it.key) else remove(it.key) } }
        // Key 0 is an F, so C major is the white keys.
        assertEquals((0..26).filter { (53 + it) % 12 in Scale.MAJOR.steps }.toSet(), lit())
        play.setKey(Key(7, Scale.MAJOR))
        assertEquals((0..26).filter { (53 + it - 7).mod(12) in Scale.MAJOR.steps }.toSet(), lit())
        play.setKeyLights(false)
        assertEquals(emptySet<Int>(), lit())
    }

    @Test
    fun loom_pads_send_72_to_95_and_scenes_0_to_7() {
        for (melody in listOf(false, true)) {
            play.setThrowsOnMelody(melody)
            for (pad in 0 until THROWS.size) {
                play.throwDown(1, pad)
                play.throwUp(1)
            }
        }
        assertEquals<List<PlayGesture>>((72..95).flatMap { listOf(Throw(it, true), Throw(it, false)) }, out.heard)
        out.heard.clear()
        for (scene in 0..7) play.scene(scene)
        assertEquals<List<PlayGesture>>((0..7).map { Scene(it) }, out.heard)
        assertEquals(7, play.state.value.scene)
    }

    @Test
    fun a_held_throw_stays_until_it_is_tapped_again() {
        play.setHold(true)
        play.throwDown(1, 4)
        play.throwUp(1)
        assertEquals(setOf(76), out.throws)
        play.throwDown(1, 4)
        play.throwUp(1)
        assertTrue(out.silent)
    }

    // ---- nothing may hang

    @Test
    fun ten_fingers_down_and_up_leaves_nothing_sounding() {
        val random = Random(4)
        for (notes in listOf(false, true)) {
            play.stringsAreNotes = notes
            repeat(2_000) {
                val finger = random.nextLong(10)
                when (random.nextInt(9)) {
                    0 -> play.chordDown(finger, CHORD_PADS[random.nextInt(8)])
                    1 -> play.chordUp(finger)
                    2 -> play.strum(finger, random.nextInt(16))
                    3 -> play.stringUp(finger)
                    4 -> play.padDown(finger, random.nextInt(8))
                    5 -> play.padUp(finger)
                    6 -> play.throwDown(finger, random.nextInt(12))
                    7 -> play.throwUp(finger)
                    8 -> play.setMinor(random.nextBoolean())
                }
            }
            for (finger in 0L..9L) {
                play.chordUp(finger)
                play.stringUp(finger)
                play.padUp(finger)
                play.throwUp(finger)
            }
            assertTrue(out.silent, "still sounding: ${out.chord} ${out.notes} ${out.throws}")
        }
    }

    @Test
    fun forgetting_clears_the_screen_without_another_message() {
        play.setHold(true)
        play.chordDown(1, CHORD_PADS[0])
        play.padDown(2, 1)
        play.setRhythm(true)
        out.heard.clear()
        play.forget()
        assertNull(play.state.value.chord)
        assertEquals(emptySet<Any>(), play.state.value.pads)
        assertFalse(play.state.value.rhythm)
        play.chordUp(1)
        play.padUp(2)
        assertEquals(emptyList<PlayGesture>(), out.heard, "a finger that was already down says nothing to the new target")
    }

    @Test
    fun letting_go_sends_one_message() {
        play.setHold(true)
        play.chordDown(1, CHORD_PADS[0])
        play.chordUp(1)
        play.letGo()
        assertEquals(PlayGesture.LetGoOfEverything, out.heard.last())
        assertNull(play.state.value.chord)
    }
}
