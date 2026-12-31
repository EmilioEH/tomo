package com.emilioeh.tomo

import com.emilioeh.tomo.audio.fx.FxKnob
import com.emilioeh.tomo.audio.fx.idOn
import com.emilioeh.tomo.audio.groove.PartSound
import com.emilioeh.tomo.audio.tape.ClearTrack
import com.emilioeh.tomo.audio.tape.LoopState
import com.emilioeh.tomo.contracts.ExportedWav
import com.emilioeh.tomo.contracts.FirmwareId
import com.emilioeh.tomo.contracts.GroovePart
import com.emilioeh.tomo.contracts.MoveDoc
import com.emilioeh.tomo.contracts.PartPlayer
import com.emilioeh.tomo.contracts.PcmSource
import com.emilioeh.tomo.contracts.SampleMode
import com.emilioeh.tomo.contracts.WavExporter
import com.emilioeh.tomo.fakes.InMemorySessionStore
import com.emilioeh.tomo.groove.StepSize
import com.emilioeh.tomo.ui.Page
import kotlin.math.abs
import kotlin.math.pow
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest

/** Names of his own, copies of tracks and sounds, and sounds that he moves up or down. */
@OptIn(ExperimentalCoroutinesApi::class)
class CopiesTest {
    private class All(val scope: TestScope, val store: InMemorySessionStore = InMemorySessionStore(), exporter: WavExporter = NoExporter, firmware: FirmwareId? = null) {
        val rig = Rig(scope.backgroundScope, UnconfinedTestDispatcher(scope.testScheduler), store, exporter = exporter, firmware = firmware)
        val model = rig.model
        val groove = model.groove
        val sound = model.sound
        val ui get() = groove.state.value
        val sounds get() = sound.state.value.sounds
        fun later() = scope.testScheduler.advanceTimeBy(5_000)
        fun notes(part: GroovePart) = ui.of(part).timing.notes.map { it.beat to it.note.place }
        suspend fun saved(name: String): com.emilioeh.tomo.contracts.LoadedSession {
            model.jams.save(name); later()
            return store.load(store.sessions.first().first { it.name == name }.id).getOrThrow()
        }
    }

    private fun test(firmware: FirmwareId? = null, body: suspend All.() -> Unit) = runTest(UnconfinedTestDispatcher()) { All(this, firmware = firmware).body() }
    private val copy = GroovePart.SIXTH

    /** A bass with notes under A and C, and something of its own in everything a track has. */
    private fun All.bass() {
        groove.openSteps(GroovePart.BASS)
        groove.tapSquare(0, 0.0, .25)
        groove.chooseLetter(2)
        groove.erase()
        groove.tapSquare(3, 1.0, .25)
        groove.chooseLetter(0)
        groove.close()
        groove.setSound(PartSound.of(GroovePart.BASS).last(), GroovePart.BASS)
        groove.setOctave(-1, GroovePart.BASS)
        groove.setSteps(StepSize.entries.last())
        model.setPartVolume(GroovePart.BASS, .35f)
        sound.setTrackFx(1, FxKnob.ECHO, .6f)
        sound.setTrackFx(1, FxKnob.SPACE, .2f)
    }

    // ---- tracks

    @Test
    fun a_copied_track_has_everything_and_goes_its_own_way() = test {
        bass()
        model.copyTrack(GroovePart.BASS)
        rig.run(.1)
        assertEquals(copy, groove.part, "he goes on in the copy")
        assertEquals("Bass 2", ui.name(copy))
        val (old, new) = ui.of(GroovePart.BASS) to ui.of(copy)
        assertEquals(listOf(old.sound, old.octave, old.steps, old.swing), listOf(new.sound, new.octave, new.steps, new.swing))
        assertEquals(notes(GroovePart.BASS), notes(copy))
        assertEquals(.35f, rig.tape.loops[5].volume)
        assertEquals(.6f, sound.state.value.trackFx(5, FxKnob.ECHO))
        assertEquals(.2f, sound.state.value.trackFx(5, FxKnob.SPACE))
        val message = assertNotNull(model.ui.value.message)
        assertTrue("Bass 2 is a copy of Bass" in message.toString(), "$message")

        groove.chooseLetter(2)
        assertEquals(notes(GroovePart.BASS), notes(copy), "under every letter")
        assertEquals(1.0, notes(copy).single().first)
        groove.openSteps(copy)
        groove.tapSquare(1, 2.0, .25)
        assertEquals(1, notes(GroovePart.BASS).size)
        assertEquals(2, notes(copy).size)
        groove.undo()
        assertEquals(1, notes(copy).size)
        groove.openSteps(GroovePart.BASS)
        groove.erase()
        assertEquals(1, notes(copy).size)
        sound.setTrackFx(5, FxKnob.ECHO, 0f)
        assertEquals(.6f, sound.state.value.trackFx(1, FxKnob.ECHO))
    }

