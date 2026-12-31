package com.emilioeh.tomo.audio.sampler

import com.emilioeh.tomo.audio.peak
import com.emilioeh.tomo.audio.rmsDb
import com.emilioeh.tomo.audio.strengthAt
import com.emilioeh.tomo.contracts.PcmSource
import com.emilioeh.tomo.contracts.SampleMode
import java.nio.ShortBuffer
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

/** A sound that he moves up or down: like a tape, or as long as it was. */
class PitchTest {
    private fun sound(frames: Int, channels: Int = 1, value: (Int) -> Double) = Sound.of(object : PcmSource {
        override val channels = channels
        override val frames = frames
        override fun read(startFrame: Int, dest: ShortBuffer, frameCount: Int): Int {
            for (i in 0 until frameCount) repeat(channels) { dest.put((value(startFrame + i) * 32_767).toInt().toShort()) }
            return frameCount
        }
    })!!

    /** A voice or a string: many overtones on one note. */
    private fun sung(hz: Double, frames: Int = 72_000) = sound(frames) { i -> (1..8).sumOf { k -> sin(2 * PI * hz * k * i / 48_000 + k) / k } * .16 }
    private fun Sound.floats(side: Int = 0) = FloatArray(frames) { pcm.get(it * channels + side) / 32_768f }
    private fun SampleEdits.moved(steps: Int) = copy(pitchCents = steps * 100, keepsLength = true).withLength()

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
    fun like_a_tape_its_pad_and_its_keys_go_along() {
        val tone = sound(48_000) { .5 * sin(2 * PI * 480 * it / 48_000) }
        val up = SampleEdits(tone, pitchCents = 1_200)
        assertEquals(.5f, up.heardSeconds, 1e-4f)
        for ((note, frames) in listOf(ITS_PAD to 24_000, HOME_NOTE to 24_000, HOME_NOTE - 12 to 48_000)) {
            val player = SamplePlayer().apply { set(0, up); on(0, note, 100) }
            val heard = player.run(60_000)
            assertTrue(heard.peak(frames - 1_000, frames - 200) > .3f && heard.peak(frames + 200) == 0f, "note $note")
            assertEquals(479.0, rises(heard).toDouble(), 2.0)
        }
        assertEquals(2f, SampleEdits(tone, pitchCents = -1_200).heardSeconds, 1e-4f)
    }

    @Test
    fun it_keeps_its_length_and_only_its_note_moves() {
        for (hz in listOf(82.4, 220.0, 440.0)) for (steps in listOf(-12, -5, -1, 3, 7, 12)) {
            val sung = sung(hz)
            val before = sung.floats()
            val edits = SampleEdits(sung).moved(steps)
            val out = assertNotNull(edits.ready, "$hz $steps")
            assertEquals(72_000, out.frames)
            assertEquals(1.5f, edits.heardSeconds)
            val wave = out.floats()
            val pace = 2.0.pow(steps / 12.0)
            // Its overtones are where they belong, and nearly as strong: a wave that broke at every grain would smear them.
            for (k in 1..3) assertEquals(0.0, 20 * log10(wave.strengthAt(hz * pace * k, 4_800, 66_000) / before.strengthAt(hz * k, 4_800, 66_000)), 2.5, "$hz $steps overtone $k")
            // As even as before: no holes and no bumps where grains meet.
            val levels = (4_800 until 66_000 step 2_400).map { wave.rmsDb(it, it + 4_800) }
            assertTrue(levels.max() - levels.min() < 2, "$hz $steps: ${levels.max() - levels.min()} dB")
            assertEquals(before.rmsDb(4_800, 66_000), levels.average(), .8, "$hz $steps is as loud")
        }
    }

    @Test
    fun drums_stay_in_time_and_sharp() {
        val hits = listOf(0, 12_000, 18_000, 24_000, 36_000, 45_000)
        val loop = sound(48_000) { i -> hits.filter { it <= i }.maxOf { it }.let { from -> val t = (i - from) / 48_000.0; exp(-t * 30) * (.5 * sin(2 * PI * 180 * t) + .3 * Random(i).nextDouble(-1.0, 1.0) * exp(-t * 60)) } }
        for (steps in listOf(-7, -3, 4, 9)) {
            val out = SampleEdits(loop).moved(steps).ready!!.floats()
            val was = loop.floats()
            for (hit in hits.drop(1)) {
                assertTrue(out.peak(hit - 700, hit - 100) < .1f, "$steps: nothing of the next drum before $hit")
                assertTrue(out.peak(hit, hit + 480) > was.peak(hit, hit + 480) * .8f, "$steps: it hits as hard at $hit")
            }
        }
    }

    @Test
    fun both_sides_stay_together_and_backwards_works_too() {
        val wide = sound(48_000, 2) { .4 * sin(2 * PI * 300 * it / 48_000) }
        val edits = SampleEdits(wide, 4_800, 40_000, reversed = true).moved(5)
        val out = edits.ready!!
        assertEquals(35_200, out.frames)
        assertTrue(out.floats(0).contentEquals(out.floats(1)))
        val player = SamplePlayer().apply { set(0, edits); on(0, ITS_PAD, 100) }
        val heard = player.run(40_000)
        assertTrue(heard.peak(34_000, 34_900) > .2f && heard.peak(35_300) == 0f)
        assertEquals(300 * 2.0.pow(5 / 12.0) * 35_200 / 48_000, rises(heard).toDouble(), 3.0)
    }

    @Test
    fun what_was_made_only_counts_for_the_same_piece_and_height() {
        val made = SampleEdits(sung(220.0)).moved(4)
        assertFalse(made.waitsForLength)
        assertSame(made, made.withLength())
        assertTrue(made.copy(pitchCents = 500).waitsForLength)
        assertTrue(made.trimmed(.2f, .8f).waitsForLength)
        assertFalse(made.copy(pitchCents = 0).waitsForLength, "as recorded there is nothing to make")
        assertFalse(made.copy(keepsLength = false).waitsForLength)
        assertFalse(made.copy(reversed = true, mode = SampleMode.LOOP, tuneCents = 30).waitsForLength)
    }

    @Test
    fun what_sounds_already_goes_up_without_a_break() {
        val tone = SampleEdits(sound(48_000) { .5 * sin(2 * PI * 200 * it / 48_000) }, mode = SampleMode.LOOP)
        val player = SamplePlayer().apply { set(0, tone); on(0, ITS_PAD, 100) }
        assertEquals(20.0, rises(player.run(4_800)).toDouble(), 1.0)
        player.set(0, tone.copy(pitchCents = 1_200))
        assertEquals(40.0, rises(player.run(4_800)).toDouble(), 1.0)
        // In its length it is another recording, which takes over where this one is.
        player.set(0, tone.moved(12))
        assertTrue(player.run(960).peak() < .5f)
        assertEquals(1, player.sounding)
        assertEquals(40.0, rises(player.run(4_800)).toDouble(), 1.0)
        // Another cut is another sound, so this one ends.
        player.set(0, tone.trimmed(.1f, .5f))
        player.run(1_024)
        assertEquals(0f, player.run(1_024).peak())
    }
}
