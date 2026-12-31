package com.emilioeh.tomo.audio

import com.emilioeh.tomo.audio.fx.FxKnob
import com.emilioeh.tomo.audio.fx.SetFx
import com.emilioeh.tomo.audio.fx.SetTrackFx
import com.emilioeh.tomo.audio.fx.TRACK_KNOBS
import com.emilioeh.tomo.audio.groove.PartScore
import com.emilioeh.tomo.audio.groove.PartSound
import com.emilioeh.tomo.audio.groove.QueuePartsAt
import com.emilioeh.tomo.audio.groove.SetPartNotes
import com.emilioeh.tomo.audio.groove.SetPartPlayer
import com.emilioeh.tomo.audio.groove.SetPartSound
import com.emilioeh.tomo.audio.sampler.SampleEdits
import com.emilioeh.tomo.audio.sampler.SampleOn
import com.emilioeh.tomo.audio.sampler.SetSample
import com.emilioeh.tomo.audio.sampler.Sound
import com.emilioeh.tomo.audio.tape.LetGoOfTape
import com.emilioeh.tomo.audio.tape.LoopState
import com.emilioeh.tomo.audio.tape.PullTape
import com.emilioeh.tomo.audio.tape.RecordFirst
import com.emilioeh.tomo.audio.tape.SetOverdub
import com.emilioeh.tomo.audio.tape.SetTapePlaying
import com.emilioeh.tomo.audio.tape.TRACKS
import com.emilioeh.tomo.audio.tape.TapeMemory
import com.emilioeh.tomo.contracts.BeatClock
import com.emilioeh.tomo.contracts.Chord
import com.emilioeh.tomo.contracts.ChordQuality
import com.emilioeh.tomo.contracts.DrumVoice
import com.emilioeh.tomo.contracts.GrooveNote
import com.emilioeh.tomo.contracts.GroovePart
import com.emilioeh.tomo.contracts.GroovePattern
import com.emilioeh.tomo.contracts.GrooveTake
import com.emilioeh.tomo.contracts.JamKey
import com.emilioeh.tomo.contracts.KeyPlace
import com.emilioeh.tomo.contracts.PlayGesture.Drum
import com.emilioeh.tomo.contracts.PlayGesture.PlayChord
import com.emilioeh.tomo.contracts.PlayGesture.Strum
import com.emilioeh.tomo.contracts.SampleMode
import com.emilioeh.tomo.fakes.TonePcmSource
import java.lang.management.ManagementFactory
import kotlin.math.PI
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Notes in all four parts, four loops with a new layer on one, six of his sounds, all effects, the FM-1 coming in, chords, strings, drums and clicks. */
class EverythingOnTest {
    private var nanos = 1_000_000_000_000L
    private val engine = KotlinDspEngine(SoundCharacter.SOFT_ORGAN, NanoClock { nanos }, TapeMemory())
    private val out = FloatArray(BLOCK * 2)
    private val fm1 = ShortArray(441 * 2) { (6_000 * sin(2 * PI * 440 * (it / 2) / 44_100)).toInt().toShort() }
    private var cable = 0.0
    private val c = Chord(0, ChordQuality.MAJOR)

    private fun step() {
        engine.renderBlock(out, BLOCK, nanos + 40_000_000)
        nanos += BLOCK * 1_000_000_000L / 48_000
    }

    private fun plugFm1() {
        cable += BLOCK / 480.0
        while (cable >= 1) { engine.fm1Input.write(fm1, 441, nanos - 15_000_000); cable-- }
    }

