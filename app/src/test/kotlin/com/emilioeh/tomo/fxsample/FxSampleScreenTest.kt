package com.emilioeh.tomo.fxsample

import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.emilioeh.tomo.AppPage
import com.emilioeh.tomo.CaptureHooks
import com.emilioeh.tomo.audio.fx.FxKnob
import com.emilioeh.tomo.audio.sampler.HOME_NOTE
import com.emilioeh.tomo.audio.sampler.SampleOn
import com.emilioeh.tomo.audio.sampler.Sound
import com.emilioeh.tomo.contracts.FirmwareId
import com.emilioeh.tomo.contracts.PlayGesture
import com.emilioeh.tomo.fakes.TonePcmSource
import com.emilioeh.tomo.profiles.Profiles
import com.emilioeh.tomo.ui.COVER
import com.emilioeh.tomo.ui.COVER_SCREEN
import com.emilioeh.tomo.ui.OPEN
import com.emilioeh.tomo.ui.OPEN_SCREEN
import com.emilioeh.tomo.ui.OnScreen
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = OPEN_SCREEN)
class FxSampleScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private fun collectWords(node: SemanticsNode, out: MutableList<String>) {
        node.config.getOrNull(SemanticsProperties.Text)?.forEach { out += it.text }
        node.config.getOrNull(SemanticsProperties.ContentDescription)?.forEach { out += it }
        node.children.forEach { collectWords(it, out) }
    }

    @Test
    fun words() {
        val tomo = OnScreen(compose, OPEN, FirmwareId.MELODEE).show()
        tomo.model.selectPage(AppPage.SOUND)
        compose.waitForIdle()
        val all = mutableListOf<String>()
        collectWords(compose.onRoot(useUnmergedTree = true).fetchSemanticsNode(), all)
        val banned = listOf("attack", "resonance", "threshold", "lfo")
        for (word in banned) {
            val hit = all.firstOrNull { it.contains(word, ignoreCase = true) }
            assertTrue(hit == null, "Found banned jargon '$word' in '$hit'")
        }
        tomo.picture("fx-sample-open")
    }

    @Test
    fun record_trim_play_in_three_taps() {
        val clip = checkNotNull(Sound.of(TonePcmSource(440.0, channels = 1, frames = 24_000)))
        val hooks = CaptureHooks(onStartMic = { _, _ -> false }, onStopMic = { clip })
        val tomo = OnScreen(compose, OPEN, captureHooks = hooks).show()
        tomo.model.selectPage(AppPage.SOUND)
        compose.waitForIdle()

        // Tap 1: Mic
        compose.onNodeWithText("Mic").performScrollTo().performClick()
        compose.waitForIdle()
        // Tap 2: Keep it
        compose.onNodeWithText("Keep it").performClick()
        compose.waitForIdle()

        compose.onNodeWithContentDescription("Trim start").assertExists()
        compose.onNodeWithContentDescription("Trim end").assertExists()

        // Tap 3: Play sound
        compose.onNodeWithText("Play sound").performScrollTo().performClick()
        assertTrue(tomo.phone.posted.any { it == SampleOn(0, HOME_NOTE, 100) })
    }

    @Test
    fun xy_pad_moves_phone_effects_or_live_fm1_knobs() {
        val tomo = OnScreen(compose, OPEN).show()
        tomo.model.selectPage(AppPage.SOUND)
        compose.waitForIdle()
        // Unplugged: FM-1 knobs hidden, moves phone FX.
        compose.onNodeWithText("FM-1 knobs").assertDoesNotExist()
        tomo.model.moveXy(0.8f, 0.7f)
        assertEquals(0.8f, tomo.phone.fx[FxKnob.FILTER])
        assertEquals(0.7f, tomo.phone.fx[FxKnob.SPACE])

        // FoMni-1 has no live knobs: FM-1 choice stays hidden.
        tomo.link.plugIn(Profiles.of(FirmwareId.FOMNI))
        compose.waitForIdle()
        compose.onNodeWithText("FM-1 knobs").assertDoesNotExist()

        // Melodee has live knobs: FM-1 choice appears and sends PlayGesture.Knob.
        tomo.link.plugIn(Profiles.of(FirmwareId.MELODEE))
        compose.waitForIdle()
        compose.onNodeWithText("FM-1 knobs").performScrollTo().performClick()
        tomo.model.moveXy(0.6f, 0.4f)
        assertTrue(tomo.link.performed.any { it is PlayGesture.Knob })
    }

    @Test
    fun xy_presets_are_kept_per_firmware() = runBlocking {
        val tomo = OnScreen(compose, OPEN, FirmwareId.MELODEE).show()
        tomo.model.selectPage(AppPage.SOUND)
        tomo.model.setXyModeFm1(true)
        tomo.model.saveXyPreset()

        tomo.link.plugIn(Profiles.of(FirmwareId.SLOOP))
        tomo.model.setXyModeFm1(true)
        tomo.model.saveXyPreset()

        val saved = tomo.settings.settings.first().xyPresets
        assertEquals(1, saved["MELODEE"]?.size)
        assertEquals(1, saved["SLOOP"]?.size)
    }

    @Test
    fun warmth_is_one_processor() {
        val tomo = OnScreen(compose, OPEN).show()
        tomo.model.selectPage(AppPage.TAPE)
        tomo.model.setFx(FxKnob.WARMTH, 0.73f)
        assertEquals(0.73f, tomo.phone.fx[FxKnob.WARMTH])

        tomo.model.selectPage(AppPage.SOUND)
        compose.waitForIdle()
        assertEquals(0.73f, tomo.model.ui.value.fx[FxKnob.WARMTH])
        compose.onNodeWithContentDescription("Warmth").performScrollTo().assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = COVER_SCREEN)
    fun cover_effects_and_recording_large_text() {
        val hooks = CaptureHooks(onStartMic = { _, _ -> false }, onStopMic = { null })
        val tomo = OnScreen(compose, COVER, captureHooks = hooks).show(fontScale = 1.5f)
        tomo.model.selectPage(AppPage.SOUND)
        compose.waitForIdle()
        tomo.everyButtonIsFine()
        tomo.picture("fx-sample-cover-effects")

        tomo.model.startMicSampling(0)
        compose.waitForIdle()
        tomo.everyButtonIsFine()
        tomo.picture("fx-sample-cover-recording")
    }
}
