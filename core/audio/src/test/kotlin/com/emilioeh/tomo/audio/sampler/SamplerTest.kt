package com.emilioeh.tomo.audio.sampler

import com.emilioeh.tomo.audio.peak
import com.emilioeh.tomo.audio.tape.Desk
import com.emilioeh.tomo.contracts.PcmSource
import com.emilioeh.tomo.contracts.SampleMode
import java.nio.ShortBuffer
import kotlin.math.PI
import kotlin.math.abs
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
}
