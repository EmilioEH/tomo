package com.emilioeh.tomo.audio.fx

import com.emilioeh.tomo.audio.SetTempo
import com.emilioeh.tomo.audio.assertMakesNoObjects
import com.emilioeh.tomo.audio.groove.PartScore
import com.emilioeh.tomo.audio.groove.PlayPart
import com.emilioeh.tomo.audio.groove.SetPartNotes
import com.emilioeh.tomo.audio.hzOf
import com.emilioeh.tomo.audio.mixdown
import com.emilioeh.tomo.audio.peak
import com.emilioeh.tomo.audio.rmsDb
import com.emilioeh.tomo.audio.sampler.SampleEdits
import com.emilioeh.tomo.audio.sampler.SampleOn
import com.emilioeh.tomo.audio.sampler.SetSample
import com.emilioeh.tomo.audio.sampler.Sound
import com.emilioeh.tomo.audio.strengthAt
import com.emilioeh.tomo.audio.tape.Desk
import com.emilioeh.tomo.audio.tape.HIS_SOUNDS
import com.emilioeh.tomo.audio.tape.SetTapePlaying
import com.emilioeh.tomo.audio.tape.SetTapeStop
import com.emilioeh.tomo.audio.tape.TapTrack
import com.emilioeh.tomo.contracts.DrumVoice
import com.emilioeh.tomo.contracts.GrooveNote
import com.emilioeh.tomo.contracts.GroovePart
import com.emilioeh.tomo.contracts.GroovePattern
import com.emilioeh.tomo.contracts.GrooveTake
import com.emilioeh.tomo.contracts.JamKey
import com.emilioeh.tomo.fakes.TonePcmSource
import java.nio.ShortBuffer
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Warmth, echo and space for one part alone. At 120 a beat has 24,000 frames. */
class TrackFxTest {
    private val beat = 24_000
    private fun score(part: GroovePart, vararg notes: GrooveNote) = SetPartNotes(part, PartScore.of(part, GroovePattern(1, listOf(GrooveTake(notes.toList()))), JamKey()))
    private val kick = score(GroovePart.DRUMS, GrooveNote(0.0, .25, drum = DrumVoice.KICK))
    private val hat = score(GroovePart.DRUMS, GrooveNote(0.0, .25, drum = DrumVoice.CLOSED_HAT))
    private fun note(part: GroovePart, pitch: Int, beats: Double) = score(part, GrooveNote(0.0, beats, place = JamKey().place(pitch)))

    @Test
    fun at_rest_a_part_comes_out_as_it_went_in() {
        val plain = Desk().apply { post(kick, note(GroovePart.BASS, 40, 2.0), SetTapePlaying(true)); run(beat * 4) }
        val back = Desk().apply {
            for (knob in TRACK_KNOBS) post(SetTrackFx(1, knob, .5f), SetTrackFx(1, knob, 0f))
            post(kick, note(GroovePart.BASS, 40, 2.0), SetTapePlaying(true)); run(beat * 4)
        }
        assertContentEquals(plain.left.copyOf(beat * 4), back.left.copyOf(beat * 4))
    }

    @Test
    fun the_echo_of_one_part_leaves_the_others_dry() {
        fun quiet(track: Int): Float {
            val desk = Desk()
            desk.post(SetTrackFx(track, FxKnob.ECHO, .8f))
            desk.run(beat)
            val from = desk.frame.toInt()
            desk.post(hat, SetTapePlaying(true))
            desk.run(beat * 4)
            // The echo comes three quarters of a beat after the hat, when the hat is long over.
            return desk.left.peak(from + beat * 3 / 4 - 1_000, from + beat * 3 / 4 + 6_000)
        }
        assertTrue(quiet(0) > .01f, "the drums have an echo")
        assertTrue(quiet(1) < 1e-6f, "and the echo of the bass does not touch them")
    }

    @Test
    fun space_rings_on_after_the_note_and_then_there_is_silence() {
        val desk = Desk()
        desk.post(SetTrackFx(3, FxKnob.SPACE, .8f))
        desk.run(beat)
        desk.post(PlayPart(GroovePart.LEAD, 72, null, 100)); desk.run(beat)
        desk.post(PlayPart(GroovePart.LEAD, 72, null, 0)); desk.run(beat / 2)
        val end = desk.frame.toInt()
        desk.run(beat * 12)
        assertTrue(desk.left.peak(end, end + beat) > .003f, "what he plays by hand is in the room too")
        assertTrue(desk.left.peak(end + beat * 10, end + beat * 12) < .0005f)
    }

