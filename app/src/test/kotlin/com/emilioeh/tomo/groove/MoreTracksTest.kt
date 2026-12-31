package com.emilioeh.tomo.groove

import com.emilioeh.tomo.audio.groove.soundPlace
import com.emilioeh.tomo.contracts.TrackDoc
import com.emilioeh.tomo.contracts.SampleMode
import com.emilioeh.tomo.contracts.SampleDoc
import com.emilioeh.tomo.contracts.SessionDoc
import com.emilioeh.tomo.contracts.DrumVoice
import com.emilioeh.tomo.contracts.GroovePattern
import com.emilioeh.tomo.contracts.GrooveTake
import com.emilioeh.tomo.contracts.GrooveNote
import com.emilioeh.tomo.contracts.PartDoc
import com.emilioeh.tomo.Rig
import com.emilioeh.tomo.audio.fx.FxKnob
import com.emilioeh.tomo.audio.groove.PartSound
import com.emilioeh.tomo.audio.tape.LoopState
import com.emilioeh.tomo.contracts.GrooveDoc
import com.emilioeh.tomo.contracts.GroovePart
import com.emilioeh.tomo.open
import com.emilioeh.tomo.recording
import com.emilioeh.tomo.ui.Page
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest

/** The Samples track, and up to three more. */
@OptIn(ExperimentalCoroutinesApi::class)
class MoreTracksTest {
    private class All(val scope: TestScope) {
        val rig = Rig(scope.backgroundScope, UnconfinedTestDispatcher(scope.testScheduler))
        val model = rig.model
        val groove = model.groove
        val ui get() = groove.state.value
        fun loud(): Float { rig.phone.run(.15); return rig.phone.heard.maxOf { abs(it) } }
        fun later() = scope.testScheduler.advanceTimeBy(5_000)
    }

    private fun test(body: suspend All.() -> Unit) = runTest(UnconfinedTestDispatcher()) { All(this).body() }

    @Test
    fun a_second_bass_has_its_own_sound_notes_and_loudness() = test {
        model.addTrack(GroovePart.BASS)
        val second = GroovePart.SIXTH
        assertEquals(second, groove.part)
        assertEquals("Bass 2", ui.name(second))
        assertNotEquals(ui.of(GroovePart.BASS).sound, ui.of(second).sound)
        groove.openSteps(second)
        groove.tapSquare(0, 0.0, .25)
        assertTrue(ui.of(second).hasNotes && !ui.of(GroovePart.BASS).hasNotes)
        model.setPartVolume(second, .3f)
        model.sound.setTrackFx(second.ordinal, FxKnob.ECHO, .5f)
        rig.run(.1)
        assertEquals(.3f, rig.phone.now.tape.loops[5].volume)
        assertEquals(.8f, rig.phone.now.tape.loops[1].volume)

        model.addTrack(GroovePart.BASS)
        assertEquals("Bass 3", ui.name(GroovePart.SEVENTH))
        assertEquals(3, listOf(GroovePart.BASS, second, GroovePart.SEVENTH).map { ui.of(it).sound }.toSet().size)
        model.addTrack(GroovePart.DRUMS)
        assertTrue(!ui.canAdd)
        groove.add(GroovePart.LEAD)
        assertEquals(8, ui.tracks.size)
    }

    @Test
    fun a_track_that_is_taken_out_leaves_nothing_behind() = test {
        model.addTrack(GroovePart.LEAD)
        groove.openSteps(GroovePart.SIXTH)
        groove.tapSquare(2, 0.0, .25)
        model.sound.setTrackFx(5, FxKnob.SPACE, .7f)
        model.removeTrack(GroovePart.SIXTH)
        assertEquals(5, ui.tracks.size)
        assertEquals(GroovePart.SAMPLES, groove.part)
        assertTrue(!ui.hasNotes && !ui.hasAnyNotes)
        assertNull(groove.describe())
        model.addTrack(GroovePart.RHYTHM)
        assertTrue(!ui.of(GroovePart.SIXTH).hasNotes)
        assertEquals("Rhythm 2", ui.name(GroovePart.SIXTH))
        assertEquals(0f, model.sound.state.value.trackFx(5, FxKnob.SPACE))
        model.removeTrack(GroovePart.BASS)
        assertEquals(6, ui.tracks.size, "the first five stay")
    }

    @Test
    fun taps_on_the_sound_page_go_into_the_jam() = test {
        rig.open(recording(1), "Bark")
        groove.choose(GroovePart.DRUMS)
        groove.openSteps(GroovePart.DRUMS)
        groove.tapSquare(0, 0.0, .25)
        groove.close()
        groove.playOrPause()
        rig.run(.2)
        model.openPage(Page.SAMPLE)
        assertEquals(GroovePart.SAMPLES, groove.part)
        groove.record(rig.phone.nanos)
        rig.run(.4)
        groove.tapSound(1, 0, com.emilioeh.tomo.audio.sampler.ITS_PAD, rig.phone.nanos)
        rig.run(.1)
        groove.letGoOfSound(1, rig.phone.nanos)
        rig.run(.3)
        groove.tapSound(1, 0, 67, rig.phone.nanos)
        rig.run(.1)
        groove.letGoOfSound(1, rig.phone.nanos)
        groove.record(rig.phone.nanos)
        val notes = ui.of(GroovePart.SAMPLES).book.now.takes.single().notes.sortedBy { it.beat }
        assertEquals(listOf(0, 0), notes.map { it.sound })
        assertNull(notes[0].place)
        assertEquals(67, ui.key.jam.note(notes[1].place!!))
    }

