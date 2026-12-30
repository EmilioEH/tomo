package com.emilioeh.tomo.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import com.emilioeh.tomo.FakePhoneSound
import com.emilioeh.tomo.TomoModel
import com.emilioeh.tomo.contracts.FirmwareId
import com.emilioeh.tomo.data.audio.HostStatus
import com.emilioeh.tomo.fakes.FakeFm1Link
import com.emilioeh.tomo.fakes.InMemorySettingsStore
import com.emilioeh.tomo.profiles.Profiles
import com.emilioeh.tomo.ui.theme.TomoTheme
import com.github.takahirom.roborazzi.captureRoboImage
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow

// The real windows of Emilio's Fold (docs/hardware/fold8-results.md).
const val OPEN_SCREEN = "w933dp-h704dp-420dpi"
const val COVER_SCREEN = "w475dp-h751dp-420dpi"
const val COVER_SIDEWAYS = "w751dp-h475dp-420dpi"
val OPEN = DpSize(933.dp, 704.dp)
val COVER = DpSize(475.dp, 751.dp)
val SIDEWAYS = DpSize(751.dp, 475.dp)

/** All of Tomo's screens with a pretend FM-1 and a silent phone. */
class OnScreen(
    private val compose: ComposeContentTestRule,
    size: DpSize,
    firmware: FirmwareId? = null,
    val sessions: com.emilioeh.tomo.contracts.SessionStore = com.emilioeh.tomo.fakes.InMemorySessionStore(),
    val settings: InMemorySettingsStore = InMemorySettingsStore(),
    val exporter: com.emilioeh.tomo.contracts.WavExporter = NoOpExporter,
    val captureHooks: com.emilioeh.tomo.CaptureHooks = com.emilioeh.tomo.CaptureHooks(),
    val onShareWav: (String) -> Unit = {},
) {
    val link = FakeFm1Link().apply { start() }
    val phone = FakePhoneSound()
    val audio = MutableStateFlow(HostStatus(running = true))
    val model = TomoModel(
        link, phone, settings, audio, {}, CoroutineScope(Dispatchers.Unconfined),
        sessions = sessions, exporter = exporter, ioDispatcher = Dispatchers.Unconfined, captureHooks = captureHooks,
    )
    var size by mutableStateOf(size)
    var pinned = 0

    init {
        if (firmware != null) link.plugIn(Profiles.of(firmware))
        phone.performed.clear()
    }

    val heard get() = if (model.ui.value.fm1Ready) link.performed else phone.performed

    fun show(fontScale: Float = 1f, bars: PaddingValues = PaddingValues(0.dp), lessMotion: Boolean = false) = apply {
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale)) {
                TomoTheme(lessMotion) {
                    Box(Modifier.requiredSize(size)) {
                        TomoShell(model, ShellActions(onPin = { pinned++ }, onShareWav = onShareWav), bars = bars)
                    }
                }
            }
        }
    }

    fun picture(name: String) = compose.onRoot().captureRoboImage("$name.png")

    /** Big enough for a finger, and a screen reader has something to say about it. */
    fun everyButtonIsFine() {
        val buttons = compose.onAllNodes(hasClickAction())
        val count = buttons.fetchSemanticsNodes().size
        assertTrue(count >= 3, "found $count")
        for (i in 0 until count) {
            val isString = buttons[i].fetchSemanticsNode().config.any { "String" in it.value.toString() } // slid over, not aimed at
            if (!isString) buttons[i].assertHeightIsAtLeast(48.dp).assertWidthIsAtLeast(47.9.dp)
            buttons[i].assert(SemanticsMatcher("has words") { node -> node.config.any { it.key.name == "Text" || it.key.name == "ContentDescription" || it.key.name == "EditableText" } })
        }
    }
}

private object NoOpExporter : com.emilioeh.tomo.contracts.WavExporter {
    override suspend fun export(title: String, mix: com.emilioeh.tomo.contracts.PcmSource) =
        Result.failure<com.emilioeh.tomo.contracts.ExportedWav>(UnsupportedOperationException("No exporter in test"))
}