    @Test
    fun warmth_makes_a_part_rounder_and_about_as_loud() {
        fun played(warmth: Float): Desk = Desk().apply {
            post(SetTrackFx(3, FxKnob.WARMTH, warmth), note(GroovePart.LEAD, 60, 4.0)); run(beat)
            post(SetTapePlaying(true)); run(beat * 4)
        }
        val dry = played(0f)
        val warm = played(1f)
        assertTrue(abs(dry.left.rmsDb(beat * 2, beat * 4) - warm.left.rmsDb(beat * 2, beat * 4)) < 4)
        var other = 0f
        for (i in beat * 2 until beat * 4) other = maxOf(other, abs(dry.left[i] - warm.left[i]))
        assertTrue(other > .01f, "and it is another sound")
    }

    @Test
    fun a_recording_gets_the_effects_of_its_part_and_goes_on_tape_without_them() {
        fun recorded(echo: Float): Desk = Desk().apply {
            post(SetTrackFx(0, FxKnob.ECHO, echo)); run(beat)
            post(TapTrack(0)); run(beat * 4)
            post(PlayPart(GroovePart.DRUMS, DrumVoice.CLOSED_HAT.ordinal, null, 110)); run(beat * 3)
        }
        val dry = recorded(0f)
        val wet = recorded(.8f)
        wet.run(beat * 5); dry.run(beat * 5)
        for (one in listOf(wet, dry)) {
            one.post(TapTrack(0))
            one.run(beat * 4)
            one.run(beat * 8 * one.loop(0).bars)
        }
        val round = beat * 4 * dry.loop(0).bars
        assertContentEquals(dry.tapeOf(0), wet.tapeOf(0), "the tape has the plain sound")
        val a = (0 until round).sumOf { abs(dry.left[dry.frame.toInt() - 1 - it]).toDouble() }
        val b = (0 until round).sumOf { abs(wet.left[wet.frame.toInt() - 1 - it]).toDouble() }
        assertTrue(b > a * 1.2, "and he hears it with the echo: $a and $b")
    }

    @Test
    fun his_own_sounds_have_their_own() {
        val desk = Desk()
        val blip = SampleEdits(Sound(ShortBuffer.wrap(ShortArray(2_400) { if (it % 40 < 20) 12_000 else -12_000 }), 1, 2_400))
        desk.post(SetSample(0, blip), SetTrackFx(HIS_SOUNDS, FxKnob.ECHO, .8f))
        desk.run(beat)
        val from = desk.frame.toInt()
        desk.post(SampleOn(0, 60)); desk.run(beat * 2)
        assertTrue(desk.left.peak(from + beat * 3 / 4, from + beat) > .02f)
    }

    @Test
    fun a_shared_mix_has_them_as_well() {
        val desk = Desk()
        desk.engine.loadTrack(2, TonePcmSource(hzOf(60), 2, 96_000), 1, 120.0, .8f, false, 1f, hasPhone = true, hasFm1 = false)
        desk.run(1_000)
        desk.engine.freezeTracks().use { frozen ->
            val dry = mixdown(frozen, emptyMap(), 120.0, 1).frames
            val fx = mapOf(FxKnob.SPACE.idOn(2) to .9f)
            val wet = mixdown(frozen, fx, 120.0, 1)
            assertEquals(dry + 240_000 - 4_800, wet.frames)
            val out = ShortBuffer.allocate(wet.frames * 2)
            var at = 0
            while (at < wet.frames) at += wet.read(at, out, 4_000)
            val left = FloatArray(wet.frames) { out.get(it * 2) / 32_767f }
            assertTrue(left.strengthAt(hzOf(60), wet.frames - 238_000, wet.frames - 226_000) > .003, "the room rings on")
        }
    }

    @Test
    fun turning_them_never_clicks_and_tape_stop_is_quiet_at_its_end() {
        val desk = Desk()
        desk.post(note(GroovePart.LEAD, 60, 4.0), SetTapePlaying(true)); desk.run(beat * 2)
        for (step in 1..40) {
            desk.post(SetTrackFx(3, TRACK_KNOBS[step % 3], (step * 7 % 10) / 10f)); desk.run(1_200)
        }
        var jump = 0f
        for (i in beat until desk.frame.toInt()) jump = maxOf(jump, abs(desk.left[i] - desk.left[i - 1]))
        assertTrue(jump < .06f, "$jump")
        for (knob in TRACK_KNOBS) desk.post(SetTrackFx(3, knob, 0f))
        desk.post(SetTapeStop(true)); desk.run(beat * 16)
        assertTrue(desk.left.peak(desk.frame.toInt() - beat, desk.frame.toInt()) < .001f)
    }

    @Test
    fun they_make_no_objects() {
        val desk = Desk().apply { keepsSound = false }
        desk.post(SetTempo(120.0), kick, note(GroovePart.BASS, 40, 1.0), note(GroovePart.LEAD, 72, 1.0), SetTapePlaying(true))
        for (track in 0..HIS_SOUNDS) for (knob in TRACK_KNOBS) desk.post(SetTrackFx(track, knob, .5f))
        val out = FloatArray(256)
        assertMakesNoObjects(stretch = 1_500) { desk.engine.renderBlock(out, 128, desk.nanos) }
    }
}
