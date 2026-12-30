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
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import com.emilioeh.tomo.NoExporter
import com.emilioeh.tomo.Rig
import com.emilioeh.tomo.contracts.ExportedWav
import com.emilioeh.tomo.contracts.FirmwareId
import com.emilioeh.tomo.contracts.SessionStore
import com.emilioeh.tomo.contracts.WavExporter
import com.emilioeh.tomo.fakes.InMemorySessionStore
import com.emilioeh.tomo.ui.theme.TomoTheme
import com.github.takahirom.roborazzi.captureRoboImage
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers

// The real windows of Emilio's Fold (docs/hardware/fold8-results.md).
const val OPEN_SCREEN = "w933dp-h704dp-420dpi"
const val COVER_SCREEN = "w475dp-h751dp-420dpi"
const val COVER_SIDEWAYS = "w751dp-h475dp-420dpi"
val OPEN = DpSize(933.dp, 704.dp)
val COVER = DpSize(475.dp, 751.dp)
val SIDEWAYS = DpSize(751.dp, 475.dp)

/** All of Tomo's screens with a pretend FM-1 and a phone that nobody hears. */
class OnScreen(
    private val compose: ComposeContentTestRule,
    size: DpSize,
    firmware: FirmwareId? = null,
    sessions: SessionStore = InMemorySessionStore(),
    exporter: WavExporter = NoExporter,
) {
    val rig = Rig(CoroutineScope(Dispatchers.Unconfined), Dispatchers.Unconfined, sessions, exporter = exporter, firmware = firmware)
    val link get() = rig.link
    val phone get() = rig.phone
    val audio get() = rig.audio.status
    val model get() = rig.model
    var size by mutableStateOf(size)
    var pinned = 0
    var sent: ExportedWav? = null

    val heard get() = if (model.ui.value.fm1Ready) link.performed else phone.performed

    fun show(fontScale: Float = 1f, bars: PaddingValues = PaddingValues(0.dp), lessMotion: Boolean = false) = apply {
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale)) {
                TomoTheme(lessMotion) {
                    Box(Modifier.requiredSize(size)) {
                        TomoShell(model, ShellActions(onPin = { pinned++ }, onSend = { sent = it }), bars = bars)
                    }
                }
            }
        }
    }

    /** While a beat runs the screen never rests, so its time goes on only when it is told to. */
    fun beatRuns() { compose.mainClock.autoAdvance = false }

    /** Plays on and lets the screen catch up. */
    fun run(seconds: Double) {
        rig.run(seconds)
        settle()
    }

    fun settle() {
        compose.mainClock.advanceTimeBy(700)
        compose.waitForIdle()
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

    /** Every word fits where it is. */
    fun noWordIsCut(where: String) {
        val nodes = compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult), useUnmergedTree = true).fetchSemanticsNodes()
        assertTrue(nodes.isNotEmpty())
        val cut = nodes.mapNotNull { node ->
            val result = mutableListOf<TextLayoutResult>()
            node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(result)
            result.firstOrNull()?.takeIf { it.hasVisualOverflow || (0 until it.lineCount).any(it::isLineEllipsized) }?.layoutInput?.text?.text
        }
        assertEquals(emptyList(), cut, where)
    }
}
