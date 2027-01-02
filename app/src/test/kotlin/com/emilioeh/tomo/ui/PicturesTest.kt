package com.emilioeh.tomo.ui

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.emilioeh.tomo.Sheet
import com.emilioeh.tomo.TrackTab
import com.emilioeh.tomo.audio.fx.FxKnob
import com.emilioeh.tomo.audio.fx.FxPreset
import com.emilioeh.tomo.contracts.DrumVoice
import com.emilioeh.tomo.contracts.FirmwareId
import com.emilioeh.tomo.contracts.Fm1Readout
import com.emilioeh.tomo.contracts.GroovePart
import com.emilioeh.tomo.contracts.MoveDoc
import com.emilioeh.tomo.contracts.OutputRoute
import com.emilioeh.tomo.fxsample.SoundFrom
import com.emilioeh.tomo.open
import com.emilioeh.tomo.play.CHORD_PADS
import com.emilioeh.tomo.play.Flavor
import com.emilioeh.tomo.recording
import kotlin.test.Test
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Every page as it really looks, to lay beside the approved pictures in docs/design. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = OPEN_SCREEN)
class PicturesTest {
    @get:Rule
    val compose = createComposeRule()

    /** A jam in full swing: chords play, the drums are muted, something records, and one loop is still free. */
    private fun jam(size: androidx.compose.ui.unit.DpSize, firmware: FirmwareId?, page: Page, scale: Float = 1f): OnScreen {
        val tomo = OnScreen(compose, size, firmware)
        val rig = tomo.rig
        for (name in listOf("Hello", "Dog", "Spoon", "Bell", "Laugh", "Rain")) {
            rig.model.sound.choose(rig.model.sound.state.value.sounds.indexOfFirst { it == null })
            rig.model.sound.record(SoundFrom.MIC)
            rig.audio.hear(1.8) { i -> kotlin.math.sin(i * .05) * .5 * kotlin.math.sin(i * Math.PI / 86_400).coerceAtLeast(0.0) * (.4 + .6 * kotlin.math.abs(kotlin.math.sin(i * .0007))) }
            rig.model.look()
            rig.model.sound.keep()
            rig.model.sound.rename(name)
        }
        rig.model.sound.choose(1)
        rig.model.sound.setVibe(FxPreset.WARM_CASSETTE)
        rig.recordLoop(0)
        rig.recordLoop(2) { rig.model.play.drumDown(9, com.emilioeh.tomo.contracts.DrumVoice.KICK); rig.model.play.drumUp(9) }
        rig.model.tape.tap(2)
        rig.model.tape.tap(1)
        rig.run(rig.barSeconds * 1.6)
        if (firmware != null) rig.link.show(Fm1Readout(chord = "C", lastOut = "C4 E4 G4"))
        rig.model.openPage(page)
        tomo.beatRuns()
        tomo.show(fontScale = scale)
        tomo.settle()
        return tomo
    }

    private fun both(name: String, firmware: FirmwareId?, page: Page, then: OnScreen.() -> Unit = {}) {
        val tomo = jam(OPEN, firmware, page)
        tomo.then()
        tomo.settle()
        tomo.picture("$name-open")
        tomo.size = COVER
        tomo.settle()
        tomo.picture("$name-cover")
        tomo.size = SIDEWAYS
        tomo.settle()
        tomo.picture("$name-sideways")
    }

    @Test fun play() = both("play-fomni", FirmwareId.FOMNI, Page.PLAY) { model.play.chordDown(1, CHORD_PADS[1]) }
    @Test fun play_melodee() = both("play-melodee", FirmwareId.MELODEE, Page.PLAY) { model.play.padDown(1, 1) }
    @Test fun play_alone() = both("play-alone", null, Page.PLAY) { model.play.chordDown(1, CHORD_PADS[1]) }
    @Test fun recordings() = both("groove-recordings", FirmwareId.FOMNI, Page.PLAY) { model.openPage(Page.ARRANGE) }

    /** The jam of the approved Groove pictures. */
    private fun groove(): OnScreen {
        val tomo = OnScreen(compose, OPEN)
        val groove = tomo.model.groove
        tomo.openArrange()
        groove.openSteps(GroovePart.DRUMS)
        for (beat in listOf(0.0, 1.5, 2.0, 3.25)) groove.tapSquare(0, beat, .25)
        for (beat in listOf(1.0, 3.0)) groove.tapSquare(1, beat, .25)
        for (beat in 0 until 8) groove.tapSquare(2, beat * .5, .25)
        groove.tapSquare(3, 3.0, .25)
        groove.openSteps(GroovePart.RHYTHM)
        groove.addBars()
        listOf(1 to 0.0, 5 to 2.0, 0 to 4.0, 2 to 6.0).forEach { (chord, beat) -> groove.tapSquare(chord, beat, .25) }
        groove.openSteps(GroovePart.BASS)
        listOf(0 to 0.0, 0 to .75, 5 to 2.0).forEach { (note, beat) -> groove.tapSquare(note, beat, .25) }
        groove.drawNote(2, 1.0, .75)
        groove.drawNote(4, 2.75, 1.0)
        groove.close()
        groove.playOrPause()
        tomo.rig.run(1.4)
        tomo.beatRuns()
        tomo.show()
        return tomo
    }

