package com.emilioeh.tomo.audio

import com.emilioeh.tomo.audio.groove.PartScore
import com.emilioeh.tomo.audio.groove.PartSound
import com.emilioeh.tomo.audio.groove.SetPartNotes
import com.emilioeh.tomo.audio.groove.SetPartSound
import com.emilioeh.tomo.audio.tape.Desk
import com.emilioeh.tomo.audio.tape.SetTapePlaying
import com.emilioeh.tomo.contracts.ChordQuality
import com.emilioeh.tomo.contracts.DrumVoice
import com.emilioeh.tomo.contracts.GrooveNote
import com.emilioeh.tomo.contracts.GroovePart
import com.emilioeh.tomo.contracts.GroovePattern
import com.emilioeh.tomo.contracts.GrooveTake
import com.emilioeh.tomo.contracts.JamKey
import java.nio.ShortBuffer
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Tomo's calculated sounds and synthesizers. Those from recordings go the same way, and are measured apart from this. */
class ShapeTest {
    private val key = JamKey()
    private val withNotes = PartSound.entries.filter { it.keys is Timbre || it.keys is com.emilioeh.tomo.audio.synth.Patch }
    private fun of(sound: PartSound, vararg shape: Pair<ShapeKnob, Float>) = ShapedSound(sound, shape.associate { it.first.id to it.second })
    private fun set(sound: PartSound, vararg shape: Pair<ShapeKnob, Float>) = SetPartSound(sound, sound.part, of(sound, *shape))

    private fun play(sound: PartSound, notes: List<GrooveNote>, shaped: SetPartSound? = null, seconds: Double = 2.0, mean: Desk.() -> Unit = {}): Desk = Desk().apply {
        post(SetPartSound(sound))
        if (shaped != null) post(shaped)
        post(SetPartNotes(sound.part, PartScore.of(sound.part, GroovePattern(2, listOf(GrooveTake(notes))), key)), SetTapePlaying(true))
        mean()
        run(seconds(seconds))
    }

    private fun note(at: Double, long: Double, pitch: Int) = GrooveNote(at, long, 100, place = key.place(pitch))
    private fun middle(sound: PartSound) = when (sound.part) { GroovePart.BASS -> 40; GroovePart.RHYTHM -> 60; else -> 76 }

    @Test
    fun one_that_he_did_not_change_sounds_as_it_did() {
        for (sound in withNotes + PartSound.DRUM_KIT) {
            val notes = if (sound.part == GroovePart.DRUMS) DrumVoice.entries.map { GrooveNote(it.ordinal * .5, .25, drum = it) } else listOf(note(0.0, .5, middle(sound)), note(1.0, .5, middle(sound) + 3))
            assertContentEquals(play(sound, notes, seconds = 1.0).left, play(sound, notes, set(sound), seconds = 1.0).left, sound.name)
        }
    }

    @Test
    fun every_slider_does_something_and_none_is_much_louder() {
        for (sound in withNotes.parallelStream().toList()) {
            val notes = List(4) { note(it * 1.0, .8, middle(sound) + it * 2) }
            val plain = play(sound, notes).left
            for (knob in ShapeKnob.of(sound.part)) for (value in if (knob.start == .5f) listOf(0f, 1f) else listOf(1f)) {
                val shaped = play(sound, notes, set(sound, knob to value)).left
                val name = "${sound.name} ${knob.name} $value"
                assertTrue(shaped.all { it.isFinite() }, name)
                assertTrue(shaped.rmsDb() < plain.rmsDb() + 5, "$name is ${shaped.rmsDb() - plain.rmsDb()} dB louder")
                assertTrue(shaped.rmsDb() > plain.rmsDb() - if (knob == ShapeKnob.LENGTH || knob == ShapeKnob.START) 22 else 8, "$name is ${shaped.rmsDb() - plain.rmsDb()} dB softer")
                val change = FloatArray(plain.size) { shaped[it] - plain[it] }.rmsDb() - plain.rmsDb()
                // A whistle has nothing that could be taken away.
                if (sound != PartSound.WHISTLE || value > 0) assertTrue(change > -30, "$name changes next to nothing: $change dB")
            }
        }
    }

    /** Seven tracks have fourteen of these, and most have nothing to play. What follows them is only skipped when nothing at all comes out. */
    @Test
    fun a_shaped_sound_that_rests_is_silent_and_starts_again_as_it_was() {
        val source = of(PartSound.WARM_PAD, ShapeKnob.BRIGHT to .9f, ShapeKnob.THICK to 1f, ShapeKnob.LENGTH to .1f).keys!!
        val synth = PreviewSynth(source, source)
        val left = FloatArray(PIECE)
        val right = FloatArray(PIECE)
        fun piece(): FloatArray { left.fill(0f); right.fill(0f); synth.render(left, right, PIECE); return left.copyOf() + right }
        fun tone(): Float { synth.press(60, 100); val loud = List(200) { piece() }.maxOf { it.peak() }; synth.letGo(60); return loud }
        val first = tone()
        repeat(800) { piece() }
        repeat(20) { assertTrue(piece().all { it == 0f }) }
        assertEquals(first, tone(), first * .1f)
    }

