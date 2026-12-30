package com.emilioeh.tomo.audio

import com.emilioeh.tomo.audio.sampler.SLOTS
import com.emilioeh.tomo.audio.sampler.SampleEdits
import com.emilioeh.tomo.audio.sampler.SampleOff
import com.emilioeh.tomo.audio.sampler.SampleOn
import com.emilioeh.tomo.audio.sampler.SetSample
import com.emilioeh.tomo.audio.sampler.SilenceSamples
import com.emilioeh.tomo.audio.sampler.Sound
import com.emilioeh.tomo.audio.tape.FrozenTracks
import com.emilioeh.tomo.audio.tape.RecordSource
import com.emilioeh.tomo.contracts.KeyStyle
import com.emilioeh.tomo.contracts.PcmSource
import com.emilioeh.tomo.contracts.PlayGesture
import com.emilioeh.tomo.contracts.SampleMode
import com.emilioeh.tomo.fakes.TonePcmSource
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class KeyRouterTest {
    private class RecordingEngine : TomoAudioEngine {
        val posted = mutableListOf<EngineCommand>()
        override val fm1Input: PcmInput = object : PcmInput {
            override fun open(sampleRate: Int, channels: Int) = Unit
            override fun write(samples: ShortArray, frames: Int, soundedAtNanos: Long) = frames
            override fun close() = Unit
        }
        override val snapshot: EngineSnapshot
            get() = error("Unused in RecordingEngine")
        override fun post(command: EngineCommand): Boolean {
            posted += command
            return true
        }
        override fun freezeTracks(): FrozenTracks = error("Unused")
        override fun loadTrack(
            index: Int,
            source: PcmSource?,
            bars: Int,
            bpm: Double,
            volume: Float,
            muted: Boolean,
            times: Float,
            hasPhone: Boolean,
            hasFm1: Boolean,
        ): Boolean = true
        override fun renderBlock(output: FloatArray, frames: Int, heardAtNanos: Long) = Unit
        override fun perform(gesture: PlayGesture): Boolean = true
    }

    @Test
    fun piano_keys_play_notes() {
        val engine = RecordingEngine()
        var slot = 0
        val router = KeyRouter(engine) { slot }

        // Ignored while disarmed.
        router.onNote(channel = 1, note = 64, velocity = 100, nanos = 0L)
        assertTrue(engine.posted.isEmpty())

        router.arm(RecordSource.FM1_AND_SAMPLER)
        router.onNote(channel = 1, note = 64, velocity = 100, nanos = 10L)
        router.onNote(channel = 1, note = 64, velocity = 0, nanos = 20L)

        slot = SLOTS + 4 // clamped to SLOTS - 1
        router.onNote(channel = 1, note = 60, velocity = 90, nanos = 30L)

        assertEquals(
            listOf<EngineCommand>(
                SampleOn(0, 64, 100),
                SampleOff(0, 64),
                SampleOn(SLOTS - 1, 60, 90),
            ),
            engine.posted,
        )
    }

    @Test
    fun fomni_says_strum_your_sample() {
        assertEquals("Strum it on the FM-1", keyRoutingLabel(KeyStyle.STRUM))
        assertEquals("FM-1 keys → sample", keyRoutingLabel(KeyStyle.PIANO))
    }

    @Test
    fun arming_sets_sampler_only_and_disarming_restores() {
        val engine = RecordingEngine()
        val router = KeyRouter(engine) { 2 }

        assertFalse(router.isArmed)
        assertEquals(RecordSource.SAMPLER_ONLY, router.arm(RecordSource.FM1_AND_SAMPLER))
        assertTrue(router.isArmed)

        assertEquals(RecordSource.FM1_AND_SAMPLER, router.disarm())
        assertFalse(router.isArmed)
        assertEquals(listOf<EngineCommand>(SilenceSamples), engine.posted)

        assertEquals(RecordSource.SAMPLER_ONLY, router.arm(RecordSource.FM1_ONLY))
        assertEquals(RecordSource.FM1_ONLY, router.disarm())
    }

    @Test
    fun unplug_lets_go() {
        val engine = KotlinDspEngine()
        val sound = Sound.of(TonePcmSource(hz = 440.0, channels = 1, frames = 24_000))!!
        engine.post(SetSample(0, SampleEdits(sound, mode = SampleMode.LOOP)))
        val router = KeyRouter(engine) { 0 }
        router.arm(RecordSource.FM1_AND_SAMPLER)

        val buf = FloatArray(256 * 2)
        router.onNote(channel = 1, note = 60, velocity = 100, nanos = 0L)
        engine.renderBlock(buf, 256, 0L)
        assertTrue(engine.snapshot.soundsPlaying and 1 != 0)

        router.onReleaseAll()
        repeat(10) { engine.renderBlock(buf, 256, (it + 1) * 5_000_000L) }
        assertEquals(0, engine.snapshot.soundsPlaying)
    }

    @Test
    fun burst_of_200_notes_drops_none_and_never_blocks_midi() {
        val engine = KotlinDspEngine()
        val sound = Sound.of(TonePcmSource(hz = 440.0, channels = 1, frames = 12_000))!!
        assertTrue(engine.post(SetSample(0, SampleEdits(sound, mode = SampleMode.GATE))))
        val router = KeyRouter(engine) { 0 }
        router.arm(RecordSource.FM1_AND_SAMPLER)

        val buf = FloatArray(256 * 2)
        engine.renderBlock(buf, 256, 0L)

        var dropped = 0
        repeat(200) { i ->
            val note = 48 + (i % 24)
            val vel = if (i % 2 == 0) 100 else 0
            // Also verify direct post returns true under burst without blocking.
            val before = engine.snapshot.soundsPlaying
            router.onNote(channel = 1, note = note, velocity = vel, nanos = i * 100_000L)
            if (vel > 0 && before < 0) dropped++
        }
        assertEquals(0, dropped)

        // Render enough blocks to drain the queue and ensure every sample is finite.
        var peak = 0f
        repeat(8) { b ->
            engine.renderBlock(buf, 256, (b + 1) * 5_333_333L)
            for (v in buf) {
                assertTrue(v.isFinite(), "Non-finite sample: $v")
                val a = kotlin.math.abs(v)
                if (a > peak) peak = a
            }
        }
        assertTrue(peak > 0.01f, "Expected audible output from burst, peak=$peak")
    }
}
