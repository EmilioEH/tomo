package com.emilioeh.tomo.audio.recorded

import com.emilioeh.tomo.audio.DrumVoices
import com.emilioeh.tomo.audio.Kit
import com.emilioeh.tomo.audio.PreviewSynth
import com.emilioeh.tomo.audio.SoundCharacter
import com.emilioeh.tomo.audio.peak
import com.emilioeh.tomo.contracts.DrumVoice
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.ShortBuffer
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PackTest {
    /** Two notes of one second, 480 Hz each, said to be A4 and a hard A4, a click before them. [late] is what a decoder may add. */
    private fun pcm(late: Int = 0, frames: Int = 110_000): ShortBuffer {
        val pcm = ByteBuffer.allocateDirect((frames + 2_400) * 2).order(ByteOrder.nativeOrder()).asShortBuffer()
        for (i in 0 until 24) pcm.put(480 + late + i, 26_000)
        for (i in 0 until 48_000) {
            pcm.put(4_800 + late + i, (8_000 * sin(2 * PI * i / 100)).toInt().toShort())
            pcm.put(53_760 + late + i, (16_000 * sin(2 * PI * i / 100)).toInt().toShort())
        }
        return pcm
    }

    private val index = "keys\nwhole 1 110000 480\nzone 0 127 1 90 69.000 4800 48000\nzone 0 127 91 127 69.000 53760 48000\n"
    private val pack = Pack("test")
    private val keys = Recorded(pack, level = 1.0, releaseFrames = 4_800, spare = SoundCharacter.SOFT_PIANO.keys)

    private fun PreviewSynth.heard(frames: Int): FloatArray {
        val left = FloatArray(frames)
        val right = FloatArray(frames)
        val a = FloatArray(128)
        val b = FloatArray(128)
        for (at in 0 until frames step 128) {
            a.fill(0f); b.fill(0f)
            render(a, b, 128)
            for (i in 0 until minOf(128, frames - at)) { left[at + i] = a[i]; right[at + i] = b[i] }
        }
        return left
    }

    private fun FloatArray.rounds() = (1 until size).count { this[it - 1] < 0 && this[it] >= 0 }

    @Test
    fun a_note_plays_its_recording_at_its_pitch() {
        assertTrue(pack.fill(index, pcm()))
        assertEquals(240, PreviewSynth(keys, keys).apply { press(69, 80) }.heard(24_000).rounds(), 2)
        assertEquals(480, PreviewSynth(keys, keys).apply { press(81, 80) }.heard(24_000).rounds(), 2)
        assertEquals(120, PreviewSynth(keys, keys).apply { press(57, 80) }.heard(24_000).rounds(), 2)
    }

    private fun assertEquals(wanted: Int, got: Int, off: Int) = assertTrue(abs(wanted - got) <= off, "$got in place of $wanted")

    @Test
    fun a_hard_touch_has_its_own_recording() {
        pack.fill(index, pcm())
        val soft = PreviewSynth(keys, keys).apply { press(69, 90) }.heard(4_800).peak()
        val hard = PreviewSynth(keys, keys).apply { press(69, 91) }.heard(4_800).peak()
        assertEquals(2f, hard / soft, .05f)
    }

    @Test
    fun it_starts_at_once_even_if_the_decoder_shifted_everything() {
        for (late in listOf(-300, 0, 700)) {
            assertTrue(pack.fill(index, pcm(late)))
            val heard = PreviewSynth(keys, keys).apply { press(69, 80) }.heard(4_800)
            assertTrue(heard.indexOfFirst { abs(it) > .01f } < 10, "$late")
        }
    }

    @Test
    fun an_instrument_in_several_files_is_put_right_file_by_file() {
        val both = ByteBuffer.allocateDirect(222_400 * 2).order(ByteOrder.nativeOrder()).asShortBuffer()
        both.put(0, pcm(late = 300), 0, 110_000).put(110_000, pcm(late = -200), 0, 110_000)
        assertTrue(pack.fill("keys\nwhole 1 220000 480\npart 0\npart 110000\nzone 0 60 1 127 69.000 4800 48000\nzone 61 127 1 127 69.000 114800 48000\n", both))
        for (note in listOf(57, 69)) {
            val heard = PreviewSynth(keys, keys).apply { press(note, 80) }.heard(4_800)
            assertTrue(heard.indexOfFirst { abs(it) > .01f } < 10, "$note")
        }
    }

    @Test
    fun until_it_is_there_and_after_it_is_gone_the_spare_plays() {
        assertFalse(pack.ready)
        val spare = PreviewSynth(SoundCharacter.SOFT_PIANO.keys, SoundCharacter.SOFT_PIANO.keys).apply { press(69, 80) }.heard(4_800)
        assertTrue(spare.contentEquals(PreviewSynth(keys, keys).apply { press(69, 80) }.heard(4_800)))
        pack.fill(index, pcm())
        val sounding = PreviewSynth(keys, keys).apply { press(69, 80) }
        pack.forget()
        assertTrue(sounding.heard(24_000).peak(12_000) > .1f, "a note that sounds keeps its recording")
        assertTrue(spare.contentEquals(PreviewSynth(keys, keys).apply { press(69, 80) }.heard(4_800)))
    }

    @Test
    fun what_does_not_fit_together_is_refused() {
        val empty = ByteBuffer.allocateDirect(220_000).order(ByteOrder.nativeOrder()).asShortBuffer()
        assertFalse(pack.fill(index, empty), "no click")
        assertFalse(pack.fill(index, pcm(frames = 102_000).apply { limit(100_000) }.slice()), "cut short")
        assertFalse(pack.fill("nonsense", pcm()))
        assertFalse(pack.ready)
    }

    @Test
    fun closing_the_hat_ends_the_open_one_and_versions_take_turns() {
        val kit = Pack("kit").apply { fill("kit chokes\nwhole 1 110000 480\nhit 2 127 4800 200\nhit 2 127 53760 200\nhit 3 127 4800 48000\n", pcm()) }
        val drums = DrumVoices().apply { use(Kit(kit, 1.0)) }
        val left = FloatArray(9_600)
        fun play(): FloatArray { left.fill(0f); drums.render(left, FloatArray(9_600), 9_600); return left }
        drums.hit(DrumVoice.CLAP, 100)
        assertTrue(play().peak(4_800) > .1f, "the open one rings")
        drums.hit(DrumVoice.CLOSED_HAT, 100)
        val first = play().peak(0, 200)
        assertEquals(0f, left.peak(2_000), "it is closed")
        drums.hit(DrumVoice.CLOSED_HAT, 100)
        assertTrue(play().peak(0, 200) != first, "not the same one twice")
        drums.hit(DrumVoice.KICK, 100)
        assertTrue(play().peak() > .1f, "a pad without a recording has Tomo's own")
    }
}