    @Test
    fun it_stays_in_tune() {
        for (sound in listOf(PartSound.ROUND_BASS, PartSound.FAT_ANALOG, PartSound.SOFT_PIANO, PartSound.SOFT_ORGAN, PartSound.WHISTLE, PartSound.SUPERSAW, PartSound.BRIGHT_SYNTH)) {
            val pitch = middle(sound)
            val from = play(sound, listOf(note(0.0, 3.5, pitch))).left.centsOff(pitch, 24_000, 72_000)
            for ((knob, value) in listOf(ShapeKnob.BRIGHT to 0f, ShapeKnob.BRIGHT to 1f, ShapeKnob.START to 0f, ShapeKnob.LENGTH to 1f, ShapeKnob.THICK to 1f)) {
                val off = play(sound, listOf(note(0.0, 3.5, pitch)), set(sound, knob to value)).left.centsOff(pitch, 24_000, 72_000)
                // Thick is a second player a little off, on purpose.
                assertTrue(abs(off - from) <= if (knob == ShapeKnob.THICK) 10.0 else 3.0, "${sound.name} ${knob.name} $value: $off cents, and $from before")
            }
        }
    }

    @Test
    fun it_slides_from_note_to_note_and_arrives() {
        for (sound in listOf(PartSound.ROUND_BASS, PartSound.THUMB_PIANO, PartSound.WHISTLE, PartSound.BRIGHT_SYNTH, PartSound.FAT_ANALOG, PartSound.EIGHT_BIT)) {
            val low = middle(sound)
            val notes = listOf(note(0.0, .95, low), note(1.0, 2.9, low + 7))
            val left = play(sound, notes, set(sound, ShapeKnob.SLIDE to .6f)).left
            val straight = play(sound, notes).left
            // 30 ms in, it is still on the way.
            val just = 24_000 + 480
            assertTrue(left.strengthAt(hzOf(low + 7), just, just + 2_400) < .8 * straight.strengthAt(hzOf(low + 7), just, just + 2_400), "${sound.name} does not slide")
            val off = left.centsOff(low + 7, 48_000, 90_000) - straight.centsOff(low + 7, 48_000, 90_000)
            assertTrue(abs(off) <= 3, "${sound.name} arrives $off cents off")
            assertTrue(left.peak() < straight.peak() * 1.6, sound.name)
        }
        assertFalse(ShapeKnob.SLIDE in ShapeKnob.of(GroovePart.RHYTHM), "a chord does not slide")
    }

    @Test
    fun a_note_that_sounds_goes_along_without_a_click() {
        for (sound in listOf(PartSound.WARM_BASS, PartSound.FAT_ANALOG, PartSound.SOFT_ORGAN, PartSound.WARM_PAD, PartSound.WHISTLE, PartSound.SUPERSAW)) {
            fun jumps(left: FloatArray) = (24_000 until 80_000).maxOf { abs(left[it + 1] - 2 * left[it] + left[it - 1]) }
            val notes = listOf(note(0.0, 3.9, middle(sound)))
            for (knob in ShapeKnob.of(sound.part)) {
                val far = if (knob.start == .5f) listOf(.5f, 0f, 1f) else listOf(0f, 1f)
                val still = far.maxOf { jumps(play(sound, notes, set(sound, knob to it)).left) }
                val turned = play(sound, notes, set(sound), .6) {}.apply {
                    for (step in 0..60) { post(set(sound, knob to if (step <= 30) step / 30f else (60 - step) / 30f)); run(960) }
                }
                assertTrue(jumps(turned.left) < still * 2.2 + .002, "${sound.name} ${knob.name}: ${jumps(turned.left)}, and $still when nothing moves")
            }
        }
    }

    @Test
    fun one_drum_alone() {
        val hits = listOf(GrooveNote(0.0, .25, drum = DrumVoice.KICK), GrooveNote(2.0, .25, drum = DrumVoice.SNARE))
        val plain = play(PartSound.DRUM_KIT, hits).left
        val shape = mapOf(ShapeKnob.PITCH.of(DrumVoice.SNARE) to 1f)
        val snare = play(PartSound.DRUM_KIT, hits, SetPartSound(PartSound.DRUM_KIT, shaped = ShapedSound(PartSound.DRUM_KIT, shape))).left
        assertContentEquals(plain.copyOf(47_000), snare.copyOf(47_000), "the kick stays")
        assertTrue((48_000 until 60_000).any { abs(plain[it] - snare[it]) > .05f }, "the snare is another one")
        val short = play(PartSound.DRUM_KIT, hits, set(PartSound.DRUM_KIT, ShapeKnob.LENGTH to 0f)).left
        assertTrue(short.rmsDb(6_000, 12_000) < plain.rmsDb(6_000, 12_000) - 12, "short is short")
        assertTrue(play(PartSound.DRUM_KIT, hits, set(PartSound.DRUM_KIT, ShapeKnob.LENGTH to 1f)).left.rmsDb(6_000, 12_000) > plain.rmsDb(6_000, 12_000) + 3, "and long is long")
    }

