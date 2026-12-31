package com.emilioeh.tomo.audio.groove

import com.emilioeh.tomo.audio.KotlinDspEngine
import com.emilioeh.tomo.audio.Script
import com.emilioeh.tomo.audio.peak
import com.emilioeh.tomo.audio.rmsDb
import com.emilioeh.tomo.audio.tape.SetTapePlaying
import com.emilioeh.tomo.audio.throughPhoneSpeaker
import com.emilioeh.tomo.contracts.ChordQuality
import com.emilioeh.tomo.contracts.GrooveNote
import com.emilioeh.tomo.contracts.GroovePart
import com.emilioeh.tomo.contracts.GroovePattern
import com.emilioeh.tomo.contracts.GrooveTake
import com.emilioeh.tomo.contracts.JamKey
import com.emilioeh.tomo.contracts.KeyPlace
import kotlin.math.roundToInt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PartSoundTest {
    /** Tomo's first ones. The synthesizers and recordings that came later have [com.emilioeh.tomo.audio.synth.SynthTest] and PackTest. */
    private val own = PartSound.entries.filter { it.family == SoundFamily.TOMO && (it.part == GroovePart.BASS || it.part == GroovePart.LEAD) }

    /** One note of [beats] at 120, in a bar of its own. */
    private fun PartSound.plays(note: Int, beats: Double = 1.0, velocity: Int = 100): FloatArray {
        val one = GrooveNote(0.0, beats, velocity, place = JamKey().place(note))
        return heard(PartScore.of(part, GroovePattern(4, listOf(GrooveTake(listOf(one)))), JamKey()), 96_000)
    }

    private fun PartSound.heard(score: PartScore, frames: Int) = Script()
        .at(0) { it.post(SetPartSound(this)); it.post(SetPartNotes(part, score)); it.post(SetTapePlaying(true)) }
        .render(frames, engine = KotlinDspEngine()).mono

    private val PartSound.range get() = if (part == GroovePart.BASS) 33..55 else 60..84

    @Test
    fun the_sounds_of_a_part_are_equally_loud_on_a_phone_speaker() {
        // The louder of two sounds nearly always seems the better one.
        for (part in listOf(GroovePart.BASS, GroovePart.LEAD)) {
            val loud = own.filter { it.part == part }.associateWith { sound -> sound.range.step(4).map { sound.plays(it).throughPhoneSpeaker().rmsDb(0, 19_200) }.average() }
            assertTrue(loud.values.max() - loud.values.min() < 1.0, "$loud")
        }
    }

    @Test
    fun every_note_of_each_is_heard_on_a_phone_speaker() {
        for (sound in own) {
            val loud = sound.range.map { sound.plays(it).throughPhoneSpeaker().rmsDb(0, 19_200) }
            assertTrue(loud.max() - loud.min() < 7, "$sound: ${loud.map { it.roundToInt() }}")
        }
    }

    @Test
    fun the_parts_sit_well_together() {
        val chord = PartSound.SOFT_PIANO.heard(PartScore.of(GroovePart.RHYTHM, GroovePattern(4, listOf(GrooveTake(listOf(GrooveNote(0.0, 1.0, place = KeyPlace(0), chord = ChordQuality.MAJOR))))), JamKey()), 96_000)
        val chords = chord.throughPhoneSpeaker().rmsDb(0, 19_200)
        for (sound in own) {
            // Headphones play the low tones that a phone cannot, so on the phone a bass has to be a bit behind.
            val behind = if (sound.part == GroovePart.BASS) 3.0 else 0.0
            assertEquals(chords - behind, sound.plays(sound.range.first + 10).throughPhoneSpeaker().rmsDb(0, 19_200), 1.5, "$sound")
        }
    }

    @Test
    fun a_note_is_as_long_as_it_was_played() {
        for (sound in own) {
            val note = sound.plays(sound.range.first + 7, beats = 1.0)
            assertTrue(note.rmsDb(18_000, 24_000) > note.rmsDb(3_000, 9_000) - 14, "$sound is still there at the end")
            assertEquals(0f, note.peak(24_000 + 10_000), "$sound leaves nothing behind")
        }
    }

    @Test
    fun a_fast_line_does_not_click_or_clip() {
        val line = List(16) { GrooveNote(it / 4.0, .25, 127, place = KeyPlace(it % 7, if (it % 2 == 0) -2 else -1)) }
        for (sound in own) {
            val heard = sound.heard(PartScore.of(sound.part, GroovePattern(1, listOf(GrooveTake(line))), JamKey()), 96_000)
            assertTrue(heard.peak() in .05f..(.9f), "$sound ${heard.peak()}")
        }
    }

    @Test
    fun a_saved_name_finds_its_sound_again() {
        for (sound in PartSound.entries) assertEquals(sound, PartSound.named(sound.part, sound.name))
        assertEquals(PartSound.ROUND_BASS, PartSound.named(GroovePart.BASS, null))
        assertEquals(PartSound.WHISTLE, PartSound.named(GroovePart.LEAD, "ROUND_BASS"))
        assertEquals(listOf(11, 12, 12, 14, 1, 0, 0, 0), GroovePart.entries.map { PartSound.of(it).size })
        assertTrue(PartSound.entries.all { (it.part == GroovePart.DRUMS || it.part == GroovePart.SAMPLES) == (it.keys == null) && it.pads.size == 4 })
    }
}
