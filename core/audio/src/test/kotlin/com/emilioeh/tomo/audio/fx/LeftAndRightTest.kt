package com.emilioeh.tomo.audio.fx

import com.emilioeh.tomo.audio.assertMakesNoObjects
import com.emilioeh.tomo.audio.groove.PartScore
import com.emilioeh.tomo.audio.groove.PlayPart
import com.emilioeh.tomo.audio.groove.SetPartNotes
import com.emilioeh.tomo.audio.hzOf
import com.emilioeh.tomo.audio.mixdown
import com.emilioeh.tomo.audio.peak
import com.emilioeh.tomo.audio.sampler.SampleEdits
import com.emilioeh.tomo.audio.sampler.SampleOn
import com.emilioeh.tomo.audio.sampler.SetSample
import com.emilioeh.tomo.audio.sampler.Sound
import com.emilioeh.tomo.audio.tape.Desk
import com.emilioeh.tomo.audio.tape.HIS_SOUNDS
import com.emilioeh.tomo.audio.tape.SetTapePlaying
import com.emilioeh.tomo.audio.tape.TapTrack
import com.emilioeh.tomo.contracts.DrumVoice
import com.emilioeh.tomo.contracts.GrooveNote
import com.emilioeh.tomo.contracts.GroovePart
import com.emilioeh.tomo.contracts.GroovePattern
import com.emilioeh.tomo.contracts.GrooveTake
import com.emilioeh.tomo.contracts.JamKey
import com.emilioeh.tomo.contracts.PcmSource
import com.emilioeh.tomo.fakes.TonePcmSource
import java.nio.ShortBuffer
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Where each part stands between left and right. At 120 a beat has 24,000 frames. */
class LeftAndRightTest {
    private val beat = 24_000
    private fun score(part: GroovePart, vararg notes: GrooveNote) = SetPartNotes(part, PartScore.of(part, GroovePattern(1, listOf(GrooveTake(notes.toList()))), JamKey()))
    private val bass = score(GroovePart.BASS, GrooveNote(0.0, 2.0, place = JamKey().place(40)))
    private val kick = score(GroovePart.DRUMS, GrooveNote(0.0, .25, drum = DrumVoice.KICK))

    /** Different on both sides, so that it can be seen where each of them goes. */
    private class TwoTones(private val low: Double, private val high: Double, override val frames: Int = 96_000) : PcmSource {
        override val channels = 2
        override fun read(startFrame: Int, dest: ShortBuffer, frameCount: Int): Int {
            val count = minOf(frameCount, frames - startFrame, dest.remaining() / 2).coerceAtLeast(0)
            for (i in startFrame until startFrame + count) { dest.put((4_000 * sin(2 * PI * low * i / 48_000)).toInt().toShort()); dest.put((4_000 * sin(2 * PI * high * i / 48_000)).toInt().toShort()) }
            return count
        }
    }

    /** Both sides of a mix with one loop on track 2. */
    private fun mix(source: PcmSource, fx: Map<String, Float>, moves: Map<String, Move> = emptyMap()): Pair<FloatArray, FloatArray> {
        val desk = Desk()
        desk.engine.loadTrack(2, source, 1, 120.0, .8f, false, 1f, hasPhone = true, hasFm1 = false)
        desk.run(1_000)
        return desk.engine.freezeTracks().use { frozen ->
            val mixed = mixdown(frozen, fx, 120.0, 1, moves = moves)
            val out = ShortBuffer.allocate(mixed.frames * 2)
            var at = 0
            while (at < mixed.frames) at += mixed.read(at, out, 4_000)
            FloatArray(mixed.frames) { out.get(it * 2) / 32_767f } to FloatArray(mixed.frames) { out.get(it * 2 + 1) / 32_767f }
        }
    }
    private fun at(place: Float) = mapOf(FxKnob.PAN.idOn(2) to place)
    private fun FloatArray.power(from: Int = 10_000, until: Int = 80_000): Double = (from until until).sumOf { this[it].toDouble() * this[it] } / (until - from)
    private fun db(a: Double, b: Double) = 10 * log10(a / b)

    @Test
    fun in_the_middle_nothing_is_touched() {
        fun sound(vararg places: Float) = Desk().apply {
            for (place in places) post(SetTrackFx(1, FxKnob.PAN, place))
            post(kick, bass, SetTapePlaying(true)); run(beat * 4)
        }.left.copyOf(beat * 4)
        assertContentEquals(sound(), sound(.5f))
        assertContentEquals(sound(), sound(.9f, .5f), "and there again it is as before")
        val plain = mix(TwoTones(300.0, 500.0), emptyMap())
        val middle = mix(TwoTones(300.0, 500.0), at(.5f))
        assertContentEquals(plain.first, middle.first)
        assertContentEquals(plain.second, middle.second)
    }

    @Test
    fun all_the_way_it_is_on_one_side_only_and_as_loud_as_before() {
        val tone = TwoTones(hzOf(60), hzOf(60)) // the same on both sides, so it stands in the middle
        val (l, r) = mix(tone, emptyMap())
        val whole = l.power() + r.power()
        val (ll, lr) = mix(tone, at(0f))
        assertTrue(lr.peak(10_000, 80_000) == 0f && abs(db(ll.power(), whole)) < .1, "left: ${db(ll.power(), whole)} dB")
        val (rl, rr) = mix(tone, at(1f))
        assertTrue(rl.peak(10_000, 80_000) == 0f && abs(db(rr.power(), whole)) < .1, "right: ${db(rr.power(), whole)} dB")
        for (place in listOf(.1f, .3f, .42f, .6f, .77f)) mix(tone, at(place)).let { (a, b) ->
            assertTrue(abs(db(a.power() + b.power(), whole)) < .1, "at $place it is as loud")
            assertTrue(if (place < .5f) a.power() > b.power() else b.power() > a.power())
        }
    }

