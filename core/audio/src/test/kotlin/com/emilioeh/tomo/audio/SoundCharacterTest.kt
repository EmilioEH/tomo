package com.emilioeh.tomo.audio

import com.emilioeh.tomo.contracts.Chord
import com.emilioeh.tomo.contracts.ChordQuality
import com.emilioeh.tomo.contracts.PlayGesture.PlayChord
import com.emilioeh.tomo.contracts.PlayGesture.Strum
import kotlin.math.roundToInt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** What has to hold for every character, so that they can be compared by ear and swapped without surprises. */
class SoundCharacterTest {
    private val c = Chord(0, ChordQuality.MAJOR)

    private fun Script.with(character: SoundCharacter, frames: Int) = render(frames, engine = KotlinDspEngine(character))

    private fun chordOnPhone(character: SoundCharacter) =
        Script().play(0, PlayChord(c)).with(character, 24_000).mono.throughPhoneSpeaker().rmsDb(0, 19_200)

    private fun slideOnPhone(character: SoundCharacter) =
        Script().apply { for (z in 0..15) play(z * 2_560, Strum(z)) }.with(character, 48_000).mono.throughPhoneSpeaker().rmsDb(0, 48_000)

    @Test
    fun all_are_equally_loud() {
        // The louder of two sounds nearly always seems the better one.
        val chords = SoundCharacter.entries.associateWith { chordOnPhone(it) }
        val slides = SoundCharacter.entries.associateWith { slideOnPhone(it) }
        assertTrue(chords.values.max() - chords.values.min() < 1.0, "$chords")
        assertTrue(slides.values.max() - slides.values.min() < 1.5, "$slides")
    }

    @Test
    fun every_string_of_each_is_heard_on_a_phone_speaker_and_stays_a_while() {
        for (character in SoundCharacter.entries) {
            val strings = List(16) { Script().play(0, Strum(it)).with(character, 24_000).mono.throughPhoneSpeaker() }
            val struck = strings.map { it.rmsDb(0, 9_600) }
            assertTrue(struck.max() - struck.min() < 7, "$character: ${struck.map { it.roundToInt() }}")
            val later = strings.take(8).map { it.rmsDb(14_400, 24_000) }
            assertTrue(later.zip(struck).all { (l, s) -> l > s - 14 }, "$character, low strings: ${later.zip(struck).map { (l, s) -> (l - s).roundToInt() }}")
        }
    }

    @Test
    fun none_leaves_a_note_behind() {
        for (character in SoundCharacter.entries) {
            val script = Script().play(0, PlayChord(c)).play(24_064, PlayChord(null))
            assertEquals(0f, script.with(character, 72_000).mono.peak(60_000), "$character")
        }
    }

    @Test
    fun the_organ_sounds_as_long_as_it_is_held() {
        val sound = Script().play(0, PlayChord(c)).with(SoundCharacter.SOFT_ORGAN, seconds(10.0)).mono
        assertEquals(sound.rmsDb(seconds(1.0), seconds(4.0)), sound.rmsDb(seconds(7.0), seconds(10.0)), 1.0)
    }
}
