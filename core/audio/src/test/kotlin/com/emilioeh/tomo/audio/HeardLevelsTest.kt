package com.emilioeh.tomo.audio

import com.emilioeh.tomo.audio.HeardLevels.Companion.HIGH
import com.emilioeh.tomo.audio.HeardLevels.Companion.LOW
import com.emilioeh.tomo.audio.HeardLevels.Companion.RANGES
import com.emilioeh.tomo.audio.groove.PlayPart
import com.emilioeh.tomo.contracts.GroovePart
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** What Tomo dances to: every track by itself, at the moment it is heard. */
class HeardLevelsTest {
    private val engine = KotlinDspEngine()
    private val out = FloatArray(BLOCK * 2)
    private var frames = 0L

    /** Sound that is on its way for a fifth of a second, as over Bluetooth. */
    private fun run(seconds: Double) = repeat((seconds * SAMPLE_RATE / BLOCK).toInt()) {
        engine.renderBlock(out, BLOCK, frames * 1_000_000_000L / SAMPLE_RATE + LATE)
        frames += BLOCK
    }

    /** The loudest of each sound and range since moment [from], and when that was. */
    private fun loudest(from: Long, levels: HeardLevels = engine.levels): Pair<FloatArray, LongArray> {
        val most = FloatArray(levels.sounds * RANGES)
        val at = LongArray(most.size)
        val now = FloatArray(most.size)
        for (i in from until levels.written) {
            assertTrue(levels.copy(i, now))
            for (k in most.indices) if (now[k] > most[k]) { most[k] = now[k]; at[k] = levels.heardAt(i)!! }
        }
        return most to at
    }

    private fun of(part: GroovePart, range: Int) = part.ordinal * RANGES + range

    @Test
    fun each_track_is_heard_by_itself_and_at_its_time() {
        run(.5)
        val from = engine.levels.written
        val struck = frames * 1_000_000_000L / SAMPLE_RATE + LATE
        engine.post(PlayPart(GroovePart.DRUMS, 0, null, 110)) // the kick
        run(.3)
        val (drums, at) = loudest(from)
        assertTrue(drums[of(GroovePart.DRUMS, LOW)] > .05f, "${drums.toList()}")
        assertTrue(at[of(GroovePart.DRUMS, LOW)] - struck in -15_000_000..90_000_000, "it is as late as the sound itself: ${(at[of(GroovePart.DRUMS, LOW)] - struck) / 1e6} ms")
        for (part in GroovePart.entries - GroovePart.DRUMS) assertEquals(0f, drums[of(part, LOW)], "$part is silent")

        run(2.0)
        val then = engine.levels.written
        engine.post(PlayPart(GroovePart.DRUMS, 2, null, 110)) // the hi-hat
        run(.3)
        val (hat, _) = loudest(then)
        assertTrue(hat[of(GroovePart.DRUMS, HIGH)] > 4 * hat[of(GroovePart.DRUMS, LOW)], "a hi-hat is bright: ${hat.take(3)}")
    }

    @Test
    fun it_forgets_only_what_was_long_ago() {
        run(4.0)
        val levels = engine.levels
        assertTrue(levels.oldest > 0)
        assertNull(levels.heardAt(levels.oldest - 1))
        assertNull(levels.heardAt(levels.written))
        val room = (levels.heardAt(levels.written - 1)!! - levels.heardAt(levels.oldest)!!) / 1e9
        assertTrue(room > 2, "$room s are longer than any way to his ears")
        assertFalse(levels.copy(levels.oldest - 1, FloatArray(levels.sounds * RANGES)))
    }

    @Test
    fun the_fm1_is_heard_when_it_sounded() {
        engine.fm1Input.open(48_000, 2)
        val tone = ShortArray(960) { if (it / 2 % 48 < 24) 8_000 else -8_000 }
        repeat(100) {
            engine.fm1Input.write(tone, 480, frames * 1_000_000_000L / SAMPLE_RATE - 30_000_000)
            run(.01)
        }
        val fm1 = engine.fm1Levels
        assertTrue(fm1.written > 50)
        assertTrue(loudest(fm1.written - 20, fm1).first.max() > .1f)
        // It came out of the FM-1 itself long before the phone could play it.
        val late = fm1.heardAt(fm1.written - 1)!! - frames * 1_000_000_000L / SAMPLE_RATE
        assertTrue(late in -120_000_000L..0L, "${late / 1e6} ms")
    }

    private companion object {
        const val BLOCK = 240
        const val LATE = 200_000_000L
    }
}
