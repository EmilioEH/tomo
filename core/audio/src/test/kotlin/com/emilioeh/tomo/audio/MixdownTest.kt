package com.emilioeh.tomo.audio

import com.emilioeh.tomo.audio.fx.FxKnob
import com.emilioeh.tomo.audio.fx.FxPreset
import com.emilioeh.tomo.audio.fx.WHOLE_KNOBS
import com.emilioeh.tomo.audio.fx.SetFx
import com.emilioeh.tomo.audio.tape.Desk
import com.emilioeh.tomo.audio.tape.SetTapePlaying
import com.emilioeh.tomo.contracts.PcmSource
import com.emilioeh.tomo.fakes.TonePcmSource
import java.nio.ShortBuffer
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class MixdownTest {
    private fun desk(preset: FxPreset) = Desk().apply {
        engine.loadTrack(0, TonePcmSource(110.0, 2, 384_000), 4, 120.0, .8f, false, 1f, hasPhone = true, hasFm1 = false)
        engine.loadTrack(1, TonePcmSource(275.0, 2, 192_000), 2, 120.0, .5f, false, 1f, hasPhone = false, hasFm1 = true)
        engine.loadTrack(2, TonePcmSource(3_000.0, 2, 192_000), 2, 120.0, .5f, true, 1f, hasPhone = false, hasFm1 = true)
        preset.knobs.forEach { (knob, value) -> post(SetFx(knob, value)) }
        run(48_000) // so that every knob has arrived
    }

    private fun FxPreset.saved() = knobs.mapKeys { it.key.id }
    private fun PcmSource.all(from: Int = 0, count: Int = frames - from): FloatArray {
        val out = ShortBuffer.allocate(count * 2)
        var at = 0
        while (at < count) { val got = read(from + at, out, minOf(5_000, count - at)); check(got > 0); at += got }
        return FloatArray(count) { out.get(it * 2) / 32_767f }
    }

    @Test
    fun mixdown_matches_what_plays() {
        for (preset in listOf(FxPreset.CLEAN, FxPreset.DUB_ECHO)) {
            val desk = desk(preset)
            desk.engine.freezeTracks().use { frozen ->
                val mix = mixdown(frozen, preset.saved(), 120.0, 2).all()
                val at = desk.frame.toInt()
                desk.post(SetTapePlaying(true))
                desk.run(760_000)
                // The tape's wobble is somewhere else each time, so with it only longer stretches can be compared.
                val (stretch, near) = if (preset == FxPreset.CLEAN) 48_000 to .1 else 336_000 to .5
                for (from in 48_000..720_000 - stretch step stretch) {
                    val live = desk.left.rmsDb(at + from + desk.limiter, at + from + desk.limiter + stretch)
                    val made = mix.rmsDb(from, from + stretch)
                    assertTrue(abs(live - made) < near, "$preset, from $from: $live and $made")
                }
            }
        }
    }

    @Test
    fun tail_is_included() {
        val desk = desk(FxPreset.DREAMY_HARP)
        desk.engine.freezeTracks().use { frozen ->
            val wet = mixdown(frozen, FxPreset.DREAMY_HARP.saved(), 120.0, 1)
            assertEquals(384_000 + 240_000, wet.frames)
            val sound = wet.all()
            assertTrue(sound.peak(384_000 + 24_000, 384_000 + 48_000) > .01f, "it rings on")
            assertTrue(sound.peak(wet.frames - 100) < .001f, "and ends in silence")
            assertEquals(384_000 * 4 + 4_800, mixdown(frozen, FxPreset.CLEAN.saved(), 120.0, 4).frames)
        }
    }

    @Test
    fun reading_twice_gives_the_same() {
        val desk = desk(FxPreset.WARM_CASSETTE)
        desk.engine.freezeTracks().use { frozen ->
            val mix = mixdown(frozen, FxPreset.WARM_CASSETTE.saved(), 96.0, 1)
            val first = mix.all(0, 100_000)
            assertContentEquals(first, mix.all(0, 100_000))
            assertEquals(480_000 + 240_000, mix.frames)
        }
    }

    @Test
    fun it_is_much_faster_than_playing() {
        val desk = desk(FxPreset.DUB_ECHO)
        desk.engine.freezeTracks().use { frozen ->
            mixdown(frozen, FxPreset.DUB_ECHO.saved(), 120.0, 1).all()
            val from = System.nanoTime()
            mixdown(frozen, FxPreset.DUB_ECHO.saved(), 120.0, 4).all()
            val seconds = (System.nanoTime() - from) / 1e9
            assertTrue(seconds < 37 / 5.0, "$seconds s for 37 s of music")
        }
        WHOLE_KNOBS.forEach { knob -> assertTrue(FxPreset.CLEAN.knobs.getValue(knob) == knob.start || knob == FxKnob.ECHO_TIME) }
    }
}
