package com.emilioeh.tomo.data.audio

import android.media.MediaCodec
import com.emilioeh.tomo.audio.sampler.SoundRecorder
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** What happens around Android's own decoder. That it opens each kind of file is checked on an Android phone or emulator. */
class FileSampleTest {
    private fun recorded(level: Int, seconds: Int) = SoundRecorder(1).apply {
        val second = ShortArray(48_000) { if (it % 100 < 50) level.toShort() else (-level).toShort() }
        repeat(seconds) { write(second, second.size, 1, 48_000) }
    }

    @Test
    fun long_file_offers_the_first_30_seconds() {
        val recorder = recorded(9_000, 40)
        val ready = assertIs<FileSound.Ready>(judge(recorder.finish(), "Rain", recorder.full))
        assertTrue(ready.longer)
        assertEquals(30 * 48_000, ready.sound.frames)
        assertEquals(false, assertIs<FileSound.Ready>(recorded(9_000, 2).run { judge(finish(), "Rain", full) }).longer)
    }

    @Test
    fun broken_or_silent_file_says_so() {
        assertContains(assertIs<FileSound.Problem>(judge(null, "x", false)).words, "can't read")
        assertContains(assertIs<FileSound.Problem>(judge(recorded(3, 1).finish(), "x", false)).words, "silent")
    }

    @Test
    fun names_fit_on_a_pad() {
        assertEquals("Maxine laughs", soundName("Maxine_laughs.m4a"))
        assertEquals("Sound", soundName(null))
        assertEquals("Sound", soundName(".wav"))
        assertEquals(24, soundName("a".repeat(80) + ".mp3").length)
        assertEquals("rain", soundName("document/rain.ogg"))
    }

    @Test
    fun both_ways_android_gives_samples() {
        val shorts = ByteBuffer.allocateDirect(12).order(ByteOrder.nativeOrder()).apply { asShortBuffer().put(shortArrayOf(9, 1, -2, 3, 9, 9)) }
        assertContentEquals(shortArrayOf(1, -2, 3), samplesOf(shorts, MediaCodec.BufferInfo().apply { offset = 2; size = 6 }, float = false))
        val floats = ByteBuffer.allocateDirect(12).order(ByteOrder.nativeOrder()).apply { asFloatBuffer().put(floatArrayOf(0f, .5f, -2f)) }
        assertContentEquals(shortArrayOf(0, 16_383, -32_767), samplesOf(floats, MediaCodec.BufferInfo().apply { offset = 0; size = 12 }, float = true))
    }
}
