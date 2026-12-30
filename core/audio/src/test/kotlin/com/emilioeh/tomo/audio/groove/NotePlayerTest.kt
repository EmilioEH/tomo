package com.emilioeh.tomo.audio.groove

import com.emilioeh.tomo.audio.KotlinDspEngine
import com.emilioeh.tomo.audio.Script
import com.emilioeh.tomo.audio.SetTempo
import com.emilioeh.tomo.audio.mixdown
import com.emilioeh.tomo.audio.peak
import com.emilioeh.tomo.audio.rmsDb
import com.emilioeh.tomo.audio.strengthAt
import com.emilioeh.tomo.audio.assertMakesNoObjects
import com.emilioeh.tomo.audio.hzOf
import com.emilioeh.tomo.audio.sampler.SampleEdits
import com.emilioeh.tomo.audio.sampler.SetSample
import com.emilioeh.tomo.audio.sampler.Sound
import com.emilioeh.tomo.audio.tape.Desk
import com.emilioeh.tomo.audio.tape.EVERYTHING
import com.emilioeh.tomo.audio.tape.HIS_SOUNDS
import com.emilioeh.tomo.audio.tape.SetOnly
import com.emilioeh.tomo.audio.tape.SetSoundsLevel
import com.emilioeh.tomo.audio.tape.SetWholeLevel
import com.emilioeh.tomo.audio.tape.LoopState
import com.emilioeh.tomo.audio.tape.SetLoopBars
import com.emilioeh.tomo.audio.tape.SetTapePlaying
import com.emilioeh.tomo.audio.tape.SetTapeStop
import com.emilioeh.tomo.audio.tape.SetTrack
import com.emilioeh.tomo.audio.tape.TapTrack
import com.emilioeh.tomo.audio.tape.Undo
import com.emilioeh.tomo.audio.tape.onsets
import com.emilioeh.tomo.contracts.Chord
import com.emilioeh.tomo.contracts.ChordQuality
import com.emilioeh.tomo.contracts.DrumVoice
import com.emilioeh.tomo.contracts.GrooveNote
import com.emilioeh.tomo.contracts.GroovePart
import com.emilioeh.tomo.contracts.GroovePattern
import com.emilioeh.tomo.contracts.GrooveTake
import com.emilioeh.tomo.contracts.JamKey
import com.emilioeh.tomo.contracts.KeyPlace
import com.emilioeh.tomo.fakes.TonePcmSource
import java.nio.ShortBuffer
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class NotePlayerTest {
    private val beat = 24_000 // at 120

    private fun hat(at: Double, velocity: Int = 100) = GrooveNote(at, .25, velocity, drum = DrumVoice.CLOSED_HAT)
    private fun bass(at: Double, note: Int, beats: Double = .5) = GrooveNote(at, beats, place = JamKey().place(note))
    private fun notes(part: GroovePart, vararg notes: GrooveNote, bars: Int = 1, key: JamKey = JamKey()) =
        SetPartNotes(part, PartScore.of(part, GroovePattern(bars, listOf(GrooveTake(notes.toList()))), key))

    private fun hats(vararg at: Double, bars: Int = 1) = notes(GroovePart.DRUMS, *at.map { hat(it) }.toTypedArray(), bars = bars)

    /** Where hats begin, in frames since bar 1. A hat is over long before the next one here. */
    private fun Desk.hits(from: Int = 0, to: Int = frame.toInt()): List<Int> {
        val zero = barOneFrame().toInt()
        val found = ArrayList<Int>()
        var last = -100_000
        for (i in from until to) if (abs(left[i]) > 1e-4f) {
            if (i - last > 400) found += i - zero
            last = i
        }
        return found
    }

    private fun assertHits(expected: List<Double>, hits: List<Int>) {
        assertEquals(expected.size, hits.size, "$hits")
        // The very first sample of a hat may be too soft to see.
        for ((e, h) in expected.zip(hits)) assertTrue(h - (e * beat).roundToInt() in 0..3, "$e came at $h")
    }

    @Test
    fun notes_come_back_every_round_just_where_they_were_played() {
        val played = doubleArrayOf(0.0, 2 / 3.0, 1.0137, 2.7291)
        val desk = Desk()
        desk.post(hats(*played), SetTapePlaying(true))
        desk.run(beat * 12)
        assertHits((0..2).flatMap { round -> played.map { it + 4 * round } }, desk.hits())
    }

    @Test
    fun the_clock_and_the_loops_start_together() {
        val desk = Desk()
        desk.post(hats(0.0), SetTapePlaying(true))
        desk.run(1_000)
        assertTrue(desk.tape.playing && desk.engine.snapshot.clock.running)
        desk.post(SetTapePlaying(false))
        desk.run(48_000)
        assertTrue(!desk.engine.snapshot.clock.running)
        assertEquals(0f, desk.left.peak(24_000, 48_000))
    }

    @Test
    fun a_step_put_in_ahead_is_heard_in_this_round_and_one_behind_in_the_next() {
        val desk = Desk()
        desk.post(hats(0.0, 3.0), SetTapePlaying(true))
        desk.run(beat * 3 / 2)
        desk.post(hats(0.0, 1.0, 2.0)) // the one on beat 3 is gone
        desk.run(beat * 4)
        assertHits(listOf(0.0, 2.0, 4.0, 5.0), desk.hits())
    }

    @Test
    fun changing_other_notes_never_plays_one_twice_or_skips_it() {
        val desk = Desk()
        desk.post(hats(0.0, 1.0, 2.0, 3.0), SetTapePlaying(true))
        repeat(beat * 8 / 128) { desk.post(hats(0.0, 1.0, 2.0, 3.0)); desk.run(128) }
        assertHits((0..7).map { it.toDouble() }, desk.hits(to = beat * 8))
    }

    @Test
    fun a_long_pattern_and_a_short_one_go_together() {
        val desk = Desk()
        desk.post(SetLoopBars(2), hats(0.0, 9.0, bars = 4), SetTapePlaying(true))
        desk.run(beat * 17)
        assertHits(listOf(0.0, 8.0, 16.0), desk.hits()) // what is past the jam's two bars does not fit
        desk.post(SetLoopBars(4))
        desk.run(beat * 16)
        assertHits(listOf(25.0, 32.0), desk.hits(from = beat * 17 + 5_000))
    }

    @Test
    fun a_new_tempo_keeps_the_place() {
        val desk = Desk()
        desk.post(hats(0.0, 1.0, 2.0, 3.0), SetTapePlaying(true))
        desk.run(beat * 2 + beat / 2)
        desk.post(SetTempo(60.0))
        val at = desk.frame.toInt()
        desk.run(beat * 6)
        // Half a beat was left until beat 4, and that now takes twice as long. From there on two seconds hold two beats.
        val hits = onsets({ desk.left[it + at + 200] }, beat * 6 - 200, loud = 1e-4f, quiet = 400).map { it + 200 - desk.limiter }
        assertEquals(listOf(1, 3, 5), hits.map { (it / beat.toDouble()).roundToInt() })
        assertTrue(hits.all { abs(it - (it / beat.toDouble()).roundToInt() * beat) < 200 }, "$hits")
    }

    @Test
    fun any_block_size_gives_the_same_notes() {
        fun take(block: Int): FloatArray {
            val engine = KotlinDspEngine()
            return Script().at(0) {
                it.post(notes(GroovePart.BASS, bass(.31, 40, .4), bass(1.7, 43, 2.0)))
                it.post(notes(GroovePart.RHYTHM, GrooveNote(.02, 1.3, place = KeyPlace(0), chord = ChordQuality.MAJOR)))
                it.post(hats(.5, 1.51))
                it.post(SetTapePlaying(true))
            }.render(256 * 700, block, engine).left
        }
        val first = take(256)
        for (block in listOf(128, 32)) assertContentEquals(first, take(block), "blocks of $block")
    }

    @Test
    fun notes_that_overlap_sound_together_and_end_when_he_let_go() {
        val desk = Desk()
        desk.post(notes(GroovePart.BASS, bass(0.0, 48, beats = 2.5), bass(1.0, 55, beats = 1.0)), SetTapePlaying(true))
        desk.run(beat * 4)
        fun strength(note: Int, atBeat: Double) = (desk.limiter + (atBeat * beat).toInt()).let { desk.left.strengthAt(hzOf(note), it, it + 6_000) }
        assertTrue(strength(48, .5) > .01)
        assertTrue(strength(48, 1.5) > .003, "the long note goes on, as he played it")
        assertTrue(strength(55, 1.5) > .01)
        assertTrue(desk.left.peak(beat * 3, beat * 4) < .001f, "and nothing hangs")
    }

    @Test
    fun the_lead_plays_chords_as_well() {
        val desk = Desk()
        desk.post(notes(GroovePart.LEAD, GrooveNote(0.0, 2.0, place = KeyPlace(0), chord = ChordQuality.MAJOR)), SetTapePlaying(true))
        desk.run(beat * 4)
        val steps = listOf(0, 4, 7).map { step -> (48..84).filter { it % 12 == step }.maxOf { desk.left.strengthAt(hzOf(it), 6_000, 30_000) } }
        assertTrue(steps.all { it > .003 }, "all three notes of it: $steps")
        assertTrue(desk.left.peak(beat * 3, beat * 4) < .001f)
        // And by hand.
        val hand = Desk()
        hand.post(PlayPart(GroovePart.LEAD, 60, Chord(0, ChordQuality.MAJOR), 100))
        hand.run(beat)
        val played = listOf(0, 4, 7).map { step -> (48..84).filter { it % 12 == step }.maxOf { hand.left.strengthAt(hzOf(it), 6_000, 20_000) } }
        assertTrue(played.all { it > .003 }, "$played")
    }

    @Test
    fun a_new_key_moves_the_chords_too() {
        fun loudest(key: JamKey): Int {
            val desk = Desk()
            desk.post(notes(GroovePart.RHYTHM, GrooveNote(0.0, 3.0, place = KeyPlace(0), chord = ChordQuality.MAJOR), key = key), SetTapePlaying(true))
            desk.run(beat)
            return (57 until 69).maxBy { desk.left.strengthAt(hzOf(it), 6_000, 18_000) } % 12
        }
        assertTrue(loudest(JamKey(0)) in listOf(0, 4, 7))
        assertTrue(loudest(JamKey(1)) in listOf(1, 5, 8))
    }

    @Test
    fun loudness_and_mute_are_the_ones_of_the_loop() {
        val desk = Desk()
        desk.post(hats(0.0, 1.0, 2.0, 3.0), SetTapePlaying(true))
        desk.run(beat - 2_000)
        desk.post(SetTrack(0, .4f, muted = false)); desk.run(beat)
        desk.post(SetTrack(0, .8f, muted = true)); desk.run(beat)
        desk.post(SetTrack(0, .8f, muted = false)); desk.run(beat)
        val peaks = (0..3).map { desk.left.peak(it * beat, it * beat + 4_000) }
        assertEquals(.25f, peaks[1] / peaks[0], .08f) // no two hats are quite alike
        assertTrue(peaks[2] < 1e-3f, "$peaks")
        assertEquals(1f, peaks[3] / peaks[0], .25f)
    }

    @Test
    fun a_recording_takes_the_place_of_the_notes_and_undo_brings_them_back() {
        val desk = Desk()
        desk.post(hats(0.0), SetTapePlaying(true))
        assertTrue(desk.engine.loadTrack(0, TonePcmSource(100.0, 2, 96_000), 1, 120.0, .8f, false, 1f, hasPhone = true, hasFm1 = false))
        desk.run(beat * 2)
        assertTrue(desk.left.peak(beat, beat * 2) > .1f)
        desk.post(Undo(0)); desk.run(beat * 6)
        assertHits(listOf(4.0), desk.hits(from = beat * 3, to = beat * 7))
        assertEquals(LoopState.EMPTY, desk.loop(0).state)
    }

    @Test
    fun a_first_recording_next_to_notes_starts_with_their_round_and_has_none_of_them() {
        val desk = Desk()
        desk.post(SetLoopBars(2), hats(0.0, 1.0, 2.0, 3.0), SetTapePlaying(true))
        desk.run(beat * 5)
        desk.post(TapTrack(1))
        desk.run(beat * 4)
        assertEquals(0.0, desk.tape.zeroBeat)
        assertEquals(8.0, desk.loop(1).fromBeat)
        desk.run(beat * 10)
        assertTrue(desk.tapeOf(1).all { it.toInt() == 0 })
    }

    @Test
    fun tape_stop_slows_the_notes_down_and_lets_them_back_in_on_the_beat() {
        val desk = Desk()
        desk.post(notes(GroovePart.LEAD, bass(0.0, 69, beats = 3.9), bars = 2), hats(6.0, 7.0, bars = 2), SetTapePlaying(true))
        desk.run(beat / 2)
        val at = desk.frame.toInt() + desk.limiter
        desk.post(SetTapeStop(true)); desk.run(beat * 4)
        fun strongest(from: Int) = (100..500 step 5).maxBy { desk.left.strengthAt(it.toDouble(), from, from + 4_000) }
        assertTrue(strongest(at) in 380..435, "${strongest(at)}")
        assertTrue(strongest(at + 10_000) in 150..260, "${strongest(at + 10_000)}")
        assertEquals(0f, desk.left.peak(at + 21_700, at + beat * 4 - 200))
        desk.post(SetTapeStop(false))
        desk.run(beat * 4)
        assertHits(listOf(6.0, 7.0), desk.hits(from = beat * 5 + 5_000, to = beat * 8))
    }

    @Test
    fun tape_stop_does_not_click_on_a_held_note() {
        for (hold in listOf(4_800, 48_000)) {
            val desk = Desk()
            desk.post(SetLoopBars(4), notes(GroovePart.LEAD, bass(0.0, 57, beats = 15.0), bars = 4), SetTapePlaying(true))
            desk.run(12_000)
            desk.post(SetTapeStop(true)); desk.run(hold)
            desk.post(SetTapeStop(false)); desk.run(48_000)
            fun step(from: Int, to: Int) = (from until to).maxOf { abs(desk.left[it] - desk.left[it - 1]) }
            assertTrue(step(12_000, 12_000 + hold + 47_000) < step(4_000, 12_000) * 1.3f, "held $hold")
        }
    }

    @Test
    fun the_mix_has_the_notes_just_as_they_play() {
        val desk = Desk()
        desk.post(
            SetLoopBars(2), hats(.01, 1.0, 2.5, 3.3), notes(GroovePart.BASS, bass(0.0, 40, 1.5), bass(5.2, 45, 1.0), bars = 2),
            notes(GroovePart.RHYTHM, GrooveNote(.1, 2.0, place = KeyPlace(4), chord = ChordQuality.SEVENTH)), SetTrack(3, .8f, true),
            notes(GroovePart.LEAD, bass(0.0, 90, 4.0)), SetTrack(1, .5f, false), SetTapePlaying(true),
        )
        desk.engine.freezeTracks().use { } // before the messages are taken there is nothing, and that is fine
        val start = desk.frame.toInt() + desk.limiter
        desk.run(beat * 16 + 1_000)
        desk.engine.freezeTracks().use { frozen ->
            val mix = mixdown(frozen, emptyMap(), 120.0, 2)
            val out = ShortBuffer.allocate(mix.frames * 2)
            var at = 0
            while (at < mix.frames) at += mix.read(at, out, 5_000)
            val made = FloatArray(mix.frames) { out.get(it * 2) / 32_767f }
            val live = desk.left.copyOfRange(start, start + beat * 16)
            val off = FloatArray(beat * 16) { made[it] - live[it] }
            assertTrue(off.rmsDb() < live.rmsDb() - 40, "${off.rmsDb()} against ${live.rmsDb()}")
        }
    }

    @Test
    fun it_allocates_nothing() {
        val desk = Desk().apply { keepsSound = false }
        val busy = (0 until 16).map { it / 4.0 + .01 }
        desk.post(
            hats(*busy.toDoubleArray()), notes(GroovePart.BASS, *busy.map { bass(it, 40 + (it * 4).toInt(), .3) }.toTypedArray()),
            notes(GroovePart.RHYTHM, *busy.map { GrooveNote(it, .5, place = KeyPlace(it.toInt()), chord = ChordQuality.SEVENTH) }.toTypedArray()),
            notes(GroovePart.LEAD, *busy.map { bass(it, 70, .1) }.toTypedArray()), SetTapePlaying(true),
        )
        val out = FloatArray(256)
        assertMakesNoObjects(stretch = 1_500) { desk.engine.renderBlock(out, 128, desk.nanos) } // two bars
    }

    @Test
    fun fm1_part_silences_phone_but_keeps_jam_running() {
        val desk = Desk()
        desk.post(hats(0.0, 1.0, 2.0, 3.0), SetPartPlayer(GroovePart.DRUMS, onPhone = false), SetTapePlaying(true))
        desk.run(beat * 4)
        assertTrue(desk.tape.playing, "jam still runs when all notes play on the FM-1")
        assertTrue(desk.left.peak(0, desk.frame.toInt()) < 1e-4f, "phone lane stays silent")
    }

    @Test
    fun queue_parts_at_swaps_on_exact_bar_one() {
        val desk = Desk()
        val barA = PartScore.of(GroovePart.DRUMS, GroovePattern(1, listOf(GrooveTake(listOf(hat(0.0))))), JamKey())
        val barB = PartScore.of(GroovePart.DRUMS, GroovePattern(1, listOf(GrooveTake(listOf(hat(0.0), hat(1.0))))), JamKey())
        desk.post(SetPartNotes(GroovePart.DRUMS, barA), SetTapePlaying(true))
        desk.run(beat * 2)
        desk.post(QueuePartsAt(4.0, listOf(barB, null, null, null)))
        desk.run(beat * 5)
        assertHits(listOf(0.0, 4.0, 5.0), desk.hits())
    }

    // ---- the mixer, and his own sounds among the drums

    private fun blip(frames: Int = 2_400) = SampleEdits(Sound(ShortBuffer.wrap(ShortArray(frames) { 16_000 }), 1, frames))
    private fun own(at: Double, slot: Int) = GrooveNote(at, .25, place = soundPlace(slot))

    @Test
    fun only_one_part_is_heard_and_the_others_are_back_after_it() {
        val desk = Desk()
        desk.post(hats(0.0, 1.0, 2.0, 3.0), notes(GroovePart.BASS, bass(0.0, 40, 4.0)), SetTapePlaying(true))
        desk.run(beat * 4)
        fun loud(from: Int, until: Int) = desk.left.copyOfRange(from, until).rmsDb()
        desk.post(SetOnly(GroovePart.LEAD.ordinal))
        val quiet = desk.frame.toInt() + desk.limiter + 4_800
        desk.run(beat * 4)
        assertTrue(desk.tape.playing && desk.tape.isQuiet(0) && desk.tape.isQuiet(1) && !desk.tape.isQuiet(3))
        assertTrue(loud(quiet, desk.frame.toInt()) < -80, "only the empty Lead is left")
        desk.post(SetOnly(GroovePart.DRUMS.ordinal))
        val from = desk.frame.toInt()
        desk.run(beat * 4)
        assertEquals(4, desk.hits(from + 2_000).size)
        desk.post(SetOnly(EVERYTHING))
        desk.run(beat * 4)
        assertTrue(loud(desk.frame.toInt() - beat, desk.frame.toInt()) > -50, "the bass is back")
    }

    @Test
    fun the_whole_jam_has_a_loudness_of_its_own() {
        fun loud(volume: Float?): Double {
            val desk = Desk()
            desk.post(notes(GroovePart.BASS, bass(0.0, 45, 4.0)), SetTapePlaying(true))
            if (volume != null) desk.post(SetWholeLevel(volume))
            desk.run(beat * 3)
            return desk.left.copyOfRange(beat, beat * 3).rmsDb().toDouble()
        }
        assertEquals(loud(null), loud(.8f), .1, "there it stands at first")
        assertTrue(loud(.4f) < loud(.8f) - 9)
        assertTrue(loud(0f) < -80)
    }

    @Test
    fun his_own_sounds_loop_with_the_drums_also_when_the_fm1_plays_those() {
        val desk = Desk()
        desk.post(SetSample(2, blip()), notes(GroovePart.DRUMS, own(.5, 2), own(2.25, 2)), SetPartPlayer(GroovePart.DRUMS, onPhone = false), SetTapePlaying(true))
        desk.run(beat * 8)
        assertHits(listOf(.5, 2.25, 4.5, 6.25), desk.hits())

        desk.engine.freezeTracks().use { frozen ->
            val mix = mixdown(frozen, emptyMap(), 120.0, 1)
            val out = ShortBuffer.allocate(mix.frames * 2)
            var at = 0
            while (at < mix.frames) at += mix.read(at, out, 5_000)
            val hit = (0 until mix.frames).first { abs(out.get(it * 2).toInt()) > 300 }
            assertTrue(abs(hit - beat / 2) < 100, "the mix has them too: $hit")
        }
        fun loudest(): Float {
            val from = desk.frame.toInt() + 4_800
            desk.run(beat * 4)
            return desk.left.peak(from, desk.frame.toInt())
        }
        desk.post(SetOnly(GroovePart.BASS.ordinal))
        assertTrue(loudest() < 1e-3f, "not with the bass alone")
        desk.post(SetOnly(HIS_SOUNDS))
        assertTrue(loudest() > .1f, "alone")
        desk.post(SetSoundsLevel(0f))
        assertTrue(loudest() < 1e-3f, "and they follow the mixer")
    }

    @Test
    fun his_own_sounds_make_no_garbage() {
        val desk = Desk().apply { keepsSound = false }
        desk.post(SetSample(0, blip(9_000)), SetSample(1, blip(9_000)), notes(GroovePart.DRUMS, *(0 until 16).map { own(it / 4.0, it % 2) }.toTypedArray()), SetTapePlaying(true))
        val out = FloatArray(256)
        assertMakesNoObjects(stretch = 1_500) { desk.engine.renderBlock(out, 128, desk.nanos) }
    }
}
