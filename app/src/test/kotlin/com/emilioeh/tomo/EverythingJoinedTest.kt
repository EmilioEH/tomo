package com.emilioeh.tomo

import com.emilioeh.tomo.audio.Follow
import com.emilioeh.tomo.audio.SetDelays
import com.emilioeh.tomo.audio.fx.FxKnob
import com.emilioeh.tomo.audio.sampler.SampleOn
import com.emilioeh.tomo.audio.tape.LoopState
import com.emilioeh.tomo.audio.tape.RecordSource
import com.emilioeh.tomo.contracts.BeatClock
import com.emilioeh.tomo.contracts.FirmwareId
import com.emilioeh.tomo.contracts.OutputRoute
import com.emilioeh.tomo.contracts.PlayGesture
import com.emilioeh.tomo.contracts.TomoSettings
import com.emilioeh.tomo.data.audio.CaptureOwner
import com.emilioeh.tomo.data.audio.FileSound
import com.emilioeh.tomo.fakes.InMemorySettingsStore
import com.emilioeh.tomo.fxsample.SoundFrom
import com.emilioeh.tomo.fxsample.silenceWords
import com.emilioeh.tomo.play.CHORD_PADS
import com.emilioeh.tomo.profiles.Profiles
import com.emilioeh.tomo.ui.Page
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest

/** What only shows once the loops, his sounds, the FM-1 and the outputs work together. */
@OptIn(ExperimentalCoroutinesApi::class)
class EverythingJoinedTest {
    private val settings = InMemorySettingsStore(TomoSettings())
    private fun test(firmware: FirmwareId? = null, body: suspend TestScope.(Rig) -> Unit) = runTest(UnconfinedTestDispatcher()) {
        body(Rig(backgroundScope, UnconfinedTestDispatcher(testScheduler), settings = settings, firmware = firmware))
    }

    // ---- loops and tempo

    @Test
    fun a_loop_is_named_after_what_was_played() = test { tomo ->
        tomo.recordLoop(0)
        assertEquals(LoopState.PLAYING, tomo.tape.loops[0].state)
        assertEquals("Chords", tomo.model.tape.state.value.nameOf(0))
        tomo.recordLoop(1) {
            tomo.model.play.drumDown(1, com.emilioeh.tomo.contracts.DrumVoice.KICK)
            tomo.model.play.drumUp(1)
        }
        assertEquals("Drums", tomo.model.tape.state.value.nameOf(1))
    }

    @Test
    fun tempo_change_with_loops_warns_first() = test { tomo ->
        tomo.model.setBpm(100)
        assertNull(tomo.model.ui.value.askedBpm, "nothing to warn about yet")
        tomo.recordLoop(0)
        tomo.model.setBpm(120)
        assertEquals(120, tomo.model.ui.value.askedBpm)
        assertEquals(100, tomo.model.ui.value.bpm)
        tomo.model.answerNewBpm(false)
        assertEquals(100, tomo.model.ui.value.bpm)
        tomo.model.setBpm(120)
        tomo.model.answerNewBpm(true)
        assertEquals(120.0, tomo.phone.clock.bpm)
        tomo.model.setBpm(130) // once per jam is enough
        assertEquals(130, tomo.model.ui.value.bpm)
    }

    @Test
    fun trim_is_kept_per_route() = test { tomo ->
        fun trim() = tomo.phone.posted.filterIsInstance<SetDelays>().last().trimMs
        assertEquals(22, trim(), "what his Fold measured")
        tomo.audio.plug(OutputRoute.OTHER)
        tomo.model.useOutput(OutputRoute.OTHER)
        assertEquals(0, trim())
        tomo.model.setTrim(45)
        assertEquals(45, trim())
        tomo.model.useOutput(OutputRoute.SPEAKER)
        assertEquals(22, trim())
        assertEquals(mapOf(OutputRoute.OTHER to 45), settings.settings.first().delayTrimMs)
    }