    @Test
    fun opening_the_sound_page_never_ends_a_take() = test {
        groove.choose(GroovePart.LEAD)
        groove.record(rig.phone.nanos)
        model.openPage(Page.SAMPLE)
        assertEquals(GroovePart.LEAD, groove.part)
        assertTrue(groove.isRecording)
    }

    @Test
    fun a_sound_is_a_pad_or_a_tune_on_play() = test {
        rig.open(recording(1), "Bark")
        groove.choose(GroovePart.SAMPLES)
        assertEquals(16, groove.pads().size)
        groove.padDown(1, 0, rig.phone.nanos)
        assertTrue(loud() > .01f)
        groove.padUp(1, rig.phone.nanos)
        groove.setAllNotes(true)
        rig.run(2.0)
        groove.strum(1, 4, rig.phone.nanos)
        assertTrue(loud() > .01f)
        groove.stringUp(1, rig.phone.nanos)
        model.addTrack(GroovePart.SAMPLES)
        rig.run(2.0)
        groove.padDown(1, 0, rig.phone.nanos)
        assertTrue(loud() > .01f, "also on one he added")
        groove.padUp(1, rig.phone.nanos)
    }

    @Test
    fun a_jam_with_more_tracks_opens_as_it_was() = test {
        rig.open(recording(1), "Bark")
        groove.openSteps(GroovePart.SAMPLES)
        groove.tapSquare(0, 1.0, .25)
        model.addTrack(GroovePart.BASS)
        groove.openSteps(GroovePart.SIXTH)
        groove.tapSquare(3, 2.0, .25)
        val sound = PartSound.of(GroovePart.BASS).last()
        model.setPartSound(sound, GroovePart.SIXTH)
        model.setPartVolume(GroovePart.SIXTH, .4f)
        model.setPartVolume(GroovePart.SAMPLES, .6f)
        rig.run(.1)
        model.jams.save("More")
        later()
        model.jams.startNew()
        later()
        assertEquals(5, ui.tracks.size)
        model.jams.open(model.jams.state.value.saved.single { it.name == "More" }.id)
        later()
        rig.run(.1)
        assertEquals("Bass 2", ui.name(ui.tracks[5]))
        assertEquals(sound, ui.of(GroovePart.SIXTH).sound)
        assertEquals(1, ui.of(GroovePart.SIXTH).count)
        assertEquals(0, ui.of(GroovePart.SAMPLES).book.now.takes.single().notes.single().sound)
        assertEquals(.4f, rig.phone.now.tape.loops[5].volume)
        assertEquals(.6f, rig.phone.now.tape.loops[4].volume)
        assertTrue(rig.phone.now.tape.loops.all { it.state == LoopState.EMPTY })
    }

    @Test
    fun a_track_that_does_not_say_what_it_is_stays_away() = test {
        groove.load(GrooveDoc(parts = listOf(com.emilioeh.tomo.contracts.PartDoc(GroovePart.SEVENTH), com.emilioeh.tomo.contracts.PartDoc(GroovePart.EIGHTH, like = GroovePart.SEVENTH))))
        assertEquals(5, ui.tracks.size)
    }

    /** As build 13 and all before it saved them: four parts, and the loudness of his sounds in a drawer of its own. */
    @Test
    fun a_jam_from_before_the_samples_track_opens_as_it_was() = test {
        val drums = GroovePattern(1, listOf(GrooveTake(listOf(GrooveNote(0.0, .25, drum = DrumVoice.KICK), GrooveNote(1.0, .25, place = soundPlace(0))))))
        val old = SessionDoc(
            id = "old", name = "Old", savedAtEpochMs = 1, bpm = 100.0, loopBars = 2, tracks = listOf(TrackDoc(0, null, 0, 100.0, .5f, false)),
            samples = listOf(SampleDoc(0, "Bark", "sound-1", 0, 28_800, SampleMode.ONE_SHOT, false, false)),
            fx = mapOf("level.sounds" to .4f, "level.soundsMuted" to 1f, "level.whole" to .7f, "track.4.echo" to .3f),
            groove = GrooveDoc(parts = listOf(PartDoc(GroovePart.DRUMS, patterns = listOf(drums)), PartDoc(GroovePart.BASS), PartDoc(GroovePart.RHYTHM), PartDoc(GroovePart.LEAD))),
        )
        rig.sessions.save(old, mapOf("sound-1" to recording(1)))
        model.addTrack(GroovePart.LEAD)
        model.jams.open("old")
        later()
        rig.run(.1)
        assertEquals(GroovePart.entries.take(5), ui.tracks)
        assertEquals(2, ui.of(GroovePart.DRUMS).count)
        assertTrue(!ui.of(GroovePart.SAMPLES).hasNotes)
        val his = rig.phone.now.tape.loops[4]
        assertEquals(.4f, his.volume)
        assertTrue(his.muted)
        assertEquals(.7f, model.ui.value.levels.whole)
        assertEquals("Bark", model.sound.state.value.sounds[0]?.name)
        assertEquals(100, model.ui.value.bpm)
        // And a jam without any notes, from before Groove.
        rig.sessions.save(old.copy(id = "older", groove = null, fx = emptyMap()), mapOf("sound-1" to recording(1)))
        model.jams.open("older")
        later()
        rig.run(.1)
        assertEquals(5, ui.tracks.size)
        assertTrue(!ui.hasNotes && !rig.phone.now.tape.loops[4].muted)
        assertEquals(.8f, rig.phone.now.tape.loops[4].volume)
    }

    @Test
    fun jams_saved_within_one_moment_are_all_there() = test {
        repeat(30) { model.jams.save("Jam $it", asNew = true) }
        later()
        assertEquals(List(30) { "Jam $it" }.toSet(), model.jams.state.value.saved.map { it.name }.toSet())
    }
}
