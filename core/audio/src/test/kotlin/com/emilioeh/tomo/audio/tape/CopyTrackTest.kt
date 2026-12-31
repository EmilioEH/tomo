package com.emilioeh.tomo.audio.tape

import com.emilioeh.tomo.audio.SetRunning
import com.emilioeh.tomo.fakes.TonePcmSource
import com.emilioeh.tomo.contracts.DrumVoice
import com.emilioeh.tomo.contracts.PlayGesture
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** A copied track plays the same recording, until one of the two is changed. */
class CopyTrackTest {
    private fun desk() = Desk().apply {
        assertTrue(engine.loadTrack(0, TonePcmSource(220.0, 2, 192_000), 2, 120.0, .4f, false, 1f, hasPhone = true, hasFm1 = false))
        run(1_024)
        post(SetRunning(true), SetTapePlaying(true))
        run(48_000)
    }

    @Test
    fun it_goes_on_in_step_with_its_loudness_and_shares_the_recording() {
        val desk = desk()
        val before = desk.tapeOf(0)
        assertTrue(desk.engine.copyTrack(0, 5))
        desk.run(48_000)
        assertEquals(desk.loop(0).bars, desk.loop(5).bars)
        assertEquals(.4f, desk.loop(5).volume)
        assertEquals(LoopState.PLAYING, desk.loop(5).state)
        assertContentEquals(before, desk.tapeOf(5))
    }

    @Test
    fun each_goes_its_own_way() {
        val desk = desk()
        assertTrue(desk.engine.copyTrack(0, 5))
        desk.run(1_024)
        val before = desk.tapeOf(0)
        desk.post(SetOverdub(5, true))
        desk.run(24_000)
        desk.play(PlayGesture.Drum(DrumVoice.SNARE))
        desk.run(48_000)
        desk.post(SetOverdub(5, false))
        desk.run(96_000)
        assertContentEquals(before, desk.tapeOf(0), "what goes on the copy is not on the first one")
        assertFalse(before.contentEquals(desk.tapeOf(5)))
        desk.post(Undo(5))
        desk.run(4_096)
        assertContentEquals(before, desk.tapeOf(5))

        desk.post(ClearTrack(0))
        desk.run(192_000)
        assertEquals(LoopState.EMPTY, desk.loop(0).state)
        assertContentEquals(before, desk.tapeOf(5), "the copy is still whole")
        desk.post(ClearTrack(5))
        desk.run(4_096)
        assertEquals(LoopState.EMPTY, desk.loop(5).state)
    }

    @Test
    fun nothing_comes_of_an_empty_track_or_of_itself() {
        val desk = desk()
        assertFalse(desk.engine.copyTrack(1, 5))
        assertFalse(desk.engine.copyTrack(0, 0))
        assertFalse(desk.engine.copyTrack(0, 8))
        assertFalse(desk.engine.copyTrack(-1, 5))
    }
}