    @Test
    fun lining_up_takes_eight_taps() = test { tomo ->
        tomo.model.startLineUp()
        tomo.run(1.0)
        assertTrue(tomo.phone.metronome)
        val clock = tomo.phone.clock
        for (tap in 0 until 10) tomo.model.tapAlongNow(clock.barOneNanos + ((tap + 1) * 60e9 / clock.bpm).toLong() + 30_000_000)
        val done = assertNotNull(tomo.model.ui.value.lineUp)
        assertEquals(30, assertNotNull(done.trimMs), "he heard it 30 ms late")
        assertFalse(tomo.phone.metronome)
        assertEquals(30, settings.settings.first().delayTrimMs[OutputRoute.SPEAKER])
    }

    // ---- the FM-1 and the beat

    @Test
    fun the_fm1_starts_and_stops_with_the_loops() = test(FirmwareId.MELODEE) { tomo ->
        assertNull(tomo.link.drivenClock)
        tomo.recordLoop(0)
        val clock = assertNotNull(tomo.link.drivenClock)
        assertTrue(clock.running)
        assertEquals(96.0, clock.bpm)
        tomo.model.tape.pause()
        tomo.run(.1)
        assertNull(tomo.link.drivenClock)
    }

    @Test
    fun the_loops_follow_the_fm1() = test(FirmwareId.MELODEE) { tomo ->
        tomo.recordLoop(0)
        tomo.model.setFollow(true)
        assertNull(tomo.link.drivenClock, "only one of them leads")
        tomo.link.sendClock(BeatClock(true, 110.0, tomo.phone.nanos))
        tomo.run(1.0)
        assertTrue(tomo.phone.posted.any { it is Follow })
        assertTrue(tomo.tape.playing)
        assertEquals(110, tomo.model.ui.value.bpm)
        tomo.link.sendClock(BeatClock(false, 110.0, tomo.phone.nanos))
        tomo.run(.3)
        assertFalse(tomo.tape.playing)

        tomo.link.unplug()
        assertFalse(tomo.model.ui.value.follow)
        assertEquals(110.0, tomo.phone.clock.bpm, 1.0, "the tempo stays")
    }

    // ---- his sounds on the FM-1's keys

    @Test
    fun arming_sets_sampler_only_and_disarming_restores() = test(FirmwareId.MELODEE) { tomo ->
        tomo.model.tape.recordFrom(RecordSource.FM1_ONLY)
        tomo.model.letKeysPlaySounds(true)
        assertEquals(RecordSource.SAMPLER_ONLY, tomo.tape.source)
        tomo.model.letKeysPlaySounds(false)
        assertEquals(RecordSource.FM1_ONLY, tomo.tape.source)
        assertNull(tomo.link.keyListener)
    }

    @Test
    fun stays_armed_when_changing_page() = test(FirmwareId.MELODEE) { tomo ->
        tomo.recordSound()
        tomo.model.letKeysPlaySounds(true)
        for (page in Page.entries) tomo.model.openPage(page)
        assertTrue(tomo.model.ui.value.keysPlaySounds)
        tomo.link.pressKey(1, 64, 90, 0)
        assertEquals(SampleOn(0, 64, 90), tomo.phone.posted.last())
        tomo.run(.1)
        assertTrue(tomo.phone.now.soundsPlaying != 0)
    }

    @Test
    fun unplug_lets_go() = test(FirmwareId.MELODEE) { tomo ->
        tomo.recordSound(3.0)
        tomo.model.sound.setMode(com.emilioeh.tomo.contracts.SampleMode.LOOP)
        tomo.model.letKeysPlaySounds(true)
        tomo.link.pressKey(1, 60, 90, 0)
        tomo.run(.1)
        assertTrue(tomo.phone.now.soundsPlaying != 0)
        tomo.link.unplug()
        tomo.run(.5)
        assertEquals(0, tomo.phone.now.soundsPlaying)
        assertFalse(tomo.model.ui.value.keysPlaySounds)
        assertEquals(RecordSource.FM1_AND_SAMPLER, tomo.tape.source)
    }

    // ---- where the sound goes

    @Test
    fun monitor_is_off_at_every_start() = test(FirmwareId.MELODEE) { tomo -> assertFalse(tomo.model.ui.value.monitor) }

