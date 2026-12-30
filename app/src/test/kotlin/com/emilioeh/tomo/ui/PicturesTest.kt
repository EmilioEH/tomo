package com.emilioeh.tomo.ui

import androidx.compose.ui.test.junit4.createComposeRule
import com.emilioeh.tomo.Sheet
import com.emilioeh.tomo.audio.fx.FxPreset
import com.emilioeh.tomo.contracts.FirmwareId
import com.emilioeh.tomo.contracts.Fm1Readout
import com.emilioeh.tomo.contracts.GroovePart
import com.emilioeh.tomo.contracts.OutputRoute
import com.emilioeh.tomo.fxsample.SoundFrom
import com.emilioeh.tomo.groove.PartPage
import com.emilioeh.tomo.play.CHORD_PADS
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
    @Test fun recordings() = both("groove-recordings", FirmwareId.FOMNI, Page.GROOVE)

    /** The jam of the approved Groove pictures. */
    private fun groove(): OnScreen {
        val tomo = OnScreen(compose, OPEN)
        val groove = tomo.model.groove
        tomo.model.openPage(Page.GROOVE)
        groove.open(GroovePart.DRUMS, PartPage.STEPS)
        for (beat in listOf(0.0, 1.5, 2.0, 3.25)) groove.tapSquare(0, beat, .25)
        for (beat in listOf(1.0, 3.0)) groove.tapSquare(1, beat, .25)
        for (beat in 0 until 8) groove.tapSquare(2, beat * .5, .25)
        groove.tapSquare(3, 3.0, .25)
        groove.open(GroovePart.RHYTHM, PartPage.STEPS)
        groove.addBars()
        listOf(1 to 0.0, 5 to 2.0, 0 to 4.0, 2 to 6.0).forEach { (chord, beat) -> groove.tapSquare(chord, beat, .25) }
        groove.open(GroovePart.BASS, PartPage.STEPS)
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
    fun groove_and_steps() {
        val tomo = groove()
        tomo.everywhere("groove")
        for (part in listOf(GroovePart.DRUMS, GroovePart.BASS, GroovePart.RHYTHM)) {
            tomo.model.groove.open(part, PartPage.STEPS)
            tomo.everywhere("steps-${part.name.lowercase()}")
        }
        tomo.model.groove.pick(tomo.model.groove.state.value.of(GroovePart.RHYTHM).timing.notes[0].at)
        tomo.everywhere("steps-held")
        tomo.model.groove.open(GroovePart.BASS, PartPage.STEPS)
        tomo.model.groove.setThrees(3, true)
        tomo.model.groove.pickBeat(3)
        tomo.everywhere("steps-threes")
        tomo.model.groove.turnTo(PartPage.SOUND)
        tomo.everywhere("part-sound")
        tomo.model.openPage(Page.PLAY)
        tomo.everywhere("groove-play")
    }

    @Test
    fun groove_with_the_fm1() {
        val tomo = groove()
        tomo.link.plugIn(com.emilioeh.tomo.profiles.Profiles.of(FirmwareId.MELODEE))
        val groove = tomo.model.groove
        groove.setPlayer(GroovePart.BASS, com.emilioeh.tomo.contracts.PartPlayer.FM1)
        tomo.everywhere("groove-fm1")
        groove.open(GroovePart.BASS, PartPage.STEPS)
        tomo.everywhere("steps-fm1")
        groove.turnTo(PartPage.LIVE)
        tomo.everywhere("live-fm1")
        groove.turnTo(PartPage.SOUND)
        tomo.everywhere("part-sound-fm1")
    }

    @Test
    fun groove_live() {
        val tomo = groove()
        val rig = tomo.rig
        val groove = tomo.model.groove
        val beat = 60.0 / 96
        groove.open(GroovePart.LEAD, PartPage.LIVE)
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
        groove.turnTo(PartPage.STEPS)
        tomo.everywhere("steps-by-hand")
        groove.open(GroovePart.RHYTHM, PartPage.LIVE)
        tomo.everywhere("live-rhythm")
        groove.open(GroovePart.DRUMS, PartPage.LIVE)
        tomo.everywhere("live-drums")
    }

    @Test
    fun groove_empty() {
        val tomo = OnScreen(compose, OPEN).show()
        tomo.model.openPage(Page.GROOVE)
        tomo.everywhere("groove-empty")
    }

    @Test fun sound() = both("sound-fomni", FirmwareId.FOMNI, Page.SOUND)
    @Test fun sound_alone() = both("sound-alone", null, Page.SOUND) { model.sound.setKeys(true) }
    @Test fun fm1_fomni() = both("fm1-fomni", FirmwareId.FOMNI, Page.FM1)
    @Test fun fm1_melodee() = both("fm1-melodee", FirmwareId.MELODEE, Page.FM1) { model.sound.turn("cutoff", .7f) }

    @Test
    fun fm1_without_one() {
        val tomo = OnScreen(compose, OPEN).show()
        tomo.model.openPage(Page.FM1)
        for ((name, size) in listOf("open" to OPEN, "cover" to COVER, "sideways" to SIDEWAYS)) {
            tomo.size = size
            tomo.settle()
            tomo.picture("fm1-none-$name")
        }
    }

    @Test
    fun recording() {
        val tomo = OnScreen(compose, OPEN).show()
        tomo.model.sound.record(SoundFrom.MIC)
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
        val tomo = jam(COVER, FirmwareId.MELODEE, Page.GROOVE)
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
}