    @Test
    fun it_plays_with_the_others_and_stays_muted_if_it_was() = test {
        bass()
        model.setPartVolume(GroovePart.BASS, .8f)
        groove.playOrPause()
        rig.run(.4)
        groove.setMuted(GroovePart.BASS, true)
        model.copyTrack(GroovePart.BASS)
        rig.run(4.0)
        assertTrue(rig.tape.loops[5].muted)
        fun peak(): Float { var most = 0f; repeat(40) { rig.run(.05); most = maxOf(most, rig.phone.heard.maxOf { abs(it) }) }; return most }
        assertTrue(peak() < .001f)
        groove.setMuted(copy, false)
        rig.run(.5)
        assertTrue(peak() > .02f, "the copy sounds on its own")
    }

    @Test
    fun its_recording_goes_along() = test {
        rig.recordLoop(2)
        groove.choose(GroovePart.RHYTHM)
        model.copyTrack()
        later()
        rig.run(.3)
        assertEquals("Rhythm 2", ui.name(copy))
        assertEquals(rig.tape.loops[2].bars, rig.tape.loops[5].bars)
        assertEquals(LoopState.PLAYING, rig.tape.loops[5].state)
        assertEquals(model.tape.state.value.heard[2], model.tape.state.value.heard[5])
        rig.phone.post(ClearTrack(2))
        rig.run(.3)
        assertEquals(LoopState.EMPTY, rig.tape.loops[2].state)
        assertEquals(LoopState.PLAYING, rig.tape.loops[5].state)
        val jam = saved("Two")
        assertEquals(listOf(5), jam.doc.tracks.map { it.index })
    }

    @Test
    fun what_still_records_and_a_full_jam_say_why_not() = test {
        model.setMetronome(true)
        model.tape.tap(2)
        repeat(100) { if (rig.tape.loops[2].state != LoopState.RECORDING) rig.run(.05) }
        assertEquals(LoopState.RECORDING, rig.tape.loops[2].state)
        model.copyTrack(GroovePart.RHYTHM)
        assertEquals(5, ui.tracks.size)
        assertTrue("still recording" in model.ui.value.message.toString())
        rig.chord()
        model.tape.tap(2)
        repeat(100) { if (rig.tape.loops[2].state == LoopState.RECORDING) rig.run(.05) }
        rig.run(.5)
        repeat(3) { model.copyTrack(GroovePart.DRUMS); later(); rig.run(.1) }
        assertEquals(listOf("Drums 2", "Drums 3", "Drums 4"), ui.tracks.drop(5).map(ui::name))
        val part = groove.part
        model.copyTrack(GroovePart.DRUMS)
        assertEquals(8, ui.tracks.size)
        assertEquals(part, groove.part)
        assertTrue("All eight places are taken" in model.ui.value.message.toString())
    }

    @Test
    fun the_phone_plays_the_copy_of_a_track_that_the_fm1_plays() = test(FirmwareId.MELODEE) {
        bass()
        groove.setPlayer(GroovePart.BASS, PartPlayer.FM1)
        assertEquals(PartPlayer.FM1, ui.of(GroovePart.BASS).player)
        model.copyTrack(GroovePart.BASS)
        assertEquals(PartPlayer.PHONE, ui.of(copy).player)
        assertEquals(PartPlayer.FM1, ui.of(GroovePart.BASS).player)
        assertTrue("only four tracks" in model.ui.value.message.toString())
    }

    @Test
    fun a_slider_that_moves_on_one_moves_on_the_other() = test {
        bass()
        val id = FxKnob.WARMTH.idOn(1)
        sound.moves.load(listOf(MoveDoc(id, 1, List(8) { it / 10f })))
        model.copyTrack(GroovePart.BASS)
        val moves = sound.moves.state.value.moves
        assertEquals(moves.getValue(id).values.toList(), moves.getValue(FxKnob.WARMTH.idOn(5)).values.toList())
        model.removeTrack(copy)
        assertEquals(setOf(id), sound.moves.state.value.moves.keys)
    }