    @Test
    fun fm1_return_and_monitor_never_together() = test(FirmwareId.MELODEE) { tomo ->
        tomo.audio.plug(OutputRoute.FM1_RETURN, OutputRoute.BLUETOOTH)
        tomo.model.setMonitor(true)
        assertTrue(tomo.model.ui.value.monitor)
        tomo.model.useOutput(OutputRoute.FM1_RETURN)
        assertFalse(tomo.model.ui.value.monitor)
        tomo.model.setMonitor(true)
        assertFalse(tomo.model.ui.value.monitor)
        tomo.model.useOutput(OutputRoute.SPEAKER)
        assertFalse(tomo.model.ui.value.monitor, "it never comes back by itself")
    }

    @Test
    fun fm1_return_is_only_offered_when_the_fm1_can_play_it() = test(FirmwareId.FOMNI) { tomo ->
        tomo.audio.plug(OutputRoute.FM1_RETURN)
        assertFalse(tomo.model.ui.value.mayPlayThroughFm1)
        tomo.model.useOutput(OutputRoute.FM1_RETURN)
        assertEquals(OutputRoute.SPEAKER, tomo.model.ui.value.output)
        tomo.link.plugIn(Profiles.of(FirmwareId.MELODEE))
        assertTrue(tomo.model.ui.value.mayPlayThroughFm1)
    }

    @Test
    fun bluetooth_warns_once_and_keeps_monitor_off() = test(FirmwareId.MELODEE) { tomo ->
        tomo.audio.plug(OutputRoute.BLUETOOTH)
        tomo.model.setMonitor(true)
        tomo.model.useOutput(OutputRoute.BLUETOOTH)
        assertTrue("late" in tomo.model.ui.value.message.orEmpty())
        assertFalse(tomo.model.ui.value.monitor || tomo.model.ui.value.mayMonitor)
        tomo.model.tell(null)
        tomo.model.useOutput(OutputRoute.SPEAKER)
        tomo.model.useOutput(OutputRoute.BLUETOOTH)
        assertNull(tomo.model.ui.value.message)
    }

    @Test
    fun losing_the_output_never_goes_loud() = test(FirmwareId.MELODEE) { tomo ->
        tomo.audio.plug(OutputRoute.OTHER)
        tomo.model.useOutput(OutputRoute.OTHER)
        tomo.recordLoop(0)
        tomo.model.setMonitor(true)
        tomo.model.setMetronome(true)
        tomo.audio.lose()
        tomo.run(.1)
        assertFalse(tomo.tape.playing || tomo.phone.metronome || tomo.model.ui.value.monitor)
        assertEquals(OutputRoute.SPEAKER, tomo.model.ui.value.output)
        assertTrue("stopped the music" in tomo.model.ui.value.message.orEmpty())
        assertEquals(LoopState.PLAYING, tomo.tape.loops[0].state, "nothing is lost")
    }

    // ---- his own sounds

    @Test
    fun recording_from_the_mic_makes_room_and_then_gives_it_back() = test { tomo ->
        tomo.recordLoop(0)
        tomo.model.setMetronome(true)
        tomo.model.sound.record(SoundFrom.MIC)
        assertEquals(CaptureOwner.FOLD_MIC, tomo.audio.owner)
        tomo.run(.1)
        assertFalse(tomo.tape.playing || tomo.phone.metronome, "the mic would hear them")
        tomo.audio.hear(1.0)
        tomo.run(.1)
        tomo.model.sound.keep()
        assertEquals(CaptureOwner.IDLE, tomo.audio.owner)
        assertTrue(tomo.phone.metronome)
        assertEquals("Mic 1", assertNotNull(tomo.model.sound.state.value.sounds[0]).name)
    }

    @Test
    fun thirty_seconds_end_by_themselves() = test { tomo ->
        tomo.model.sound.record(SoundFrom.MIC)
        tomo.audio.hear(31.0)
        tomo.run(.1)
        assertNull(tomo.model.sound.state.value.catching)
        assertNotNull(tomo.model.sound.state.value.sounds[0])
    }

