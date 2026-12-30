package com.emilioeh.tomo.audio.tape

import com.emilioeh.tomo.audio.SetRunning
import com.emilioeh.tomo.audio.peak
import com.emilioeh.tomo.contracts.DrumVoice
import com.emilioeh.tomo.contracts.PlayGesture.Drum
import com.emilioeh.tomo.contracts.PlayGesture.Pad
import java.nio.ByteBuffer
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The first recording of sound in an empty jam. */
class FirstRecordingTest {
    private val kick = Drum(DrumVoice.KICK)

    /** Kicks [each] frames apart, and he stops [stop] frames after the first one. Gives the frame of the first. */
    private fun played(desk: Desk, count: Int, each: Int, stop: Int, track: Int = 0): Long {
        desk.post(RecordFirst(track))
        desk.run(96_000)
        assertEquals(LoopState.WAITING, desk.loop(track).state)
        assertEquals(0f, desk.loop(track).firstSeconds)
        val from = desk.frame
        for (i in 0 until count) {
            desk.runTo(from + i.toLong() * each)
            desk.play(kick)
        }
        desk.runTo(from + stop)
        desk.post(TapTrack(track))
        return from
    }

    @Test
    fun it_waits_then_loops_what_he_played_at_his_tempo() {
        for (out in listOf(0.0, 35.0)) for (off in listOf(-1_500, 0, 4_000)) {
            val desk = Desk(outMs = out)
            // Eight kicks, 100 to the minute.
            val from = played(desk, 8, 28_800, 8 * 28_800 + off)
            desk.run(12_000)
            assertEquals(LoopState.PLAYING, desk.loop(0).state)
            assertEquals(2, desk.loop(0).bars)
            assertEquals(2, desk.tape.loopBars)
            assertEquals(100.0, desk.engine.snapshot.clock.bpm, .5)
            desk.runTo(from + 3 * 8 * 28_800)
            // The kick at the very start of a round that he was late for is over, so look from the second one on.
            val found = onsets({ desk.left[from.toInt() + desk.limiter + it] }, 3 * 8 * 28_800 - 2_000, loud = .1f, quiet = 9_000)
            for (i in 0 until 23) if (i != 8) assertTrue(found.any { abs(it - i * 28_800) < 400 }, "out $out, off $off, kick $i: $found")
        }
    }

    @Test
    fun what_is_on_tape_is_what_he_played_and_the_seam_does_not_click() {
        val desk = Desk(outMs = 20.0)
        desk.post(RecordFirst(2)); desk.run(48_000)
        desk.play(Pad(57, 100)); desk.run(100_000)
        desk.post(TapTrack(2)); desk.run(300_000)
        val tape = desk.tapeOf(2)
        assertTrue(abs(tape.size - 100_000) < 400, "just as long as he played: ${tape.size}")
        val step = (1 until tape.size).maxOf { abs(tape[it] - tape[it - 1]) }
        assertTrue(abs(tape.first() - tape.last()) <= step)
        val heard = (150_000 until 440_000).maxOf { abs(desk.left[it] - desk.left[it - 1]) }
        val live = (48_000 until 140_000).maxOf { abs(desk.left[it] - desk.left[it - 1]) }
        assertTrue(heard < live * 1.4, "$heard against $live")
        val loop = desk.loop(2)
        assertTrue(loop.hasPhone && !loop.hasFm1 && loop.peaks!!.max() > .05f && loop.canUndo)
        desk.post(Undo(2)); desk.run(1_000)
        assertEquals(LoopState.EMPTY, desk.loop(2).state)
    }

    @Test
    fun the_fm1s_first_note_starts_it_and_lines_up() {
        val desk = Desk(outMs = 30.0, fm1LateMs = 25.0)
        val first = 120_000L
        desk.fm1 = { frame -> if (frame >= first && (frame - first) % 24_000 < 3_000) (.4 * sin(2 * PI * 220 * (frame - first) / 48_000)).toFloat() else 0f }
        desk.run(30_000)
        desk.post(RecordFirst(0)); desk.runTo(first - 1_000)
        assertEquals(LoopState.WAITING, desk.loop(0).state)
        desk.runTo(first + 8 * 24_000)
        desk.post(TapTrack(0))
        desk.run(20_000)
        val loop = desk.loop(0)
        assertTrue(loop.hasFm1 && !loop.hasPhone && loop.bars == 2, "${loop.bars}")
        assertEquals(120.0, desk.engine.snapshot.clock.bpm, .5)
        // Bar 1 of the loop is made when his finger would come down again.
        assertTrue(abs(desk.barOneFrame() - (first + 8 * 24_000)) < 300, "${desk.barOneFrame() - first - 8 * 24_000}")
    }

    @Test
    fun shorter_than_a_bar_goes_round_until_it_is_one() {
        val desk = Desk()
        played(desk, 2, 18_000, 36_000)
        desk.run(200_000)
        val tape = desk.tapeOf(0)
        assertTrue(abs(tape.size - 72_000) < 200, "${tape.size}")
        val found = onsets({ tape[it] / 16_384f }, tape.size, loud = .15f, quiet = 3_000)
        assertEquals(4, found.size, "$found")
    }

    @Test
    fun only_an_empty_jam_that_stands_still_waits() {
        val desk = Desk()
        desk.post(SetRunning(true), RecordFirst(0)); desk.run(1_000)
        assertEquals(LoopState.EMPTY, desk.loop(0).state)
        desk.post(SetRunning(false), RecordFirst(0)); desk.run(1_000)
        assertEquals(LoopState.WAITING, desk.loop(0).state)
        desk.post(TapTrack(0)); desk.run(1_000)
        assertEquals(LoopState.EMPTY, desk.loop(0).state, "a second tap before he plays takes it back")
        assertNull(desk.loop(0).firstSeconds)
        assertFalse(desk.tape.playing || desk.engine.snapshot.clock.running)
        desk.post(RecordFirst(0)); desk.run(1_000)
        desk.post(SetTapePlaying(false)); desk.run(1_000)
        assertEquals(LoopState.EMPTY, desk.loop(0).state)
        played(desk, 4, 24_000, 96_000)
        desk.post(RecordFirst(1)); desk.run(1_000)
        assertEquals(LoopState.EMPTY, desk.loop(1).state, "the others follow the first")
    }

    @Test
    fun clearing_while_the_end_is_on_its_way_and_stopping_and_no_room_are_safe() {
        val desk = Desk(outMs = 100.0)
        played(desk, 4, 24_000, 96_000)
        desk.run(128); desk.post(ClearTrack(0)); desk.run(30_000)
        assertEquals(LoopState.EMPTY, desk.loop(0).state)
        played(desk, 4, 24_000, 96_000)
        desk.run(128); desk.post(SetTapePlaying(false)); desk.run(30_000)
        assertTrue(!desk.tape.playing && desk.loop(0).bars > 0, "stopping keeps it")
        assertTrue(desk.tapeOf(0).any { abs(it.toInt()) > 1_000 })
        val full = Desk(memory = TapeMemory(mostBytes = 1_000, ByteBuffer::allocateDirect))
        full.post(RecordFirst(0)); full.run(1_000)
        assertEquals(LoopState.NO_ROOM, full.loop(0).state)
    }

    @Test
    fun a_very_long_one_ends_by_itself() {
        val desk = Desk().apply { keepsSound = false }
        desk.post(RecordFirst(0)); desk.run(1_000)
        repeat(130) { desk.play(kick); desk.run(24_000) }
        assertEquals(LoopState.PLAYING, desk.loop(0).state)
        assertTrue(desk.loop(0).bars == 16 && desk.left.peak() >= 0f)
    }
}
