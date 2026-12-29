package com.emilioeh.tomo.audio.check

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class TestSoundsTest {
    private fun render(frames: Int, block: Int, make: (FloatArray, Int, Long) -> Unit): FloatArray {
        val all = FloatArray(frames * 2)
        val out = FloatArray(block * 2)
        var at = 0
        while (at < frames) {
            val count = minOf(block, frames - at)
            make(out, count, at.toLong())
            out.copyInto(all, at * 2, 0, count * 2)
            at += count
        }
        return all
    }

    @Test
    fun click_train_is_found_where_it_says_it_is() {
        val train = ClickTrain(count = 20, firstFrame = 12_000, gapFrames = 24_000)
        val stereo = render(train.totalFrames, 256, train::render)
        val left = FloatArray(train.totalFrames) { stereo[it * 2] }

        val found = findOnsets(left, 48_000, highPassHz = 1_000.0)

        assertEquals(20, train.starts.size)
        assertEquals(20, found.size)
        train.starts.zip(found).forEach { (e, f) -> assertTrue(abs(e - f) <= 48) }
    }

    @Test
    fun any_block_size_gives_the_same_sound() {
        val train = ClickTrain(count = 3, firstFrame = 100, gapFrames = 700)
        assertContentEquals(render(2_000, 2_000, train::render), render(2_000, 37, train::render))
        assertContentEquals(render(2_000, 2_000, ::renderTone), render(2_000, 37, ::renderTone))
    }

    @Test
    fun the_tone_is_steady_and_not_too_loud_and_starts_softly() {
        val tone = render(96_000, 256, ::renderTone)
        assertTrue(tone.maxOf { abs(it) } in 0.1f..0.3f)
        assertTrue(abs(tone[200]) < 0.02f, "fades in, so it does not click")
    }
}