    @Test
    fun three_seconds_of_silence_says() = test { tomo ->
        tomo.model.sound.record(SoundFrom.APP)
        tomo.audio.hear(3.5, channels = 2) { 0.0 }
        tomo.model.look()
        assertTrue("doesn't allow recording" in tomo.model.sound.state.value.catching?.silenceWords().orEmpty())
        tomo.model.sound.keep()
        assertNull(tomo.model.sound.state.value.sounds[0], "silence is not kept")
        assertNotNull(tomo.model.sound.state.value.message)
    }

    @Test
    fun picking_nothing_changes_nothing() = test { tomo ->
        val before = tomo.model.sound.state.value
        tomo.model.sound.openFile { null }
        assertEquals(before, tomo.model.sound.state.value)
        tomo.model.sound.openFile { FileSound.Problem("This is not music.") }
        assertEquals("This is not music.", tomo.model.sound.state.value.message)
    }

    @Test
    fun warmth_is_one_processor() = test { tomo ->
        tomo.model.sound.setFx(FxKnob.WARMTH, .73f)
        assertEquals(.73f, tomo.model.sound.state.value.fx.getValue(FxKnob.WARMTH))
        assertEquals(1, tomo.phone.posted.filterIsInstance<com.emilioeh.tomo.audio.fx.SetFx>().filter { it.knob == FxKnob.WARMTH && it.value == .73f }.size)
    }

    // ---- X/Y

    @Test
    fun xy_pad_moves_phone_effects_or_live_fm1_knobs() = test { tomo ->
        val sound = tomo.model.sound
        assertTrue(sound.state.value.targets.none { it.onFm1 })
        sound.moveXy(.8f, .7f)
        assertEquals(.8f, sound.state.value.fx.getValue(FxKnob.FILTER))
        assertEquals(.7f, sound.state.value.fx.getValue(FxKnob.SPACE))

        tomo.link.plugIn(Profiles.of(FirmwareId.FOMNI))
        assertTrue(sound.state.value.targets.none { it.onFm1 }, "its knobs cannot be turned from here")

        tomo.link.plugIn(Profiles.of(FirmwareId.MELODEE))
        val cutoff = sound.state.value.targets.first { it.id == "fm1:cutoff" }
        sound.setXy(cutoff, sound.state.value.y)
        sound.moveXy(.6f, .4f)
        assertTrue(PlayGesture.Knob("cutoff", .6f) in tomo.link.performed)
        assertEquals(.8f, sound.state.value.fx.getValue(FxKnob.FILTER), "left alone")
    }

    @Test
    fun xy_presets_are_kept_per_firmware() = test(FirmwareId.MELODEE) { tomo ->
        val sound = tomo.model.sound
        fun target(id: String) = sound.state.value.targets.first { it.id == id }
        sound.setXy(target("fm1:cutoff"), target("fm1:resonance"))
        tomo.link.plugIn(Profiles.of(FirmwareId.SLOOP))
        assertEquals(FxKnob.FILTER.id, sound.state.value.x.id, "each has its own")
        sound.setXy(target("fm1:glide"), target("fm1:pan"))
        tomo.link.plugIn(Profiles.of(FirmwareId.MELODEE))
        assertEquals("fm1:cutoff" to "fm1:resonance", sound.state.value.x.id to sound.state.value.y.id)

        // And it is still there the next time.
        val next = Rig(backgroundScope, UnconfinedTestDispatcher(testScheduler), settings = settings, firmware = FirmwareId.SLOOP)
        assertEquals("fm1:glide" to "fm1:pan", next.model.sound.state.value.run { x.id to y.id })
    }

    @Test
    fun held_chords_end_up_on_tape() = test { tomo ->
        tomo.recordLoop(0) { tomo.model.play.chordDown(1, CHORD_PADS[0]); tomo.run(.5); tomo.model.play.chordUp(1) }
        tomo.run(tomo.barSeconds)
        val peaks = assertNotNull(tomo.tape.loops[0].peaks)
        assertTrue(peaks.max() > .02f && peaks.min() < peaks.max() / 3, peaks.joinToString { "%.2f".format(it) })
        assertTrue(abs(tomo.tape.loops[0].bars - 1) == 0)
    }
}
