package com.emilioeh.tomo.ui

import androidx.compose.ui.test.junit4.createComposeRule
import com.emilioeh.tomo.Sheet
import com.emilioeh.tomo.audio.fx.FxPreset
import com.emilioeh.tomo.contracts.FirmwareId
import com.emilioeh.tomo.contracts.Fm1Readout
import com.emilioeh.tomo.contracts.OutputRoute
import com.emilioeh.tomo.fxsample.SoundFrom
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
    @Test fun tape() = both("tape-fomni", FirmwareId.FOMNI, Page.TAPE)
    @Test fun tape_alone() = both("tape-alone", null, Page.TAPE)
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
        val tomo = jam(COVER, FirmwareId.MELODEE, Page.TAPE)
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