    @Test
    fun his_name_is_everywhere_and_nothing_brings_the_usual_one_back() = test {
        groove.rename(GroovePart.LEAD, "  Whale \n song ")
        assertEquals("Whale song", ui.name(GroovePart.LEAD))
        assertEquals("Lead", ui.usualName(GroovePart.LEAD))
        assertEquals("Whale song", saved("Named").doc.groove!!.parts.first { it.part == GroovePart.LEAD }.name)
        model.copyTrack(GroovePart.LEAD)
        assertEquals("Whale song 2", ui.name(copy))
        model.removeTrack(copy)
        model.addTrack(GroovePart.LEAD)
        assertEquals("Lead 2", ui.name(copy), "a new track has no old name")
        model.removeTrack(copy)

        model.jams.startNew()
        assertEquals("Lead", ui.name(GroovePart.LEAD))
        val kept = store.sessions.first().first { it.name == "Named" }
        model.jams.open(kept.id)
        later()
        assertEquals("Whale song", ui.name(GroovePart.LEAD))
        groove.rename(GroovePart.LEAD, " ")
        assertEquals("Lead", ui.name(GroovePart.LEAD))
        groove.rename(GroovePart.LEAD, "Lead")
        assertNull(ui.of(GroovePart.LEAD).name, "the usual name is no name of his own")
        assertNull(groove.describe())
    }

    // ---- sounds

    private fun edits(all: All, slot: Int = 0) = all.sounds[slot]!!.edits

    @Test
    fun a_copied_sound_lands_on_the_next_empty_pad_with_everything_done_to_it() = test {
        rig.recordSound()
        sound.rename("Bell")
        rig.open(recording(1), "Beat")
        sound.choose(0)
        sound.trim(.2f, .8f)
        sound.setBackwards(true)
        sound.setMode(SampleMode.GATE)
        sound.setLouder(true)
        sound.setPitch(-300)
        sound.copySound()
        later()
        assertEquals(2, sound.state.value.chosen)
        assertEquals(listOf("Bell", "Beat", "Bell 2"), sounds.mapNotNull { it?.name })
        assertEquals(edits(this, 0), edits(this, 2))
        assertSame(edits(this, 0).sound, edits(this, 2).sound)
        sound.setPitch(500)
        sound.trim(.3f, .5f)
        assertEquals(-300, edits(this, 0).pitchCents)
        assertTrue(edits(this, 0).start != edits(this, 2).start)
        val jam = saved("Bells")
        assertEquals(listOf("sound-1", "sound-2", "sound-1"), jam.doc.samples.map { it.pcm })
        assertEquals(2, jam.pcm.keys.count { it.startsWith("sound-") }, "their recording is kept once")
        repeat(13) { sound.copySound() }
        assertTrue(sounds.all { it != null })
        sound.copySound()
        assertTrue("pads are full" in sound.state.value.message!!)
    }

    @Test
    fun higher_is_shorter_and_its_keys_stay_in_tune() = test {
        rig.recordSound() // an A, three half steps under the keys' C
        val seconds = edits(this).heardSeconds
        assertEquals(300, edits(this).tuneCents)
        sound.setPitch(200)
        assertEquals(100, edits(this).tuneCents, "it is a B now, and the C key still plays a C")
        assertEquals(seconds / 2f.pow(2 / 12f), edits(this).heardSeconds, .01f)
        rig.run(.1)
        assertTrue(rig.phone.heard.maxOf { abs(it) } > .02f, "he hears it at once")
        sound.setInTune(false)
        assertEquals(0 to 200, edits(this).run { tuneCents to pitchCents })
        sound.setPitch(9_999)
        assertEquals(2_400, edits(this).pitchCents)
        sound.setPitch(0)
        assertEquals(seconds, edits(this).heardSeconds, .001f)
    }

    @Test
    fun kept_length_pitch_and_cuts_come_back_with_the_jam() = test {
        rig.recordSound()
        val seconds = edits(this).heardSeconds
        sound.setPitch(-500)
        sound.setKeepsLength(true)
        later()
        assertTrue(!edits(this).waitsForLength)
        assertEquals(seconds, edits(this).heardSeconds, .001f)
        sound.trim(.1f, .6f)
        later()
        val before = edits(this)
        assertTrue(!before.waitsForLength, "made anew for the new ends")
        val doc = saved("Low").doc.samples.single()
        assertEquals(-500 to true, doc.pitchCents to doc.keepsLength)
        model.jams.startNew()
        sound.erase()
        model.jams.open(store.sessions.first().first { it.name == "Low" }.id)
        later()
        val after = edits(this)
        assertEquals(listOf(before.start, before.end, before.pitchCents, before.tuneCents), listOf(after.start, after.end, after.pitchCents, after.tuneCents))
        assertTrue(after.keepsLength && !after.waitsForLength)
        assertEquals(before.heardSeconds, after.heardSeconds, .001f)
    }