    private fun OnScreen.everywhere(name: String) {
        for ((where, window) in listOf("open" to OPEN, "cover" to COVER, "sideways" to SIDEWAYS)) {
            size = window
            settle()
            picture("$name-$where")
        }
    }

    @Test
    fun shaping_and_distortion() {
        val tomo = groove()
        val (model, groove) = tomo.model to tomo.model.groove
        model.openTrack(GroovePart.BASS)
        tomo.everywhere("track-mix")
        model.showTrackTab(TrackTab.INSTRUMENT)
        tomo.everywhere("shape-sound")
        model.showTrackTab(TrackTab.SOUND)
        tomo.everywhere("shape-as-made")
        for ((knob, value) in listOf("bright" to .8f, "length" to .2f, "thick" to .6f)) groove.shape(GroovePart.BASS, knob, value)
        model.sound.setTrackFx(1, FxKnob.DIRT, .5f)
        tomo.everywhere("shape-shaped")
        model.open(Sheet.KEEP_SOUND)
        tomo.everywhere("shape-keep")
        model.closeSheet()
        model.own.keep(GroovePart.BASS, "Angry whale")
        tomo.everywhere("shape-kept")
        model.showTrackTab(TrackTab.INSTRUMENT)
        tomo.everywhere("shape-kept-sound")
        model.setPartSound(com.emilioeh.tomo.audio.groove.PartSound.WARM_BASS, GroovePart.BASS)
        tomo.everywhere("shape-other-sound")
        model.setPartSound(model.own.state.value.kept.single(), GroovePart.BASS)
        groove.shape(GroovePart.BASS, "bright", .1f)
        model.showTrackTab(TrackTab.SOUND)
        tomo.everywhere("shape-changed")
        model.open(Sheet.KEEP_SOUND)
        tomo.everywhere("shape-keep-again")
        model.closeSheet()
        model.showTrackTab(TrackTab.EFFECTS)
        tomo.everywhere("shape-effects")
        model.setPartSound(com.emilioeh.tomo.audio.groove.PartSound.TRAP_KIT, GroovePart.DRUMS)
        model.openTrack(GroovePart.DRUMS, TrackTab.SOUND)
        groove.shape(GroovePart.DRUMS, "pitch", .2f)
        tomo.everywhere("shape-drums")
        model.showMixer(true)
        tomo.everywhere("shape-mixer")
    }

    @Test
    fun a_kit_of_his() {
        val tomo = groove()
        val (model, groove) = tomo.model to tomo.model.groove
        fun plays(kit: com.emilioeh.tomo.audio.groove.PartSound, drum: DrumVoice) = model.kit.pick(com.emilioeh.tomo.groove.DrumOf(kit, drum))
        repeat(2) { tomo.rig.recordSound() }
        model.setPartSound(com.emilioeh.tomo.audio.groove.PartSound.JAZZ_KIT, GroovePart.DRUMS)
        model.openTrack(GroovePart.DRUMS, TrackTab.SOUND)
        tomo.everywhere("kit-before")
        model.kit.open(GroovePart.DRUMS)
        tomo.everywhere("kit-new")
        plays(com.emilioeh.tomo.audio.groove.PartSound.TRAP_KIT, DrumVoice.KICK)
        model.kit.choose(DrumVoice.CLOSED_HAT)
        plays(com.emilioeh.tomo.audio.groove.PartSound.HOUSE_KIT, DrumVoice.CLOSED_HAT)
        model.kit.choose(DrumVoice.CLAP)
        model.kit.pick(0)
        model.kit.setLoudness(DrumVoice.CLAP, .6f)
        tomo.everywhere("kit-his")
        model.open(Sheet.KEEP_SOUND)
        tomo.everywhere("kit-keep")
        model.closeSheet()
        model.own.keep(GroovePart.DRUMS, "Thump")
        tomo.everywhere("kit-kept")
        model.kit.close()
        tomo.everywhere("kit-in-the-row")
        model.showTrackTab(TrackTab.SOUND)
        tomo.everywhere("kit-shape")
    }

