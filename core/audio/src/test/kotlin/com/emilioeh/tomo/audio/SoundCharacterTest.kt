package com.emilioeh.tomo.audio

import com.emilioeh.tomo.contracts.Chord
import com.emilioeh.tomo.contracts.ChordQuality
import com.emilioeh.tomo.contracts.PlayGesture.Pad
import com.emilioeh.tomo.contracts.PlayGesture.PlayChord
import com.emilioeh.tomo.contracts.PlayGesture.Strum
import kotlin.math.roundToInt
import kotlin.test.Test
import kotlin.test.assertContentEquals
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

    // --- Switching ---

    @Test
    fun it_starts_as_a_soft_piano_and_says_what_is_chosen() {
        val engine = KotlinDspEngine()
        assertEquals(SoundCharacter.SOFT_PIANO, engine.snapshot.sound)
        val out = FloatArray(256)
        for (sound in SoundCharacter.entries.reversed()) {
            assertTrue(engine.post(SetSound(sound)))
            engine.renderBlock(out, 128, 0)
            assertEquals(sound, engine.snapshot.sound)
        }
        assertEquals(SoundCharacter.MUSIC_BOX, KotlinDspEngine(SoundCharacter.MUSIC_BOX).snapshot.sound)
    }

    @Test
    fun the_next_notes_have_the_new_sound() {
        fun tune(script: Script) = script.play(12_800, PlayChord(c)).play(25_600, Strum(5)).play(25_600, Pad(72, 90))
        for (sound in SoundCharacter.entries) {
            val switched = tune(Script().at(0) { it.post(SetSound(sound)) }).render(48_000)
            val fromTheStart = tune(Script()).with(sound, 48_000)
            assertTrue(switched.left.peak() > 0.05f)
            assertContentEquals(fromTheStart.left, switched.left, "$sound")
        }
    }

    @Test
    fun held_notes_carry_on_untouched() {
        for (from in SoundCharacter.entries) for (to in SoundCharacter.entries) {
            fun hold(change: Boolean) = Script().play(0, PlayChord(c)).play(0, Pad(74, 100)).play(0, Strum(3))
                .at(24_064) { if (change) it.post(SetSound(to)) }
                .with(from, 48_000)
            assertContentEquals(hold(false).left, hold(true).left, "$from to $to")
        }
    }

    @Test
    fun held_notes_still_let_go_after_a_switch() {
        // The organ never ends by itself, so a forgotten note would be heard here.
        for (to in SoundCharacter.entries) {
            val take = Script().play(0, PlayChord(c)).play(0, Pad(74, 100))
                .at(24_064) { it.post(SetSound(to)) }
                .play(36_096, PlayChord(null)).play(36_096, Pad(74, 0))
                .with(SoundCharacter.SOFT_ORGAN, 96_000)
            assertTrue(take.mono.peak(30_000, 36_000) > 0.05f)
            assertEquals(0f, take.mono.peak(60_000), "$to")
        }
    }

    @Test
    fun a_new_chord_right_after_a_switch_does_not_click() {
        for (from in SoundCharacter.entries) for (to in SoundCharacter.entries) {
            // As soft as it gets, so what is heard is the old chord leaving.
            val sound = Script().play(0, PlayChord(c)).at(24_064) { it.post(SetSound(to)); it.perform(PlayChord(c, velocity = 1)) }
                .with(from, 48_000).mono
            assertNoClick(sound, 24_064, 36_000)
        }
    }

    @Test
    fun a_saved_name_finds_its_sound_again() {
        for (sound in SoundCharacter.entries) assertEquals(sound, SoundCharacter.named(sound.name))
        assertEquals(SoundCharacter.SOFT_PIANO, SoundCharacter.named("something from a later version"))
        assertEquals(SoundCharacter.SOFT_PIANO, SoundCharacter.named(""))
        assertEquals(listOf("Soft piano", "Music box", "Soft organ"), SoundCharacter.entries.map { it.title })
    }
}