    private fun allOn() {
        engine.fm1Input.open(44_100, 2)
        for (track in 0..3) assertTrue(engine.loadTrack(track, TonePcmSource(110.0 * (track + 1), 2, 192_000), 2, 120.0, .5f, false, if (track == 3) .5f else 1f, true, true))
        for (slot in 0..5) engine.post(SetSample(slot, SampleEdits(Sound.of(TonePcmSource(200.0 + 90 * slot, 2, 48_000))!!, mode = SampleMode.LOOP, reversed = slot % 2 == 0)))
        for (slot in 0..5) engine.post(SampleOn(slot, 57 + slot))
        for (knob in FxKnob.entries) engine.post(SetFx(knob, .7f))
        for (track in 0 until TRACKS) for (knob in TRACK_KNOBS) engine.post(SetTrackFx(track, knob, .6f))
        engine.post(SetMonitor(true)); engine.post(SetMetronome(true)); engine.post(SetTempo(97.0)); engine.post(SetTapePlaying(true))
        // Recordings are louder than notes, so these are worked on without being heard.
        val chords = List(16) { GrooveNote(it / 4.0, .5, place = KeyPlace(it % 7), chord = ChordQuality.SEVENTH) }
        val hits = List(32) { GrooveNote(it / 8.0, .1, drum = DrumVoice.entries[it % 4]) }
        val own = List(16) { GrooveNote(it / 4.0, .5, sound = it % 6, place = KeyPlace(it % 7).takeIf { _ -> it % 2 == 0 }) }
        // Two more synths and another of his sounds, so all eight tracks are at work.
        val kinds = listOf(GroovePart.DRUMS, GroovePart.BASS, GroovePart.RHYTHM, GroovePart.LEAD, GroovePart.SAMPLES, GroovePart.LEAD, GroovePart.RHYTHM, GroovePart.SAMPLES)
        val partScores = kinds.map { PartScore.of(it, GroovePattern(1, listOf(GrooveTake(when (it) { GroovePart.DRUMS -> hits; GroovePart.SAMPLES -> own; else -> chords }))), JamKey()) }
        // The ones that are most work.
        for (sound in listOf(PartSound.REESE, PartSound.SYNTH_STRINGS, PartSound.SUPERSAW)) engine.post(SetPartSound(sound))
        engine.post(SetPartSound(PartSound.SUPERSAW, GroovePart.SIXTH)); engine.post(SetPartSound(PartSound.SYNTH_STRINGS, GroovePart.SEVENTH)); engine.post(SetPartSound(PartSound.HIS_OWN, GroovePart.EIGHTH))
        for (part in GroovePart.entries) engine.post(SetPartNotes(part, partScores[part.ordinal]))
        engine.post(SetPartPlayer(GroovePart.BASS, onPhone = false))
        engine.post(QueuePartsAt(8.0, partScores))
        engine.startFm1Bounce(4, 97.0)
        step()
        engine.post(SetOverdub(1, true))
    }

    private fun touch(block: Int) {
        if (block % 40 == 0) engine.perform(PlayChord(c))
        if (block % 6 == 0) engine.perform(Strum(block % 16, 60))
        if (block % 25 == 0) engine.perform(Drum(DrumVoice.entries[block % 4], 60))
        if (block % 90 == 0) engine.post(SetFx(FxKnob.entries[block / 90 % 7], .3f + (block % 7) * .1f))
        if (block % 700 in 300..400) engine.post(PullTape((block % 700 - 300) * -.03))
        if (block % 700 == 401) engine.post(LetGoOfTape)
        if (block % 1_500 == 1_000) engine.post(Follow(BeatClock(true, 101.0, nanos)))
        if (block % 1_500 == 1_400) engine.post(Follow(null))
    }

    @Test
    fun render_allocates_nothing_with_everything_on() {
        allOn()
        // Long enough for every kind of touch, a pull on the tape and a clock to follow.
        assertMakesNoObjects(stretch = 1_500, stretches = 8, notCounted = ::touch) {
            plugFm1()
            step()
        }
        assertEquals(63, engine.snapshot.soundsPlaying)
        assertEquals(listOf(LoopState.PLAYING, LoopState.RECORDING, LoopState.PLAYING, LoopState.PLAYING), engine.snapshot.tape.loops.take(4).map { it.state })
        assertTrue(out.all { it.isFinite() } && out.peak() in .05f..1f)
    }

    @Test
    fun a_first_recording_allocates_nothing() {
        engine.post(RecordFirst(0))
        repeat(200) { step() }
        assertMakesNoObjects(stretch = 1_500, stretches = 4, notCounted = { if (it % 180 == 0) engine.perform(Drum(DrumVoice.KICK, 100)) }) { step() }
        assertEquals(LoopState.RECORDING, engine.snapshot.tape.loops[0].state)
    }

    /** Not a promise about the Fold, only a warning when a change makes the engine much slower. */
    @Test
    fun everything_on_leaves_plenty_of_time() {
        allOn()
        // Only this thread's own work, and the calmest stretch, because the check builds the app beside it, which slows this down and
        // keeps Java from working out its fast version of the engine. A slow engine has no calm stretch, however long this looks.
        val watch = ManagementFactory.getThreadMXBean()
        fun seconds(blocks: Int): Double { val from = watch.currentThreadCpuTime; repeat(blocks) { touch(it + 1); plugFm1(); step() }; return (watch.currentThreadCpuTime - from) / 1e9 }
        seconds(3_000)
        val shares = mutableListOf<Double>()
        while (shares.size < 3 || shares.size < 12 && shares.min() >= MOST) shares += seconds(3_750) / 10
        val all = shares.joinToString { "${(it * 1_000).toInt() / 10.0}%" }
        println("Everything on takes ${(shares.min() * 1_000).toInt() / 10.0}% of the time there is on this computer, the calmest of $all")
        assertTrue(shares.min() < MOST, all)
    }

    private companion object {
        const val BLOCK = 128

        /** Of the time there is. Do not raise it: make the engine cheaper. */
        const val MOST = .5
    }
}