    /** One recording cut into pieces, and the pads after that. */
    @Test
    fun names_copies_and_pitch() {
        val tomo = groove()
        val (model, groove) = tomo.model to tomo.model.groove
        groove.rename(GroovePart.BASS, "Whale song")
        model.copyTrack(GroovePart.BASS)
        tomo.everywhere("track-copied")
        model.openAdd()
        tomo.everywhere("track-add")
        model.copyTrack(GroovePart.DRUMS)
        groove.rename(groove.part, "WWWWWWWWWWWWWWWWWW")
        model.copyTrack(GroovePart.DRUMS)
        tomo.everywhere("track-long-name")
        model.open(Sheet.RENAME_TRACK)
        tomo.everywhere("track-rename")
        model.closeSheet()
        model.closeOver()
        tomo.everywhere("tracks-with-names")
        repeat(2) { tomo.rig.recordSound() }
        model.openPage(Page.SAMPLE)
        model.sound.choose(0)
        tomo.everywhere("sound-chosen")
        model.sound.setPitching(true)
        model.sound.setPitch(-300)
        tomo.everywhere("sound-pitch")
        model.sound.setKeys(true)
        tomo.everywhere("sound-pitch-keys")
    }

    @Test
    fun split() {
        val tomo = OnScreen(compose, OPEN)
        tomo.rig.open(recording(5), "Mic 1")
        tomo.model.openPage(Page.SAMPLE)
        tomo.beatRuns()
        tomo.show()
        tomo.settle()
        compose.onNodeWithContentDescription("Split it over several pads").performClick()
        tomo.settle()
        compose.onNodeWithContentDescription("Piece C", substring = true).performClick()
        tomo.settle()
        tomo.everywhere("split")
        for (size in listOf(COVER, SIDEWAYS, OPEN)) { tomo.size = size; tomo.settle(); tomo.everyButtonIsFine(); tomo.noWordIsCut("split $size") }
        tomo.model.sound.startTapping()
        tomo.settle()
        tomo.everywhere("split-tap")
        for (size in listOf(COVER, SIDEWAYS, OPEN)) { tomo.size = size; tomo.settle(); tomo.everyButtonIsFine(); tomo.noWordIsCut("tap $size") }
        tomo.model.sound.cutBy(8)
        tomo.model.sound.sendPieces()
        tomo.settle()
        tomo.everywhere("split-sent")
        for (size in listOf(COVER, SIDEWAYS, OPEN)) { tomo.size = size; tomo.settle(); tomo.everyButtonIsFine(); tomo.noWordIsCut("sent $size") }
    }

    @Test
    fun sound_tabs() {
        val tomo = jam(COVER, FirmwareId.MELODEE, Page.SAMPLE)
        tomo.model.showMixer(true)
        tomo.settle()
        tomo.picture("mixer-loudness-cover")
        compose.onNodeWithText("Effects").performClick()
        tomo.everywhere("mixer-effects")
        tomo.model.lock()
        tomo.everywhere("kid")
    }

    @Test
    fun groove_and_steps() {
        val tomo = groove()
        tomo.everywhere("groove")
        for (part in listOf(GroovePart.DRUMS, GroovePart.BASS, GroovePart.RHYTHM)) {
            tomo.model.groove.openSteps(part)
            tomo.everywhere("steps-${part.name.lowercase()}")
        }
        tomo.model.groove.pick(tomo.model.groove.state.value.of(GroovePart.RHYTHM).timing.notes[0].at)
        tomo.everywhere("steps-held")
        tomo.model.groove.openSteps(GroovePart.BASS)
        tomo.model.groove.setThrees(3, true)
        tomo.model.groove.pickBeat(3)
        tomo.everywhere("steps-threes")
        tomo.model.groove.close()
        for (part in GroovePart.entries.take(5)) {
            tomo.model.groove.choose(part)
            tomo.openPlay()
            tomo.everywhere("play-${part.name.lowercase()}")
            tomo.model.openTrack(part)
            tomo.everywhere("options-${part.name.lowercase()}")
        }
        tomo.openPlay()
        tomo.model.groove.choose(GroovePart.LEAD)
        tomo.model.groove.setAllNotes(true)
        tomo.everywhere("play-lead-notes")
        tomo.model.showMixer(true)
        tomo.model.setOnly(1)
        tomo.rig.run(.1)
        tomo.everywhere("mixer")
    }

