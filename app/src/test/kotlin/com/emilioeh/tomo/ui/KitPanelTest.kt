package com.emilioeh.tomo.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import com.emilioeh.tomo.audio.groove.PartSound
import com.emilioeh.tomo.audio.sampler.SampleEdits
import com.emilioeh.tomo.contracts.DrumVoice
import com.emilioeh.tomo.contracts.GroovePart
import com.emilioeh.tomo.fakes.InMemoryOwnSoundStore
import com.emilioeh.tomo.fxsample.MySound
import com.emilioeh.tomo.groove.DrumOf
import com.emilioeh.tomo.groove.KitModel
import com.emilioeh.tomo.groove.KitPlace
import com.emilioeh.tomo.groove.OwnKit
import com.emilioeh.tomo.recording
import com.emilioeh.tomo.ui.theme.LocalSizes
import com.emilioeh.tomo.ui.theme.Sizes
import com.emilioeh.tomo.ui.theme.Tomo
import com.emilioeh.tomo.ui.theme.TomoTheme
import com.github.takahirom.roborazzi.captureRoboImage
import kotlin.test.Test
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = OPEN_SCREEN)
class KitPanelTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun it_draws() {
        var on by mutableStateOf<OwnKit?>(null)
        val place = object : KitPlace {
            override fun kitOn(part: GroovePart) = on
            override fun baseOf(part: GroovePart) = PartSound.JAZZ_KIT
            override fun put(part: GroovePart, kit: OwnKit) { on = kit }
            override fun hear(part: GroovePart, drum: DrumVoice) = Unit
        }
        val sounds = listOf(MySound("Door", SampleEdits(recording(1))), MySound("Mic 1b", SampleEdits(recording(2))))
        val model = KitModel(place, InMemoryOwnSoundStore(), CoroutineScope(Dispatchers.Unconfined), Dispatchers.Unconfined, { _, then -> then() }, { sounds }, { 1 }, {})
        var closed by mutableStateOf(false)
        model.open(GroovePart.DRUMS)
        compose.setContent {
            TomoTheme(true) {
                CompositionLocalProvider(LocalSizes provides if (closed) Sizes.CLOSED else Sizes.OPEN) {
                    val ui by model.state.collectAsState()
                    Box(Modifier.requiredSize(if (closed) DpSize(467.dp, 520.dp) else DpSize(380.dp, 540.dp)).background(Tomo.Panel)) {
                        KitPanel(model, ui, on, PartSound.JAZZ_KIT, sounds, Tomo.Drums, {}, Modifier.fillMaxSize().padding(4.dp))
                    }
                }
            }
        }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("kit-new.png")
        model.pick(DrumOf(PartSound.TRAP_KIT, DrumVoice.KICK))
        model.choose(DrumVoice.CLAP)
        model.pick(0)
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("kit-open.png")
        closed = true
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("kit-cover.png")
    }
}