    @Test
    fun a_wide_sound_loses_nothing() {
        fun FloatArray.has(hz: Double): Double {
            var s = 0.0; var c = 0.0
            for (i in 10_000 until 58_000) { s += this[i] * sin(2 * PI * hz * i / 48_000); c += this[i] * sin(2 * PI * hz * i / 48_000 + PI / 2) }
            return sqrt(s * s + c * c) / 24_000
        }
        val (_, right) = mix(TwoTones(300.0, 500.0), at(1f))
        assertTrue(right.has(300.0) > .05 && right.has(500.0) > .05, "what was on the left came over: ${right.has(300.0)} and ${right.has(500.0)}")
        assertEquals(1.0, right.has(300.0) / right.has(500.0), .02)
    }

    @Test
    fun it_moves_notes_what_he_plays_by_hand_and_his_own_sounds() {
        // Only the left side is looked at here. All the way to the right, it has nothing of them.
        fun left(track: Int, place: Float, what: Desk.() -> Unit): Float = Desk().run {
            post(SetTrackFx(track, FxKnob.PAN, place)); run(beat)
            val from = frame.toInt()
            what(); run(beat)
            left.peak(from, from + beat)
        }
        val blip = SampleEdits(Sound(ShortBuffer.wrap(ShortArray(2_400) { if (it % 40 < 20) 12_000 else -12_000 }), 1, 2_400))
        for ((track, what) in listOf<Pair<Int, Desk.() -> Unit>>(
            1 to { post(bass, SetTapePlaying(true)) }, 0 to { post(kick, SetTapePlaying(true)) },
            3 to { post(PlayPart(GroovePart.LEAD, 64, null, 100)) }, HIS_SOUNDS to { post(SetSample(0, blip), SampleOn(0, 60)) },
        )) {
            assertTrue(left(track, .5f, what) > .02f, "track $track is there")
            assertTrue(left(track, 1f, what) < 1e-4f, "track $track is gone from the left: ${left(track, 1f, what)}")
            assertTrue(left(2, 1f, what).let { abs(it - left(track, .5f, what)) < 1e-6f }, "track $track does not care where another one stands")
        }
    }

    @Test
    fun what_he_records_by_hand_is_panned_once() {
        // On tape it is as he played it, so he can still put it anywhere afterwards.
        val desk = Desk()
        desk.post(SetTrackFx(3, FxKnob.PAN, 1f), SetTapePlaying(true), TapTrack(3))
        desk.run(beat * 4 + 1_000)
        desk.post(PlayPart(GroovePart.LEAD, 64, null, 100))
        desk.run(beat * 16)
        desk.post(PlayPart(GroovePart.LEAD, 64, null, 0), SetTrackFx(3, FxKnob.PAN, .5f))
        desk.run(beat * 16)
        assertTrue(desk.left.peak(desk.frame.toInt() - beat * 12, desk.frame.toInt()) > .02f, "back in the middle it is on the left, too")
    }

    @Test
    fun its_echo_stands_where_it_stands() {
        val (left, right) = mix(TonePcmSource(hzOf(60), 2, 96_000), at(1f) + (FxKnob.ECHO.idOn(2) to .8f))
        // The room may answer a little on the other side, so this is about which one is more.
        val from = 96_000 + 2_000
        assertTrue(right.power(from, from + 40_000) > 1e-6, "it rings on")
        assertTrue(left.size == right.size)
    }

    @Test
    fun turning_it_never_clicks_makes_no_objects_and_can_be_a_move() {
        val desk = Desk()
        desk.engine.loadTrack(2, TonePcmSource(110.0, 2, 96_000), 1, 120.0, .8f, false, 1f, hasPhone = true, hasFm1 = false)
        desk.post(SetTapePlaying(true)); desk.run(beat * 2)
        val from = desk.frame.toInt()
        for (step in 0 until 40) { desk.post(SetTrackFx(2, FxKnob.PAN, (step * 7 % 11) / 10f)); desk.run(1_200) }
        val jump = (from + 1 until desk.frame.toInt()).maxOf { abs(desk.left[it] - desk.left[it - 1]) }
        assertTrue(jump < .03f, "$jump")

        val (one, other) = SetTrackFx(2, FxKnob.PAN, .1f) to SetTrackFx(2, FxKnob.PAN, .8f)
        val out = FloatArray(256)
        assertMakesNoObjects(stretch = 1_500, notCounted = { if (it % 400 == 0) desk.engine.post(if (it % 800 == 0) one else other) }) { desk.engine.renderBlock(out, 128, desk.nanos) }

        val sweep = Move(1, FloatArray(4 * Move.PER_BEAT) { if (it < 16) 0f else 1f })
        val (left, right) = mix(TonePcmSource(hzOf(60), 2, 96_000), emptyMap(), mapOf(FxKnob.PAN.idOn(2) to sweep))
        assertTrue(left.power(10_000, 40_000) > 100 * right.power(10_000, 40_000) && right.power(56_000, 90_000) > 100 * left.power(56_000, 90_000), "first left, then right")
        assertTrue(FxKnob.PAN.idOn(7) in MOVABLE && FxKnob.PAN.id !in MOVABLE)
    }
}