    @Test
    fun chords_to_follow() {
        val tomo = groove()
        val groove = tomo.model.groove
        tomo.model.openSong()
        tomo.everywhere("song")
        tomo.model.openSong(com.emilioeh.tomo.SongPart.CHORDS)
        tomo.everywhere("chords-none")
        groove.setProgression(listOf(1, 2, 5, 0))
        tomo.everywhere("chords")
        tomo.model.open(com.emilioeh.tomo.Sheet.SETUP)
        tomo.everywhere("chords-setup")
        tomo.model.closeSheet()
        tomo.openPlay()
        for (part in listOf(GroovePart.RHYTHM, GroovePart.BASS)) {
            groove.choose(part)
            tomo.everywhere("chords-$part")
        }
        groove.choose(GroovePart.LEAD)
        groove.setAllNotes(true)
        tomo.everywhere("chords-LEAD-notes")
    }

    /** Chords that leave the key: six to eight of them, with longer names. */
    @Test
    fun jazz_chords_to_follow() {
        val tomo = groove()
        val groove = tomo.model.groove
        groove.setFeeling(com.emilioeh.tomo.play.feelingsOf(com.emilioeh.tomo.play.Scale.MAJOR).single { it.name == "Paper kite" }.steps)
        tomo.model.openSong(com.emilioeh.tomo.SongPart.CHORDS)
        tomo.everywhere("jazz")
        tomo.model.closeSheet()
        tomo.openPlay()
        groove.choose(GroovePart.RHYTHM)
        tomo.everywhere("jazz-RHYTHM")
        groove.openSteps(GroovePart.RHYTHM)
        tomo.everywhere("jazz-steps")
        for (size in listOf(COVER, SIDEWAYS, OPEN)) { tomo.size = size; tomo.settle(); tomo.noWordIsCut("steps $size") }
    }

    /** All eight, with notes in those he added. */
    @Test
    fun eight_tracks() {
        val tomo = groove()
        val groove = tomo.model.groove
        tomo.rig.open(recording(5), "Mic 1")
        tomo.model.sound.startSplit()
        tomo.model.sound.cutBy(8)
        tomo.model.sound.sendPieces()
        tomo.model.openAdd()
        tomo.everywhere("add")
        tomo.model.addTrack(GroovePart.BASS)
        tomo.model.addTrack(GroovePart.LEAD)
        tomo.model.addTrack(GroovePart.BASS)
        for ((part, notes) in listOf(GroovePart.SIXTH to listOf(4, 2, 0), GroovePart.SEVENTH to listOf(1, 5, 7), GroovePart.SAMPLES to listOf(0, 3, 1))) {
            groove.openSteps(part)
            notes.forEachIndexed { i, lane -> groove.tapSquare(lane, i * 1.25, .25) }
        }
        tomo.everywhere("steps-samples")
        groove.close()
        tomo.everywhere("groove-eight")
        tomo.openPlay()
        tomo.everywhere("play-samples-full")
        groove.setAllNotes(true)
        tomo.everywhere("play-samples-tune")
        groove.choose(GroovePart.SIXTH)
        tomo.everywhere("play-bass-2")
        tomo.model.openTrack(GroovePart.SIXTH)
        tomo.everywhere("options-bass-2")
        tomo.model.showMixer(true)
        tomo.everywhere("mixer-eight")
        tomo.model.closeOver()
        tomo.model.open(com.emilioeh.tomo.Sheet.SETUP)
        tomo.everywhere("setup")
    }

    @Test
    fun groove_with_the_fm1() {
        val tomo = groove()
        tomo.link.plugIn(com.emilioeh.tomo.profiles.Profiles.of(FirmwareId.MELODEE))
        val groove = tomo.model.groove
        groove.setPlayer(GroovePart.BASS, com.emilioeh.tomo.contracts.PartPlayer.FM1)
        tomo.everywhere("groove-fm1")
        groove.openSteps(GroovePart.BASS)
        tomo.everywhere("steps-fm1")
        groove.close()
        tomo.openPlay()
        tomo.everywhere("play-fm1")
        tomo.model.openTrack(GroovePart.BASS)
        tomo.everywhere("options-fm1")
        tomo.model.openPage(Page.FM1)
        tomo.everywhere("fm1-bass")
    }

    @Test
    fun groove_live() {
        val tomo = groove()
        val rig = tomo.rig
        val groove = tomo.model.groove
        val beat = 60.0 / 96
        tomo.openPlay()
        groove.choose(GroovePart.LEAD)
        tomo.everywhere("live-before")
        groove.record(rig.phone.nanos)
        listOf(0 to 1.02, 2 to .47, 4 to .55, 5 to 1.03, 4 to .49, 2 to .5, 1 to 1.0).forEachIndexed { i, (pad, beats) ->
            groove.padDown(i.toLong(), pad, rig.phone.nanos)
            rig.run(beat * beats * .8)
            groove.padUp(i.toLong(), rig.phone.nanos)
            rig.run(beat * beats * .2)
        }
        groove.padDown(99, 4, rig.phone.nanos)
        tomo.everywhere("live-recording")
        groove.padUp(99, rig.phone.nanos)
        groove.record(rig.phone.nanos)
        rig.run(.2)
        tomo.everywhere("live-after")
        tomo.openArrange()
        groove.openSteps()
        tomo.everywhere("steps-by-hand")
    }

