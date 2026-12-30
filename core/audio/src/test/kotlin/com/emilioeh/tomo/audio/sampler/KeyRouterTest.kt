package com.emilioeh.tomo.audio.sampler

import com.emilioeh.tomo.audio.EngineCommand
import com.emilioeh.tomo.audio.tape.Desk
import com.emilioeh.tomo.contracts.SampleMode
import com.emilioeh.tomo.fakes.TonePcmSource
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class KeyRouterTest {
    private val posted = mutableListOf<EngineCommand>()
    private val keys = KeyRouter { posted.add(it) }

    @Test
    fun piano_keys_play_notes() {
        keys.slot = 2
        keys.onNote(1, 64, 90, 0)
        keys.slot = 5 // he picks another sound while the key is down
        keys.onNote(1, 67, 80, 1)
        keys.onNote(1, 64, 0, 2)
        keys.onNote(1, 67, 0, 3)
        keys.onNote(1, 67, 0, 4)
        assertEquals(listOf(SampleOn(2, 64, 90), SampleOn(5, 67, 80), SampleOff(2, 64), SampleOff(5, 67)), posted)
    }

    @Test
    fun unplug_lets_go() {
        keys.onNote(1, 60, 90, 0)
        keys.onNote(1, 64, 90, 0)
        posted.clear()
        keys.onReleaseAll()
        assertEquals(listOf<EngineCommand>(SampleOff(0, 60), SampleOff(0, 64)), posted)
    }

    @Test
    fun burst_of_200_notes_drops_none_and_never_blocks_midi() {
        val desk = Desk()
        desk.post(SetSample(0, SampleEdits(Sound.of(TonePcmSource(220.0, 1, 48_000))!!, mode = SampleMode.GATE)))
        desk.run(128)
        var refused = 0
        val router = KeyRouter { command -> desk.engine.post(command).also { if (!it) refused++ } }
        val from = System.nanoTime()
        for (i in 0 until 200) router.onNote(1, 36 + i % 60, 100, 0)
        for (i in 0 until 60) router.onNote(1, 36 + i, 0, 0)
        assertTrue(System.nanoTime() - from < 50_000_000)
        assertEquals(0, refused)
        desk.run(4_800)
        assertEquals(0, desk.engine.snapshot.soundsPlaying, "every one was let go")
    }
}
