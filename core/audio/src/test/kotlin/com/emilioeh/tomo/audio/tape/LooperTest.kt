package com.emilioeh.tomo.audio.tape

import com.emilioeh.tomo.audio.SetMetronome
import com.emilioeh.tomo.audio.SetRunning
import com.emilioeh.tomo.audio.SetTempo
import com.emilioeh.tomo.audio.peak
import com.emilioeh.tomo.contracts.DrumVoice
import com.emilioeh.tomo.contracts.PlayGesture
import com.emilioeh.tomo.contracts.PlayGesture.Drum
import com.emilioeh.tomo.contracts.PlayGesture.Pad
import java.nio.ByteBuffer
import kotlin.math.abs
import kotlin.math.log2
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class LooperTest {
    private val bar = 96_000
    private val kick = Drum(DrumVoice.KICK)

    /** Four bars with a kick on each of [at], in frames from bar 1. The desk stands at the start of the second round. */
    private fun recorded(desk: Desk, track: Int = 0, vararg at: Int = intArrayOf(0, 2 * 96_000)): Long {
        desk.post(TapTrack(track))
        desk.run(128)
        val from = desk.loop(track).fromBeat
        val start = desk.frame + ((from - beatNow(desk)) * 24_000).toLong()
        for (hit in at) {
            desk.runTo(start + hit)
            desk.play(kick)
        }
        desk.runTo(start + 4 * bar)
        return start
    }

    private fun beatNow(desk: Desk) = desk.engine.snapshot.clock.let { (desk.nanos + desk.outMs * 1e6 + desk.limiter * 1e9 / 48_000 - it.barOneNanos) * it.bpm / 60e9 }

    @Test
    fun empty_wait_rec_play() {
        val desk = Desk()
        desk.post(SetRunning(true), SetLoopBars(4))
        desk.run(bar + 30_000) // in the middle of the second bar
        val begun = desk.frame - bar - 30_000
        assertEquals(LoopState.EMPTY, desk.loop(1).state)
        desk.post(TapTrack(1))
        desk.run(256)
        assertEquals(LoopState.WAITING, desk.loop(1).state)
        assertEquals(8.0, desk.loop(1).fromBeat)
        val start = begun + 2 * bar
        desk.runTo(start + 1_024)
        assertEquals(LoopState.RECORDING, desk.loop(1).state)
        desk.runTo(start + 48_000)
        desk.play(kick)
        desk.runTo(start + 384_000 - 256)
        assertEquals(LoopState.RECORDING, desk.loop(1).state)
        desk.runTo(start + 384_000 + 1_024)
        assertEquals(LoopState.PLAYING, desk.loop(1).state)
        assertEquals(4, desk.loop(1).bars)
        assertEquals(384_000, desk.tapeOf(1).size)
        desk.runTo(start + 2 * 384_000)
        val live = (start + 48_000 + desk.limiter).toInt()
        assertTrue(desk.left.peak(live + 384_000, live + 384_000 + 2_000) > .1f, "heard again exactly one round later")
        assertTrue(desk.left.peak(live + 384_000 - 2_000, live + 384_000 - 200) < .001f)
    }

    /** The screen can look while the sound still works on his tap. A second quick tap would then throw the recording away. */
    @Test
    fun it_never_says_recording_before_the_count_in() {
        var look: () -> Unit = {}
        val seen = mutableListOf<LoopState>()
        val desk = Desk(helper = { work -> object : Helper { override fun prepare() = Unit; override fun wake() { look(); work() } } })
        desk.post(SetRunning(true))
        desk.run(3 * bar + 30_000)
        desk.post(SetRunning(false))
        desk.run(4_800)
        look = { seen += desk.loop(0).state }
        desk.post(TapTrack(0))
        desk.run(4_800)
        assertTrue(seen.isNotEmpty() && seen.all { it == LoopState.WAITING }, "$seen")
    }

    @Test
    fun from_standstill_it_counts_one_bar_in() {
        val desk = Desk()
        desk.post(TapTrack(0))
        val at = desk.frame
        desk.run(12_000)
        assertEquals(LoopState.WAITING, desk.loop(0).state)
        assertTrue(desk.engine.snapshot.clock.running && desk.tape.playing)
        desk.runTo(at + bar + 24_000)
        assertEquals(LoopState.RECORDING, desk.loop(0).state)
        val clicks = onsets({ desk.left[(at + it).toInt()] }, bar + 24_000, loud = .01f)
        assertEquals(List(4) { it * 24_000 + desk.limiter }, clicks, "four clicks, then only what he plays")
    }

    @Test
    fun second_tap_ends_early_on_the_bar() {
        val desk = Desk()
        desk.post(TapTrack(0))
        val start = desk.frame + bar
        desk.runTo(start + 10_000)
        desk.play(kick)
        desk.runTo(start + bar + 50_000) // in the middle of bar 2
        desk.post(TapTrack(0))
        desk.runTo(start + 2 * bar - 512)
        assertEquals(LoopState.RECORDING, desk.loop(0).state)
        desk.runTo(start + 2 * bar + 512)
        assertEquals(LoopState.PLAYING, desk.loop(0).state)
        assertEquals(2, desk.loop(0).bars)
        desk.runTo(start + 4 * bar)
        assertTrue(desk.left.peak((start + 2 * bar + 10_000).toInt(), (start + 2 * bar + 12_000).toInt()) > .1f, "two bars go round in a loop of four")
    }

    @Test
    fun tap_while_playing_mutes() {
        val desk = Desk()
        val start = recorded(desk)
        desk.run(256)
        desk.post(TapTrack(0))
        desk.run(1_024)
        assertEquals(LoopState.MUTED, desk.loop(0).state)
        desk.runTo(start + 8 * bar - 1_024)
        assertEquals(0f, desk.left.peak((start + 5 * bar).toInt(), desk.frame.toInt()))
        desk.post(TapTrack(0))
        desk.runTo(start + 9 * bar)
        assertEquals(LoopState.PLAYING, desk.loop(0).state)
        assertTrue(desk.left.peak((start + 8 * bar).toInt(), (start + 8 * bar).toInt() + 4_000) > .1f)
    }

    @Test
    fun early_first_note_is_kept() {
        val desk = Desk()
        desk.post(TapTrack(0))
        val start = desk.frame + bar
        desk.runTo(start - 4_800 - 128)
        desk.play(Drum(DrumVoice.CLAP))
        desk.runTo(start + 6 * bar)
        val tape = desk.tapeOf(0)
        val found = onsets({ tape[it] / 16_384f }, tape.size, loud = .01f)
        assertTrue(found.all { it < 10 || it > 370_000 }, "its end leads into bar 1: $found")
        assertTrue(abs(found.last() - (384_000 - 4_800)) < 300, "at the end of the loop: $found")
    }

    @Test
    fun a_note_played_early_every_round_is_not_doubled() {
        val desk = Desk()
        desk.post(TapTrack(0))
        val start = desk.frame + bar
        for (round in 0..1) {
            desk.runTo(start + round * 4 * bar - 2_432)
            desk.play(kick)
        }
        desk.runTo(start + 6 * bar)
        val tape = desk.tapeOf(0)
        assertTrue(FloatArray(tape.size) { tape[it] / 16_384f }.let { loop -> loop.peak(380_000) < loop.peak() * 1.02f && onsets({ loop[it] }, loop.size).count { it > 10 } == 1 })
    }

    @Test
    fun loop_seam_has_no_click() {
        val desk = Desk()
        desk.post(TapTrack(0))
        val start = desk.frame + bar
        desk.runTo(start - 24_064)
        desk.play(Pad(61, 100)) // held all the way through, and it fits the loop nowhere
        desk.runTo(start + 4 * bar + 12_032)
        desk.play(Pad(61, 0))
        desk.runTo(start + 8 * bar + 24_000)
        val seam = (start + 8 * bar).toInt() + desk.limiter
        fun bend(from: Int, to: Int) = (from until to).maxOf { abs(desk.left[it] - 2 * desk.left[it - 1] + desk.left[it - 2]) }
        val usual = maxOf(bend(seam - 14_400, seam - 9_600), bend(seam + 9_600, seam + 14_400))
        assertTrue(usual > 1e-5f)
        assertTrue(bend(seam - 9_600, seam + 9_600) < usual * 1.6f)
    }

    @Test
    fun overdub_then_undo_is_exact() {
        val desk = Desk()
        val start = recorded(desk)
        desk.run(4_800)
        val before = desk.tapeOf(0)
        desk.post(SetOverdub(0, true))
        desk.run(24_000)
        assertEquals(LoopState.RECORDING, desk.loop(0).state)
        assertTrue(desk.loop(0).overdub)
        desk.runTo(start + 5 * bar)
        desk.play(Drum(DrumVoice.SNARE))
        desk.run(48_000)
        desk.post(SetOverdub(0, false))
        desk.run(4_800)
        val with = desk.tapeOf(0)
        assertFalse(before.contentEquals(with))
        assertTrue((bar until bar + 4_000).any { abs(with[it].toInt()) > 1_000 }, "the snare is in bar 2")
        desk.runTo(start + 8 * bar)
        assertTrue(desk.left.peak((start + 5 * bar).toInt() + 384_000 - 384_000, (start + 5 * bar).toInt() + 3_000) > .1f)
        desk.post(Undo(0))
        desk.run(256)
        assertContentEquals(before, desk.tapeOf(0))
        desk.post(Undo(0))
        desk.run(256)
        assertContentEquals(with, desk.tapeOf(0), "and forward again")
    }

    @Test
    fun undo_of_a_first_take_empties_the_loop_and_brings_it_back() {
        val desk = Desk()
        recorded(desk)
        desk.run(1_024)
        val before = desk.tapeOf(0)
        desk.post(Undo(0)); desk.run(256)
        assertEquals(LoopState.EMPTY, desk.loop(0).state)
        desk.post(Undo(0)); desk.run(256)
        assertContentEquals(before, desk.tapeOf(0))
    }

    @Test
    fun input_lost_mid_recording_fills_silence_and_stays_in_time() {
        val desk = Desk()
        val click = { frame: Long -> if (frame % 24_000 < 200) .5f else 0f }
        desk.fm1 = click
        desk.run(24_000)
        desk.post(SetRecordSource(RecordSource.FM1_ONLY), TapTrack(0))
        val start = desk.frame + bar
        desk.runTo(start + bar)
        desk.fm1 = null
        desk.runTo(start + 2 * bar)
        desk.fm1 = click
        desk.runTo(start + 6 * bar)
        val tape = desk.tapeOf(0)
        val found = onsets({ tape[it] / 16_384f }, tape.size)
        val phase = found[0] % 24_000
        val first = found.first { it > 2 * bar - 24_000 } // cut short by plugging in
        assertTrue(found.filter { it != first }.all { abs(it % 24_000 - phase) <= 60 }, "all on the same grid: $found")
        assertTrue(found.none { it in bar + 24_000 until 2 * bar - 1_000 } && found.any { it > 2 * bar + 24_000 }, "$found")
    }

    @Test
    fun stop_mid_recording_keeps_it() {
        val desk = Desk()
        desk.post(TapTrack(0))
        val start = desk.frame + bar
        desk.runTo(start + 1_024)
        desk.play(kick)
        desk.runTo(start + bar + 10_000)
        desk.post(SetTapePlaying(false))
        desk.run(1_024)
        assertFalse(desk.engine.snapshot.clock.running)
        assertEquals(LoopState.PLAYING, desk.loop(0).state)
        assertEquals(2, desk.loop(0).bars)
        val again = desk.frame
        desk.post(SetTapePlaying(true))
        desk.run(48_000)
        assertTrue(desk.left.peak(again.toInt(), again.toInt() + 4_000) > .1f)
    }

    @Test
    fun stopping_while_it_waits_leaves_nothing_behind() {
        val desk = Desk()
        desk.post(TapTrack(0)); desk.run(24_000)
        desk.post(TapTrack(0)); desk.run(256)
        assertEquals(LoopState.EMPTY, desk.loop(0).state)
        assertFalse(desk.tape.playing || desk.engine.snapshot.clock.running)
    }

    @Test
    fun one_recording_at_a_time_and_the_next_follows_right_on() {
        val desk = Desk()
        desk.post(TapTrack(0))
        val start = desk.frame + bar
        desk.runTo(start + 24_000)
        desk.post(TapTrack(1)); desk.run(256)
        desk.post(TapTrack(2)); desk.run(256)
        assertEquals(listOf(LoopState.RECORDING, LoopState.EMPTY, LoopState.WAITING), (0..2).map { desk.loop(it).state })
        desk.runTo(start + 4 * bar + 2_048)
        assertEquals(listOf(LoopState.PLAYING, LoopState.EMPTY, LoopState.RECORDING), (0..2).map { desk.loop(it).state })
        desk.runTo(start + 8 * bar + 2_048)
        assertEquals(LoopState.PLAYING, desk.loop(2).state)
    }

    @Test
    fun the_phones_beat_moves_onto_the_loop_and_lands_where_it_was() {
        val desk = Desk(outMs = 60.0)
        desk.play(PlayGesture.Rhythm(true))
        desk.post(TapTrack(0))
        val start = desk.frame + bar
        desk.runTo(start + 4 * bar - 256)
        assertTrue(desk.engine.snapshot.beatOn)
        desk.runTo(start + 8 * bar)
        assertFalse(desk.engine.snapshot.beatOn, "or it would play twice")
        val once = desk.left.copyOfRange((start + bar).toInt(), (start + 3 * bar).toInt())
        val again = desk.left.copyOfRange((start + 5 * bar).toInt(), (start + 7 * bar).toInt())
        assertTrue(once.peak() > .1f)
        assertTrue(once.indices.maxOf { abs(once[it] - again[it]) } < .01f, "the loop sounds just like the beat did")
    }

    @Test
    fun memory_at_the_worst_case() {
        val memory = TapeMemory()
        val desk = Desk(bpm = 60.0, memory = memory)
        desk.post(SetLoopBars(16))
        val reels = List(8) { memory.take(16 * 4 * 48_000) }
        assertTrue(reels.all { it != null } && memory.usedBytes <= 100_000_000, "${memory.usedBytes}")
        assertEquals(null, memory.take(16 * 4 * 48_000), "and not one more")
        reels.forEach { it!!.users.decrementAndGet() }
        assertTrue(memory.take(48_000) != null, "used tape makes room")
    }

    @Test
    fun when_memory_is_refused_the_pad_says_so() {
        val desk = Desk(memory = TapeMemory(allocate = { _: Int -> throw OutOfMemoryError("none left") }))
        desk.post(TapTrack(0))
        desk.run(2_048)
        assertEquals(LoopState.NO_ROOM, desk.loop(0).state)
        assertFalse(desk.engine.snapshot.clock.running)

        var left = 1
        val small = Desk(memory = TapeMemory(allocate = { bytes: Int -> if (left-- > 0) ByteBuffer.allocateDirect(bytes) else throw OutOfMemoryError("none left") }))
        recorded(small)
        small.run(1_024)
        small.post(SetOverdub(0, true))
        small.run(1_024)
        assertEquals(LoopState.PLAYING, small.loop(0).state)
        assertFalse(small.loop(0).overdub)
    }

    @Test
    fun freeze_does_not_change_while_playing_and_overdubbing() {
        val desk = Desk(helper = ::HelperThread)
        fun settle() { repeat(40) { desk.run(512); Thread.sleep(5) } }
        desk.post(TapTrack(0))
        Thread.sleep(100)
        val start = desk.frame + bar
        desk.runTo(start); desk.play(kick)
        desk.runTo(start + 4 * bar + 2_048)
        desk.engine.freezeTracks().use { frozen ->
            val source = frozen.tracks.single().source
            fun all() = java.nio.ShortBuffer.allocate(source.frames * 2).also { source.read(0, it, source.frames) }.array()
            val before = all()
            desk.post(SetOverdub(0, true)); settle()
            assertTrue(desk.loop(0).overdub)
            repeat(20) { desk.play(kick); desk.run(9_600) }
            desk.post(SetOverdub(0, false)); settle()
            desk.post(ClearTrack(0)); desk.run(512)
            desk.post(TapTrack(1)); settle()
            assertContentEquals(before, all())
        }
    }

    @Test
    fun clear_empties_and_can_record_again() {
        val desk = Desk()
        recorded(desk)
        desk.post(ClearTrack(0)); desk.run(1_024)
        assertEquals(LoopState.EMPTY, desk.loop(0).state)
        assertFalse(desk.loop(0).canUndo || desk.engine.snapshot.clock.running)
        val quiet = desk.frame
        desk.run(24_000)
        assertEquals(0f, desk.left.peak(quiet.toInt() + 1_000, desk.frame.toInt()))
        recorded(desk)
        desk.run(512)
        assertEquals(LoopState.PLAYING, desk.loop(0).state)
    }

    @Test
    fun a_saved_loop_comes_back_as_it_was() {
        val desk = Desk(bpm = 97.0)
        desk.post(TapTrack(2))
        desk.run(300_000); desk.play(kick); desk.run(900_000)
        val before = desk.tapeOf(2)
        val other = Desk(bpm = 97.0)
        desk.engine.freezeTracks().use { frozen ->
            val track = frozen.tracks.single()
            assertTrue(other.engine.loadTrack(2, track.source, track.bars, track.bpm, track.volume, track.muted, track.times, hasPhone = true, hasFm1 = false))
        }
        other.post(SetTapePlaying(true))
        other.run(1_024)
        assertContentEquals(before, other.tapeOf(2))
        assertEquals(LoopState.PLAYING, other.loop(2).state)
        other.run(700_000)
        assertTrue(other.left.peak(0, 700_000) > .1f)
    }

    // --- Tempo, length and Tape Stop ---

    /** A held tone of [hz] on track 0, straight onto tape. */
    private fun tone(desk: Desk, hz: Double, bars: Int = 4, track: Int = 0, times: Float = 1f) {
        val source = com.emilioeh.tomo.fakes.TonePcmSource(hz, 2, bars * 96_000)
        assertTrue(desk.engine.loadTrack(track, source, bars, 120.0, .8f, false, times, hasPhone = true, hasFm1 = false))
    }

    private fun pitch(sound: FloatArray, from: Int, to: Int): Double {
        var first = -1.0; var last = 0.0; var count = 0
        for (i in from + 1 until to) if (sound[i - 1] < 0 && sound[i] >= 0) {
            val at = i - sound[i] / (sound[i] - sound[i - 1]).toDouble()
            if (first < 0) first = at else count++
            last = at
        }
        return count * 48_000 / (last - first)
    }

    @Test
    fun `120_to_130_raises_pitch_1_39_semitones`() {
        val desk = Desk()
        tone(desk, 440.0)
        desk.post(SetTapePlaying(true))
        desk.run(96_000)
        val before = pitch(desk.left, 24_000, 90_000)
        desk.post(SetTempo(130.0))
        desk.run(96_000)
        val after = pitch(desk.left, 110_000, 180_000)
        assertEquals(1.39, 12 * log2(after / before), .01)
    }

    @Test
    fun a_new_tempo_keeps_the_loop_in_time() {
        val desk = Desk()
        val start = recorded(desk, 0, 0, 48_000, 96_000, 144_000)
        desk.post(SetTempo(150.0), SetMetronome(false))
        desk.runTo(start + 384_000 + 3 * 307_200)
        val found = onsets({ desk.left[(start + 384_000 + it).toInt()] }, 3 * 307_200, loud = .05f)
        val expected = (0..2).flatMap { round -> (0..3).map { round * 307_200 + it * 38_400 } }
        assertEquals(expected.size, found.size, "$found")
        found.zip(expected).drop(1).forEach { (a, b) -> assertTrue(abs(a - b) < 60, "$a for $b") }
    }

    @Test
    fun grow_4_to_8_repeats_and_shrink_8_to_4_loses_nothing() {
        val desk = Desk()
        desk.post(SetLoopBars(8))
        desk.post(TapTrack(0))
        val start = desk.frame + bar
        desk.runTo(start + 24_000); desk.play(kick)
        desk.runTo(start + 5 * bar); desk.play(Drum(DrumVoice.SNARE))
        desk.runTo(start + 8 * bar + 1_024)
        val whole = desk.tapeOf(0)
        desk.post(SetLoopBars(4))
        desk.runTo(start + 16 * bar)
        fun hits(from: Long, bars: Int) = onsets({ desk.left[(from + it).toInt()] }, bars * bar, loud = .05f).map { (it + 500) / 1_000 * 1_000 }
        assertEquals(listOf(24_000, 24_000 + 4 * bar), hits(start + 8 * bar, 8), "only the first four bars go round")
        desk.post(SetLoopBars(8))
        desk.runTo(start + 24 * bar)
        assertEquals(listOf(24_000, 5 * bar), hits(start + 16 * bar, 8), "and all eight are back")
        assertContentEquals(whole, desk.tapeOf(0))

        val short = Desk()
        val from = recorded(short, 0, 24_000)
        short.post(SetLoopBars(8))
        short.runTo(from + 16 * bar)
        assertEquals(listOf(24_000, 24_000 + 4 * bar), onsets({ short.left[(from + 8 * bar + it).toInt()] }, 8 * bar, loud = .05f).map { (it + 500) / 1_000 * 1_000 })
    }

    @Test
    fun half_and_double_length_tracks_stay_in_time() {
        val desk = Desk()
        desk.post(SetTrackLength(1, .5f), SetTrackLength(2, 2f))
        desk.post(TapTrack(0))
        val start = desk.frame + bar
        desk.runTo(start); desk.play(kick)
        desk.runTo(start + bar); desk.post(TapTrack(1))
        desk.runTo(start + 4 * bar); desk.play(kick)
        desk.runTo(start + 5 * bar); desk.post(TapTrack(2))
        val long = start + 8 * bar
        desk.runTo(long); desk.play(kick)
        desk.runTo(long + 8 * bar + 1_024)
        assertEquals(listOf(4, 2, 8), (0..2).map { desk.loop(it).bars })
        // Eight rounds of the main loop: every kick is on bar 1 of its own loop.
        desk.runTo(long + 8 * bar + 32 * bar)
        val found = onsets({ desk.left[(long + 8 * bar + it).toInt()] }, 32 * bar - 1_000, loud = .05f)
        assertEquals(List(16) { it * 2 * bar }, found.map { (it + 500) / 1_000 * 1_000 }, "$found")
    }

    @Test
    fun tape_stop_takes_450_ms_and_the_clock_runs_on() {
        val desk = Desk()
        tone(desk, 500.0)
        desk.post(SetTapePlaying(true))
        desk.run(96_000)
        val at = desk.frame.toInt()
        val barOne = desk.engine.snapshot.clock.barOneNanos
        desk.post(SetTapeStop(true))
        desk.run(96_000)
        val early = pitch(desk.left, at + 1_000, at + 4_000)
        val later = pitch(desk.left, at + 12_000, at + 15_000)
        assertTrue(early in 400.0..499.0 && later in 150.0..300.0, "$early, $later")
        assertTrue(desk.left.peak(at + 18_000, at + 20_000) > .01f, "still turning at 400 ms")
        assertEquals(0f, desk.left.peak(at + 21_600 + 200, at + 96_000))
        assertEquals(barOne, desk.engine.snapshot.clock.barOneNanos)
        assertTrue(desk.engine.snapshot.clock.running && desk.tape.braking)
    }

    @Test
    fun release_rejoins_the_beat() {
        for (hold in listOf(4_800, 48_000, 480_000)) {
            val desk = Desk()
            // A ramp tells the exact position on tape.
            val ramp = object : com.emilioeh.tomo.contracts.PcmSource {
                override val channels = 2
                override val frames = 384_000
                override fun read(startFrame: Int, dest: java.nio.ShortBuffer, frameCount: Int): Int {
                    for (i in 0 until frameCount) repeat(2) { dest.put(((startFrame + i) / 24).toShort()) }
                    return frameCount
                }
            }
            assertTrue(desk.engine.loadTrack(0, ramp, 4, 120.0, .8f, false, 1f, hasPhone = true, hasFm1 = false))
            desk.post(SetTapePlaying(true))
            val start = desk.frame
            desk.run(48_000)
            desk.post(SetTapeStop(true)); desk.run(hold)
            desk.post(SetTapeStop(false))
            val released = desk.frame.toInt()
            desk.run(48_000)
            assertFalse(desk.tape.braking)
            val at = released + 20_000
            val onTape = desk.left[at] * 16_384 * 24
            val expected = (at - desk.limiter - start).mod(384_000)
            assertTrue(abs(onTape - expected) <= 48, "held $hold: $onTape for $expected")
        }
    }

    @Test
    fun tape_stop_does_not_click() {
        for (hold in listOf(4_800, 48_000)) {
            val desk = Desk()
            tone(desk, 220.0)
            desk.post(SetTapePlaying(true))
            desk.run(48_000)
            desk.post(SetTapeStop(true)); desk.run(hold)
            desk.post(SetTapeStop(false)); desk.run(48_000)
            val step = (2_000 until 96_000).maxOf { abs(desk.left[it] - desk.left[it - 1]) }
            val usual = (2_000 until 40_000).maxOf { abs(desk.left[it] - desk.left[it - 1]) }
            assertTrue(step < usual * 1.3f, "held $hold: $step against $usual")
        }
    }

    @Test
    fun metronome_is_quiet_during_the_brake() {
        val desk = Desk()
        tone(desk, 0.0)
        desk.post(SetMetronome(true), SetTapePlaying(true))
        desk.run(48_000)
        desk.post(SetTapeStop(true))
        desk.run(1_000)
        val at = desk.frame.toInt()
        desk.play(Pad(64, 100))
        desk.run(6_000)
        assertTrue(desk.left.peak(at, at + 6_000) > .02f, "what he plays is not braked")
        desk.play(Pad(64, 0)); desk.run(60_000)
        assertEquals(0f, desk.left.peak(desk.frame.toInt() - 12_000, desk.frame.toInt()))
        desk.post(SetTapeStop(false)); desk.run(60_000)
        assertTrue(desk.left.peak(desk.frame.toInt() - 40_000, desk.frame.toInt()) > .05f)
    }

    @Test
    fun clear_or_resize_during_tape_stop_is_safe() {
        val desk = Desk()
        for (track in 0..3) tone(desk, 200.0 + track * 90, bars = 1 shl track, track = track)
        desk.post(SetTapePlaying(true)); desk.run(30_000)
        desk.post(SetTapeStop(true)); desk.run(3_000)
        desk.post(ClearTrack(0), SetLoopBars(2)); desk.run(3_000)
        desk.post(SetLoopBars(16), SetTempo(73.0), SetTrackLength(2, .5f)); desk.run(30_000)
        desk.post(SetTapeStop(false)); desk.run(100)
        desk.post(ClearTrack(1), SetTapeStop(true)); desk.run(10_000)
        desk.post(SetTapePlaying(false)); desk.run(10_000)
        assertEquals(0f, desk.left.peak(desk.frame.toInt() - 5_000, desk.frame.toInt()))
        desk.post(SetTapeStop(false), SetTapePlaying(true)); desk.run(30_000)
        assertTrue(desk.left.peak(desk.frame.toInt() - 5_000, desk.frame.toInt()) > .05f)
    }
}