    @Test
    fun groove_empty() {
        val tomo = OnScreen(compose, OPEN).show()
        tomo.openArrange()
        tomo.everywhere("groove-empty")
        tomo.openPlay()
        tomo.everywhere("play-empty")
    }

    @Test fun sound() = both("sound-fomni", FirmwareId.FOMNI, Page.SAMPLE) { model.tape.choose(2) }
    @Test fun sound_alone() = both("sound-alone", null, Page.SAMPLE) { model.sound.setKeys(true) }
    @Test fun fm1_fomni() = both("fm1-fomni", FirmwareId.FOMNI, Page.FM1)
    @Test fun fm1_melodee() = both("fm1-melodee", FirmwareId.MELODEE, Page.FM1) { model.sound.turn("cutoff", .7f) }

    @Test
    fun fm1_without_one() {
        val tomo = OnScreen(compose, OPEN).show(lessMotion = true)
        tomo.model.openPage(Page.FM1)
        for ((name, size) in listOf("open" to OPEN, "cover" to COVER, "sideways" to SIDEWAYS)) {
            tomo.size = size
            tomo.settle()
            tomo.picture("fm1-none-$name")
        }
    }

    @Test
    fun first_take() {
        val tomo = OnScreen(compose, OPEN).show()
        tomo.beatRuns()
        tomo.model.groove.record(tomo.phone.nanos)
        tomo.everywhere("first-waits")
        tomo.openArrange()
        tomo.everywhere("first-waits-groove")
        tomo.model.groove.undo()
        tomo.model.groove.setKeepsSound(true)
        tomo.model.groove.record(tomo.phone.nanos)
        tomo.run(.2)
        tomo.everywhere("first-sound-waits")
    }

    @Test
    fun recording() {
        val tomo = OnScreen(compose, OPEN).show()
        tomo.model.sound.record(SoundFrom.MIC)
        tomo.everywhere("waiting")
        tomo.rig.audio.hear(4.0) { i -> kotlin.math.sin(i * .05) * (.1 + .4 * kotlin.math.abs(kotlin.math.sin(i * .0002))) }
        tomo.model.look()
        tomo.settle()
        tomo.picture("recording-open")
        tomo.size = COVER
        tomo.settle()
        tomo.picture("recording-cover")
    }

    @Test
    fun sheets() {
        val tomo = jam(COVER, FirmwareId.MELODEE, Page.PLAY)
        tomo.rig.audio.plug(OutputRoute.OTHER, OutputRoute.BLUETOOTH, OutputRoute.FM1_RETURN)
        tomo.model.jams.save("Kitchen jam")
        for (sheet in Sheet.entries) {
            tomo.model.open(sheet)
            tomo.settle()
            tomo.picture("sheet-${sheet.name.lowercase()}")
        }
        tomo.model.setBpm(120)
        tomo.settle()
        tomo.picture("sheet-tempo-asks")
    }

    /** A flavor that stays on, tracks that go along with the chords, and sliders that move by themselves. */
    @Test
    fun playing_ideas() {
        val tomo = groove()
        tomo.model.groove.setProgression(listOf(1, 2, 5, 0))
        tomo.model.groove.setFollows(true)
        tomo.model.openSong(com.emilioeh.tomo.SongPart.CHORDS)
        tomo.everywhere("follow")
        tomo.model.closeSheet()
        tomo.openPlay()
        tomo.model.groove.choose(GroovePart.RHYTHM)
        val now = tomo.model.phone.nanos
        tomo.model.groove.flavorDown(Flavor.NINTH, now)
        tomo.model.groove.flavorUp(Flavor.NINTH, now)
        tomo.everywhere("flavor")
        tomo.model.sound.moves.load(listOf(MoveDoc("filter", 1, List(32) { .2f }), MoveDoc("level.1", 1, List(32) { .5f }), MoveDoc("track.1.delay", 1, List(32) { .7f })))
        tomo.model.openTrack(GroovePart.BASS)
        tomo.everywhere("moves-track")
        tomo.model.showMixer(true)
        tomo.everywhere("moves-mixer")
    }
}
