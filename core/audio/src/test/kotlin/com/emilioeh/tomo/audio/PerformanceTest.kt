package com.emilioeh.tomo.audio

import com.emilioeh.tomo.audio.groove.PartScore
import com.emilioeh.tomo.audio.groove.QueuePartsAt
import com.emilioeh.tomo.audio.groove.SetPartNotes
import com.emilioeh.tomo.audio.tape.Desk
import com.emilioeh.tomo.audio.tape.PullTape
import com.emilioeh.tomo.audio.tape.SetLoopBars
import com.emilioeh.tomo.audio.tape.SetWholeLevel
import com.emilioeh.tomo.audio.tape.StartJam
import com.emilioeh.tomo.audio.tape.StopTapeAt
import com.emilioeh.tomo.audio.tape.onsets
import com.emilioeh.tomo.contracts.DrumVoice
import com.emilioeh.tomo.contracts.GrooveNote
import com.emilioeh.tomo.contracts.GroovePart
import com.emilioeh.tomo.contracts.GroovePattern
import com.emilioeh.tomo.contracts.GrooveTake
import com.emilioeh.tomo.contracts.JamKey
import com.emilioeh.tomo.contracts.PlayGesture
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PerformanceTest {
    private fun kicks(vararg beats: Double) = PartScore.of(GroovePart.DRUMS, GroovePattern(1, listOf(GrooveTake(beats.map { GrooveNote(it, .25, drum = DrumVoice.KICK) }))), JamKey())
    private fun SoundRing.all(): FloatArray = ShortArray(waiting * 2).also(::take).let { all -> FloatArray(all.size / 2) { all[it * 2] / 32_767f } }

    @Test
    fun it_is_what_he_hears_without_the_click() {
        fun heard(click: Boolean): Pair<FloatArray, FloatArray> {
            val desk = Desk()
            val ring = SoundRing(8)
            desk.post(SetPartNotes(GroovePart.DRUMS, kicks(0.0, 1.5)), SetMetronome(click), SetWholeLevel(.5f), StartPerformance(ring), StartJam(countIn = false))
            val from = desk.frame.toInt()
            desk.run(96_000)
            desk.post(PullTape(0.0))
            desk.run(48_000)
            return ring.all() to desk.left.copyOfRange(from, from + 144_000)
        }
        val (kept, heard) = heard(click = false)
        assertEquals(heard.size, kept.size)
        assertTrue(kept.indices.all { abs(kept[it] - heard[it]) < 2 / 32_767f }, "to the very frame, his finger on the tape and loudness too")
        assertTrue(kept.maxOf { abs(it) } > .05f)
        val (clicked, loud) = heard(click = true)
        assertTrue(kept.contentEquals(clicked), "no click in it")
        assertFalse(loud.contentEquals(heard))
    }

    @Test
    fun the_fm1_is_in_it_on_the_beat() {
        for ((outMs, inMs) in listOf(0.0 to 0.0, 40.0 to 12.0, 90.0 to 25.0)) {
            val desk = Desk(outMs = outMs, fm1LateMs = inMs)
            var beat = Long.MAX_VALUE
            // It plays a beat after each kick, so that both can be told apart.
            desk.fm1 = { frame -> if (frame >= beat && (frame - beat) % 48_000L in 24_000L until 24_400L) .5f else 0f }
            desk.run(48_000)
            val ring = SoundRing(8)
            desk.post(SetPartNotes(GroovePart.DRUMS, kicks(0.0, 2.0)), StartPerformance(ring), StartJam(countIn = false))
            desk.run(256)
            beat = desk.engine.snapshot.clock.let { (it.barOneNanos - 1_000_000_000_000L) * 48 / 1_000_000 }
            desk.run(96_000 * 2)
            val kept = ring.all()
            val hits = onsets({ kept[it] }, kept.size, loud = .05f)
            assertTrue(hits.size >= 6, "$hits")
            hits.zipWithNext().forEach { (a, b) -> assertTrue(abs(b - a - 24_000) < 260, "$outMs ms out, $inMs ms in: $hits") }
        }
    }

    @Test
    fun a_full_ring_ends_it_and_what_is_in_it_stays() {
        val desk = Desk()
        val ring = SoundRing(1)
        desk.post(StartPerformance(ring))
        desk.run(60_000)
        assertTrue(ring.ended)
        assertEquals(48_000 / Desk.BLOCK * Desk.BLOCK, ring.waiting / Desk.BLOCK * Desk.BLOCK)
        ring.all()
        assertTrue(ring.done)
    }

    @Test
    fun stopping_lets_the_last_sound_out() {
        val desk = Desk()
        val ring = SoundRing(4)
        desk.post(StartPerformance(ring))
        desk.run(4_800)
        desk.play(PlayGesture.Drum(DrumVoice.KICK, 120))
        desk.run(1_280)
        desk.post(StopPerformance)
        desk.run(1_280)
        assertTrue(ring.ended)
        assertTrue(ring.all().maxOf { abs(it) } > .05f)
    }

    @Test
    fun one_that_is_kept_can_be_heard_and_stopped() {
        val desk = Desk()
        val ring = SoundRing(1)
        val tone = ShortArray(9_600 * 2) { 8_000 }
        assertTrue(ring.put(tone, 9_600))
        assertFalse(ring.put(ShortArray(48_000 * 2), 48_000), "all or nothing")
        ring.end()
        val from = desk.frame.toInt()
        desk.post(PlaySound(ring))
        desk.run(19_200)
        assertEquals(8_000 / 32_767f, desk.left[from + 4_800], .001f)
        assertEquals(0f, desk.left[from + 12_000], .001f)
        assertTrue(ring.done)

        val other = SoundRing(1).apply { put(tone, 9_600) }
        desk.post(PlaySound(other))
        desk.run(2_560)
        desk.post(PlaySound(null))
        val at = desk.frame.toInt()
        desk.run(9_600)
        assertEquals(0f, desk.left[at + 7_000], .001f)
        assertTrue((at until at + 7_000).all { abs(desk.left[it + 1] - desk.left[it]) < .02f }, "and it does not click")
    }

    @Test
    fun it_makes_no_objects() {
        val desk = Desk()
        desk.keepsSound = false
        val rings = List(60) { SoundRing(1) }
        val starts = rings.map(::StartPerformance)
        val sound = ShortArray(9_600)
        desk.post(SetPartNotes(GroovePart.DRUMS, kicks(0.0, 1.0)), StartJam(countIn = false))
        val out = FloatArray(256)
        var now = 0
        assertMakesNoObjects(stretch = 1_500, notCounted = { i ->
            if (i % 300 == 0) { desk.engine.post(starts[now]); desk.engine.post(PlaySound(rings[(now + 30) % 60])); now = (now + 1) % 60 }
            if (i % 20 == 0) rings.forEach { it.take(sound) }
        }) { desk.engine.renderBlock(out, 128, desk.nanos) }
    }

    // ---- the end of a song

    @Test
    fun a_song_ends_to_the_frame_and_nothing_of_the_next_round_is_heard() {
        val desk = Desk()
        desk.post(SetLoopBars(2), SetPartNotes(GroovePart.DRUMS, kicks(0.0)))
        desk.post(StartJam(countIn = false), QueuePartsAt(8.0, List(8) { if (it == 0) kicks(1.0) else null }), StopTapeAt(16.0))
        val from = desk.frame.toInt()
        desk.run(24_000 * 24)
        assertFalse(desk.tape.playing)
        val hits = onsets({ desk.left[from + it] }, 24_000 * 24, loud = .05f, quiet = 12_000).map { (it + 1_000) / 24_000 }
        assertEquals(listOf(0, 4, 9, 13), hits)
        // It is only for once.
        desk.post(StartJam(countIn = false))
        desk.run(24_000 * 20)
        assertTrue(desk.tape.playing)
    }

    @Test
    fun taking_the_end_back_plays_on() {
        val desk = Desk()
        desk.post(SetPartNotes(GroovePart.DRUMS, kicks(0.0)), StartJam(countIn = false), StopTapeAt(8.0))
        desk.run(24_000 * 4)
        desk.post(StopTapeAt(Double.POSITIVE_INFINITY))
        desk.run(24_000 * 8)
        assertTrue(desk.tape.playing)
    }
}
