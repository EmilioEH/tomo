package com.emilioeh.tomo.audio.sampler

import com.emilioeh.tomo.audio.peak
import com.emilioeh.tomo.audio.tape.Desk
import com.emilioeh.tomo.contracts.PcmSource
import com.emilioeh.tomo.contracts.SampleMode
import java.nio.ShortBuffer
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SamplerTest {
    private fun sound(frames: Int, channels: Int = 1, value: (Int) -> Double) = Sound.of(object : PcmSource {
        override val channels = channels
        override val frames = frames
        override fun read(startFrame: Int, dest: ShortBuffer, frameCount: Int): Int {
            for (i in 0 until frameCount) repeat(channels) { dest.put((value(startFrame + i) * 32_767).toInt().toShort()) }
            return frameCount
        }
    })!!

    private fun tone(frames: Int, hz: Double = 480.0, level: Double = .5) = sound(frames) { level * sin(2 * PI * hz * it / 48_000) }
    private fun player(sample: SampleEdits, slot: Int = 0) = SamplePlayer().apply { set(slot, sample) }
    private fun SamplePlayer.run(frames: Int): FloatArray {
        val out = FloatArray(frames)
        val l = FloatArray(128); val r = FloatArray(128)
        for (at in 0 until frames step 128) {
            l.fill(0f); r.fill(0f)
            render(l, r, 128)
            for (i in 0 until minOf(128, frames - at)) out[at + i] = l[i]
        }
        return out
    }
    private fun rises(s: FloatArray) = (1 until s.size).count { s[it - 1] < 0 && s[it] >= 0 }

    @Test
    fun note_72_is_twice_as_fast() {
        val player = player(SampleEdits(tone(48_000)))
        player.on(0, 60, 100)
        val home = player.run(50_000)
        player.on(0, 72, 100)
        val high = player.run(50_000)
        assertTrue(abs(rises(home) - 479) <= 1 && abs(rises(high) - 479) <= 1)
        assertTrue(home.peak(46_000, 48_000) > .3f && high.peak(23_000, 24_000) > .3f)
        assertEquals(0f, high.peak(24_100))
    }

    @Test
    fun seventh_voice_steals_the_oldest() {
        val player = SamplePlayer()
        for (slot in 0..6) player.set(slot, SampleEdits(tone(480_000, 100.0 + slot)))
        for (slot in 0..6) { player.on(slot, 60, 100); player.run(256) }
        assertEquals(0b1111110, player.sounding)
        player.run(1_024)
        assertTrue(player.run(4_800).peak() > .3f)
    }

    @Test
    fun one_shot_loop_and_gate() {
        val short = tone(9_600)
        val once = player(SampleEdits(short))
        once.on(0, 60, 100); once.run(2_400); once.off(0, 60)
        assertTrue(once.run(2_400).peak() > .3f, "played once to the end")
        once.run(9_600)
        assertEquals(0, once.sounding)

        val held = player(SampleEdits(short, mode = SampleMode.GATE))
        held.on(0, 60, 100); held.run(2_400); held.off(0, 60); held.run(1_024)
        assertEquals(0f, held.run(1_024).peak())

        val again = player(SampleEdits(short, mode = SampleMode.LOOP))
        again.on(0, 60, 100); again.off(0, 60); again.run(48_000)
        assertTrue(again.run(4_800).peak() > .3f, "it goes on by itself")
        again.on(0, 60, 100); again.run(1_024)
        assertEquals(0f, again.run(4_800).peak(), "and the second tap stops it")
        again.on(0, 67, 100); again.run(30_000); again.off(0, 67); again.run(1_024)
        assertEquals(0f, again.run(4_800).peak(), "as a tune it ends with its key")
    }

    @Test
    fun reverse_and_normalize_do_not_change_the_original() {
        val rising = sound(9_600) { it / 9_600.0 * .2 }
        val before = ShortArray(9_600) { rising.pcm.get(it) }
        val edits = SampleEdits(rising, reversed = true, normalized = true)
        val player = player(edits)
        player.on(0, 60, 100)
        val out = player.run(9_600)
        assertTrue(out[1_000] > out[8_000] * 3, "backwards")
        assertTrue(out.peak() in .55f..0.7f, "and louder: ${out.peak()}")
        assertContentEquals(before, ShortArray(9_600) { rising.pcm.get(it) })
        assertEquals(SampleEdits(rising), edits.copy(reversed = false, normalized = false))
    }

    @Test
    fun start_after_end_is_refused() {
        val sound = tone(48_000)
        assertFailsWith<IllegalArgumentException> { SampleEdits(sound, 5_000, 4_000) }
        assertFailsWith<IllegalArgumentException> { SampleEdits(sound, 0, 48_001) }
        val crossed = SampleEdits(sound).trimmed(.9f, .2f)
        assertTrue(crossed.end - crossed.start >= 4_800, "fingers can cross, the sound cannot")
    }

    @Test
    fun trim_edges_do_not_click() {
        val player = player(SampleEdits(tone(48_000, 100.0), 1_113, 20_777))
        player.on(0, 60, 100)
        val out = player.run(24_064)
        val most = (1 until out.size).maxOf { abs(out[it] - out[it - 1]) }
        assertTrue(most < .5 * .8 / 144 * 1.3 + .5 * 2 * PI * 100 / 48_000, "$most")
        assertEquals(0f, out.peak(20_777 - 1_113 + 1))
    }

    @Test
    fun replacing_a_slot_while_it_plays_is_safe() {
        val player = player(SampleEdits(tone(480_000, 100.0)))
        player.on(0, 60, 100)
        val before = player.run(4_864)
        player.set(0, SampleEdits(tone(480, 900.0)))
        val after = player.run(4_864)
        assertTrue(abs(after[0] - before.last()) < .02f)
        assertEquals(0f, after.peak(1_000))
        player.on(0, 60, 100)
        assertTrue(player.run(480).peak() > .2f)
        player.set(0, null); player.on(0, 60, 100); player.run(1_024)
        assertEquals(0, player.sounding)
    }

    @Test
    fun through_the_engine_and_out() {
        val desk = Desk()
        desk.post(SetSample(3, SampleEdits(tone(48_000))), SampleOn(3))
        desk.run(4_800)
        assertEquals(1 shl 3, desk.engine.snapshot.soundsPlaying)
        assertTrue(desk.left.peak(0, 4_800) > .3f)
        desk.post(SilenceSamples); desk.run(2_400)
        assertEquals(0, desk.engine.snapshot.soundsPlaying)
    }

    // --- Taking sound in ---

    private fun SoundRecorder.feed(rate: Int, wide: Int, frames: Int, hz: Double = 480.0): Boolean {
        val block = ShortArray(441 * wide)
        var at = 0
        while (at < frames) {
            for (i in 0 until 441) for (c in 0 until wide) block[i * wide + c] = (12_000 * sin(2 * PI * hz * (at + i) / rate)).toInt().toShort()
            if (!write(block, 441, wide, rate)) return false
            at += 441
        }
        return true
    }

    @Test
    fun capture_stops_at_30_seconds() {
        val recorder = SoundRecorder(1)
        assertFalse(recorder.feed(48_000, 1, 48_000 * 40))
        assertTrue(recorder.full)
        assertEquals(30f, recorder.seconds)
        assertEquals(48_000 * 30, recorder.finish()!!.frames)
    }

    @Test
    fun other_rates_come_out_at_48_khz() {
        for ((rate, wide, channels) in listOf(Triple(44_100, 2, 2), Triple(44_100, 2, 1), Triple(16_000, 1, 1), Triple(96_000, 2, 2))) {
            val recorder = SoundRecorder(channels)
            assertTrue(recorder.feed(rate, wide, rate * 2))
            val sound = recorder.finish()!!
            assertTrue(abs(sound.frames - 96_000) < 700, "$rate: ${sound.frames}")
            val left = FloatArray(sound.frames) { sound.pcm.get(it * channels) / 32_768f }
            assertTrue(abs(rises(left) - 480 * sound.frames / 96_000 * 2) <= 4, "$rate keeps its pitch")
            val step = (100 until left.size).maxOf { abs(left[it] - left[it - 1]) }
            assertTrue(step < 12_000 / 32_768f * 2 * PI * 480 / 48_000 * 1.1, "$rate has no steps: $step")
        }
    }

    @Test
    fun knows_silence_and_shows_a_wave() {
        val recorder = SoundRecorder(2)
        recorder.write(ShortArray(96_000 * 2), 96_000, 2, 48_000)
        assertEquals(2f, recorder.silentSeconds)
        assertTrue(recorder.feed(48_000, 2, 48_000))
        assertEquals(0f, recorder.silentSeconds)
        assertTrue(recorder.recent().last() > .3f)
        assertNull(SoundRecorder(1).finish())
    }

    // --- Waiting for the first sound ---

    private fun SoundRecorder.feed(frames: Int, value: (Int) -> Double) {
        for (at in 0 until frames step 480) write(ShortArray(480) { (value(at + it) * 32_767).toInt().toShort() }, 480, 1, 48_000)
    }

    @Test
    fun recording_waits_for_the_first_sound_and_keeps_its_attack() {
        val dice = java.util.Random(4)
        val recorder = SoundRecorder(1, first = FirstSound.throughTheMic())
        recorder.feed(4_800) { .2 * sin(it / 9.0) } // his finger on the button
        recorder.feed(240_000) { dice.nextGaussian() * .003 + .004 * sin(2 * PI * 50 * it / 48_000) } // a room with a hum
        assertTrue(recorder.waiting && recorder.frames == 0 && recorder.seconds == 0f)
        assertNull(recorder.finish())
        assertTrue(recorder.recent().any { it > 0 }, "he still sees that Tomo listens")
        recorder.feed(48_000) { .3 * minOf(1.0, it / 200.0) * sin(2 * PI * 220 * it / 48_000) }
        assertFalse(recorder.waiting)
        val sound = recorder.finish()!!
        val begins = (0 until sound.frames).first { abs(sound.pcm.get(it).toInt()) > 1_500 }
        assertTrue(begins in 1_900..2_300 && sound.frames in 49_800..50_200, "$begins of ${sound.frames}")
    }

    @Test
    fun he_can_start_a_very_soft_sound_himself() {
        val recorder = SoundRecorder(1, first = FirstSound.throughTheMic())
        recorder.feed(48_000) { .002 * sin(it / 20.0) }
        recorder.startNow()
        recorder.feed(9_600) { .002 * sin(it / 20.0) }
        assertEquals(9_120, recorder.finish()!!.frames)
    }

    // --- The note it has ---

    private fun hz(note: Double) = 440 * 2.0.pow((note - 69) / 12)

    /** Like a plucked string: many overtones, a noisy start, and it dies away. */
    private fun pluck(note: Double, overtones: Int = 8, seconds: Double = 1.2) = java.util.Random(1).let { dice ->
        sound((48_000 * seconds).toInt()) { i ->
            val t = i / 48_000.0
            val tone = (1..overtones).sumOf { n -> sin(2 * PI * hz(note) * n * t) / n * kotlin.math.exp(-t * (2 + n)) }
            .3 * tone + dice.nextGaussian() * .1 * kotlin.math.exp(-t * 200)
        }
    }

    @Test
    fun finds_the_note_of_a_plucked_string_a_bass_a_flute_and_a_quiet_one() {
        for (note in listOf(28.0, 33.3, 40.0, 45.5, 52.0, 59.8, 64.0, 69.0, 76.2, 84.0)) {
            val found = pluck(note).findNote()
            assertTrue(found != null && abs(found - note) < .08, "$note: $found")
        }
        assertTrue(abs(tone(48_000, hz(74.0), .02).findNote()!! - 74) < .05)
        val room = java.util.Random(2)
        assertTrue(abs(sound(48_000) { .2 * sin(2 * PI * hz(57.0) * it / 48_000) + room.nextGaussian() * .01 }.findNote()!! - 57) < .05)
    }

    @Test
    fun a_clap_noise_a_gliding_voice_and_a_short_click_have_no_note() {
        val dice = java.util.Random(3)
        assertNull(sound(48_000) { dice.nextGaussian() * .1 }.findNote())
        assertNull(sound(48_000) { dice.nextGaussian() * .3 * kotlin.math.exp(-it / 1_500.0) }.findNote())
        var turn = 0.0
        assertNull(sound(48_000) { turn += 2 * PI * (120 + 260.0 * it / 48_000) / 48_000; .3 * sin(turn) }.findNote(), "a glide of more than an octave")
        assertNull(tone(1_000).findNote())
        assertNull(sound(48_000) { 0.0 }.findNote())
    }

    @Test
    fun every_key_plays_its_own_note_whatever_was_recorded() {
        for (recorded in listOf(43.0, 54.0, 61.4, 69.0)) {
            val sound = pluck(recorded, seconds = 3.0)
            val tune = tuneFor(sound.findNote()!!)
            assertTrue(tune in -600..600)
            for (key in listOf(55, 60, 64)) {
                val player = player(SampleEdits(sound, tuneCents = tune))
                player.on(0, key, 100)
                val out = player.run(48_000)
                val heard = sound(48_000) { out[it].toDouble() }.findNote()!!
                val off = (heard - key).mod(12.0).let { if (it > 6) it - 12 else it }
                assertTrue(abs(off) < .1, "recorded $recorded, key $key sounds $heard")
            }
        }
        assertEquals("A", noteWord(56.9))
        assertEquals("C", noteWord(71.6))
    }

    @Test
    fun its_own_pad_stays_as_it_was_recorded() {
        val sound = tone(48_000)
        val tuned = player(SampleEdits(sound, tuneCents = 300))
        tuned.on(0, ITS_PAD, 100)
        val plain = player(SampleEdits(sound))
        plain.on(0, HOME_NOTE, 100)
        assertContentEquals(plain.run(9_600), tuned.run(9_600))
        tuned.off(0, ITS_PAD)
        val loop = player(SampleEdits(sound, mode = SampleMode.LOOP, tuneCents = 300))
        loop.on(0, ITS_PAD, 100); loop.run(1_000)
        assertEquals(1, loop.sounding)
        loop.on(0, ITS_PAD, 100); loop.run(1_000)
        assertEquals(0, loop.sounding, "a second tap still stops it")
    }
}