    @Test
    fun a_song_sounds_like_the_jam() {
        for (sound in listOf(PartSound.FAT_ANALOG, PartSound.SOFT_PIANO, PartSound.DRUM_KIT)) {
            val drums = sound.part == GroovePart.DRUMS
            val notes = if (drums) List(8) { GrooveNote(it * 1.0, .25, drum = DrumVoice.entries[it % 4]) } else List(8) { note(it * 1.0, .7, middle(sound) + it % 5) }
            val shape = if (drums) arrayOf(ShapeKnob.TONE to 0f, ShapeKnob.PITCH to .9f) else arrayOf(ShapeKnob.BRIGHT to .9f, ShapeKnob.THICK to .8f, ShapeKnob.WOBBLE to .5f)
            val desk = Desk().apply { post(set(sound, *shape), SetPartNotes(sound.part, PartScore.of(sound.part, GroovePattern(2, listOf(GrooveTake(notes))), key))); run(1_024) }
            val at = desk.frame.toInt() + desk.limiter
            desk.post(SetTapePlaying(true))
            desk.run(200_000)
            desk.engine.freezeTracks().use { frozen ->
                val mix = mixdown(frozen, emptyMap(), 120.0, 1)
                val out = ShortBuffer.allocate(mix.frames * 2)
                var read = 0
                while (read < mix.frames) read += mix.read(read, out, 5_000)
                val made = FloatArray(mix.frames) { out.get(it * 2) / 32_767f }
                assertTrue(abs(made.rmsDb(0, 192_000) - desk.left.rmsDb(at, at + 192_000)) < .5, "${sound.name}: ${made.rmsDb(0, 192_000)} and ${desk.left.rmsDb(at, at + 192_000)}")
            }
        }
    }

    @Test
    fun nothing_is_made_while_it_plays() {
        val desk = Desk().apply { keepsSound = false }
        val busy = List(16) { it / 4.0 + .01 }
        desk.post(
            set(PartSound.DRUM_KIT, ShapeKnob.TONE to 1f, ShapeKnob.LENGTH to 1f, ShapeKnob.PITCH to .2f),
            set(PartSound.ROUND_BASS, ShapeKnob.SLIDE to .7f, ShapeKnob.THICK to 1f, ShapeKnob.WOBBLE to 1f),
            set(PartSound.SYNTH_BRASS, ShapeKnob.BRIGHT to 0f, ShapeKnob.THICK to 1f, ShapeKnob.START to 0f),
            set(PartSound.FM_PIANO.takeIf { it.part == GroovePart.LEAD } ?: PartSound.BELL, ShapeKnob.LENGTH to 1f, ShapeKnob.THICK to 1f, ShapeKnob.SLIDE to 1f),
            SetPartNotes(GroovePart.DRUMS, PartScore.of(GroovePart.DRUMS, GroovePattern(1, listOf(GrooveTake(busy.mapIndexed { i, at -> GrooveNote(at, .1, drum = DrumVoice.entries[i % 4]) }))), key)),
            SetPartNotes(GroovePart.BASS, PartScore.of(GroovePart.BASS, GroovePattern(1, listOf(GrooveTake(busy.map { note(it, .2, 40 + (it * 4).toInt() % 7) }))), key)),
            SetPartNotes(GroovePart.RHYTHM, PartScore.of(GroovePart.RHYTHM, GroovePattern(1, listOf(GrooveTake(busy.map { GrooveNote(it, .5, place = key.place(60), chord = ChordQuality.SEVENTH) }))), key)),
            SetPartNotes(GroovePart.LEAD, PartScore.of(GroovePart.LEAD, GroovePattern(1, listOf(GrooveTake(busy.map { note(it, .2, 70 + (it * 4).toInt() % 5) }))), key)),
            SetTapePlaying(true),
        )
        val turned = List(16) { set(PartSound.ROUND_BASS, ShapeKnob.BRIGHT to it / 15f, ShapeKnob.SLIDE to .5f) }
        val out = FloatArray(256)
        assertMakesNoObjects(stretch = 1_500, notCounted = { if (it % 40 == 0) desk.engine.post(turned[it / 40 % 16]) }) { desk.engine.renderBlock(out, 128, desk.nanos) }
    }

    @Test
    fun one_put_back_counts_as_never_moved() {
        assertEquals(emptyMap(), ShapeKnob.moved(mapOf("bright" to .5f, "thick" to 0f, "2.pitch" to .5f, "slide" to Float.NaN)))
        assertEquals(mapOf("bright" to .7f, "1.tone" to 0f, "sparkle" to .5f), ShapeKnob.moved(mapOf("bright" to .7f, "1.tone" to 0f, "sparkle" to .5f, "wobble" to 0f)), "what a later version put there stays")
        assertNull(of(PartSound.DRUM_KIT).drums!!.firstOrNull { it != null })
        for (value in listOf(-3f, 9f, Float.NaN)) ShapedSound(PartSound.FAT_ANALOG, mapOf("bright" to value, "length" to value))
    }
}