    @Test
    fun a_song_opens_before_long_sounds_are_made_and_copies_share_one() = test {
        rig.recordSound()
        sound.setPitch(400)
        sound.setKeepsLength(true)
        later()
        repeat(3) { sound.copySound() }
        saved("Four")
        model.jams.startNew()
        repeat(4) { sound.choose(it); sound.erase() }
        model.jams.open(store.sessions.first().first { it.name == "Four" }.id)
        later()
        val all = sounds.filterNotNull().map { it.edits }
        assertEquals(4, all.size)
        assertTrue(all.none { it.waitsForLength })
        assertEquals(1, all.map { it.inLength }.distinct().size)
    }

    @Test
    fun split_cuts_a_moved_sound_where_he_hears_it_and_the_pieces_stay_moved() = test {
        for (keeps in listOf(false, true)) {
            rig.open(recording(3), "Beat $keeps")
            val slot = sound.state.value.chosen
            sound.setPitch(700)
            sound.setKeepsLength(keeps)
            later()
            sound.startSplit()
            val cuts = sound.state.value.split!!.cuts
            assertEquals(2, cuts.size)
            cuts.zip(listOf(28_800, 57_600)).forEach { (cut, begins) -> assertTrue(begins - cut in -100..1_000, "$cut") }
            sound.moveCut(0, cuts[0] - 2_000)
            sound.hearPiece(1)
            later()
            rig.run(.1)
            assertTrue(rig.phone.heard.maxOf { abs(it) } > .02f)
            sound.sendPieces()
            later()
            val pieces = (1..3).map { edits(this, slot + it) }
            assertEquals(cuts[0] - 2_000f, pieces[1].start.toFloat(), 240f, "the cut stays where he moved it")
            for (piece in pieces) {
                assertEquals(700 to keeps, piece.pitchCents to piece.keepsLength)
                assertTrue(!piece.waitsForLength)
                val frames = (piece.end - piece.start) / 48_000f
                assertEquals(if (keeps) frames else frames / 2f.pow(7 / 12f), piece.heardSeconds, .001f)
            }
        }
    }

    @Test
    fun notes_he_played_with_it_and_mixes_go_along() = runTest(UnconfinedTestDispatcher()) {
        var made = FloatArray(0)
        val shelf = object : WavExporter {
            override suspend fun export(title: String, mix: PcmSource): Result<ExportedWav> {
                val out = java.nio.ShortBuffer.allocate(mix.frames * 2)
                var at = 0
                while (at < mix.frames) at += mix.read(at, out, minOf(5_000, mix.frames - at)).also { check(it > 0) }
                made = FloatArray(mix.frames) { out.get(it * 2) / 32_767f }
                return Result.success(ExportedWav("content://mix", "$title.wav"))
            }
        }
        All(this, exporter = shelf).run {
            model.setBpm(120)
            rig.recordSound() // an A of 220 Hz, a second long
            model.openPage(Page.SAMPLE)
            sound.setInTune(false)
            groove.openSteps(GroovePart.SAMPLES)
            groove.tapSquare(0, 0.0, 1.0)
            groove.close()
            rig.run(1.5)
            fun strength(s: FloatArray, hz: Double): Double {
                var re = 0.0; var im = 0.0
                for (i in 4_800 until 19_200) { val a = 2 * Math.PI * hz * i / 48_000; re += s[i] * Math.cos(a); im += s[i] * Math.sin(a) }
                return Math.hypot(re, im)
            }
            val a = assertNotNull(sounds[0]!!.note).let { 440 * 2.0.pow((it - 69) / 12) }
            val up = a * 2.0.pow(5 / 12.0)
            fun mixed(): FloatArray { model.jams.mix(1); later(); return made }
            mixed().let { assertTrue(strength(it, a) > 5 * strength(it, up), "as recorded") }
            sound.setPitch(500)
            later(); rig.run(1.5)
            mixed().let { assertTrue(strength(it, up) > 5 * strength(it, a), "five half steps up") }
        }
    }
}
