package com.emilioeh.tomo.tape.sessions

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.emilioeh.tomo.Sheet
import com.emilioeh.tomo.audio.fx.FxKnob
import com.emilioeh.tomo.audio.fx.FxPreset
import com.emilioeh.tomo.audio.sampler.Sound
import com.emilioeh.tomo.contracts.ExportedWav
import com.emilioeh.tomo.contracts.PcmSource
import com.emilioeh.tomo.contracts.SampleMode
import com.emilioeh.tomo.contracts.WavExporter
import com.emilioeh.tomo.fakes.InMemorySessionStore
import com.emilioeh.tomo.fakes.TonePcmSource
import com.emilioeh.tomo.ui.OPEN
import com.emilioeh.tomo.ui.OPEN_SCREEN
import com.emilioeh.tomo.ui.OnScreen
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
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
class ExportSheetTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun cancel_leaves_no_file() {
        val gate = CompletableDeferred<Unit>()
        var committed = false
        var cleanedUp = false
        val slowExporter = object : WavExporter {
            override suspend fun export(title: String, mix: PcmSource): Result<ExportedWav> {
                try {
                    gate.await()
                    committed = true
                    return Result.success(ExportedWav("content://tomo/1", "$title.wav"))
                } finally {
                    if (!committed) cleanedUp = true
                }
            }
        }
        val tomo = OnScreen(compose, OPEN, exporter = slowExporter).show()
        tomo.model.exportWav("Canceled")
        assertTrue(tomo.model.ui.value.export.running)
        tomo.model.cancelExport()
        assertFalse(tomo.model.ui.value.export.running)
        assertNull(tomo.model.ui.value.export.exported)
        assertFalse(committed)
        assertTrue(cleanedUp)
    }

    @Test
    fun samples_and_effects_come_back_with_a_saved_jam() = runBlocking {
        val store = InMemorySessionStore()
        val tomo = OnScreen(compose, OPEN, sessions = store)
        val sound = checkNotNull(Sound.of(TonePcmSource(330.0, channels = 1, frames = 12_000)))
        tomo.model.setSampleSound(2, "Bell", sound)
        tomo.model.setSampleMode(2, SampleMode.LOOP)
        tomo.model.toggleSampleReverse(2)
        tomo.model.toggleSampleNormalize(2)
        tomo.model.setFx(FxKnob.WARMTH, 0.7f)
        tomo.model.setFx(FxKnob.SPACE, 0.5f)
        tomo.model.saveSession("Full jam")

        val savedId = store.sessions.first().single().id

        // Reset both sample and FX, then reload.
        tomo.model.clearSampleSlot(2)
        tomo.model.applyPreset(FxPreset.CLEAN)
        assertNull(tomo.model.ui.value.sampleSlots[2].edits)
        assertEquals(0f, tomo.model.ui.value.fx[FxKnob.WARMTH])

        tomo.model.loadSession(savedId)
        val restored = assertNotNull(tomo.model.ui.value.sampleSlots[2].edits)
        assertEquals("Bell", tomo.model.ui.value.sampleSlots[2].name)
        assertEquals(SampleMode.LOOP, restored.mode)
        assertTrue(restored.reversed)
        assertTrue(restored.normalized)
        assertEquals(sound.frames, restored.sound.frames)
        assertEquals(0.7f, tomo.model.ui.value.fx[FxKnob.WARMTH])
        assertEquals(0.5f, tomo.model.ui.value.fx[FxKnob.SPACE])
    }

    @Test
    fun export_sheet_renders_and_shares() {
        var sharedUri: String? = null
        val okExporter = object : WavExporter {
            override suspend fun export(title: String, mix: PcmSource): Result<ExportedWav> =
                Result.success(ExportedWav("content://tomo/1", "Tomo jam.wav"))
        }
        val tomo = OnScreen(compose, OPEN, exporter = okExporter, onShareWav = { sharedUri = it }).show()
        tomo.model.open(Sheet.EXPORT)
        compose.waitForIdle()
        compose.onNodeWithContentDescription("4 repeats").performClick()
        assertEquals(4, tomo.model.ui.value.export.repeats)
        compose.onNodeWithText("Export WAV").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Share WAV").assertIsDisplayed().performClick()
        assertEquals("content://tomo/1", sharedUri)
    }
}
