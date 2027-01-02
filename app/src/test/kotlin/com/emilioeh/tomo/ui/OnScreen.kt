package com.emilioeh.tomo.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.performTouchInput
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
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import com.emilioeh.tomo.TipsInMemory
import com.emilioeh.tomo.TipsSeen
import com.emilioeh.tomo.NoExporter
import com.emilioeh.tomo.Rig
import com.emilioeh.tomo.contracts.ExportedWav
import com.emilioeh.tomo.contracts.FirmwareId
import com.emilioeh.tomo.contracts.PlayGesture
import com.emilioeh.tomo.contracts.SessionStore
import com.emilioeh.tomo.contracts.WavExporter
import com.emilioeh.tomo.fakes.InMemorySessionStore
import com.emilioeh.tomo.tape.PerformanceFiles
import com.emilioeh.tomo.tempRecordings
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

/** Android's own, over and under the closed screen. */
val HIS_BARS = PaddingValues(top = 43.dp, bottom = 15.dp)

/** All of Tomo's screens with a pretend FM-1 and a phone that nobody hears. */
class OnScreen(
    private val compose: ComposeContentTestRule,
    size: DpSize,
    firmware: FirmwareId? = null,
    sessions: SessionStore = InMemorySessionStore(),
    exporter: WavExporter = NoExporter,
    recordings: PerformanceFiles? = null,
    tips: TipsSeen = TipsInMemory(),
) {
    val rig = Rig(CoroutineScope(Dispatchers.Unconfined), Dispatchers.Unconfined, sessions, exporter = exporter, firmware = firmware, recordings = recordings ?: tempRecordings(), tips = tips)
    val link get() = rig.link
    val phone get() = rig.phone
    val audio get() = rig.audio.status
    val model get() = rig.model
    var size by mutableStateOf(size)
    var pinned = 0
    var sent: ExportedWav? = null

    /** What he played. That everything goes quiet when an FM-1 comes or goes is not his doing. */
    val heard get() = (if (model.ui.value.fm1Ready) link.performed else phone.performed).let { all -> all.drop(if (all.firstOrNull() == PlayGesture.LetGoOfEverything) 1 else 0) }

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

    /** The squares, and the order of the parts. */
    fun openArrange() = model.openPage(Page.ARRANGE)

    /** The pads. */
    fun openPlay() = model.openPage(Page.PLAY)

    /** While a beat runs the screen never rests, so its time goes on only when it is told to. */
    fun beatRuns() { compose.mainClock.autoAdvance = false }

    /** Plays on and lets the screen catch up. */
    fun run(seconds: Double) {
        rig.run(seconds)
        settle()
    }

    fun settle() {
        // The first moment only starts what moves.
        compose.mainClock.advanceTimeBy(50)
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(900)
        compose.waitForIdle()
    }

    /** Scrolls to it while a beat runs, where performScrollTo would wait for a screen that never rests. */
    fun reach(spoken: String) {
        var around = compose.onNodeWithContentDescription(spoken).fetchSemanticsNode().parent
        while (around != null && SemanticsActions.ScrollBy !in around.config) around = around.parent
        val scrolls = checkNotNull(around) { "$spoken doesn't scroll" }
        val it = compose.onNodeWithContentDescription(spoken).fetchSemanticsNode()
        val by = it.positionInRoot.y + it.size.height - scrolls.boundsInRoot.bottom
        if (by > 0) compose.runOnUiThread { scrolls.config[SemanticsActions.ScrollBy].action!!(0f, by + 1) }
        val over = it.positionInRoot.y - scrolls.boundsInRoot.top
        if (over < 0) compose.runOnUiThread { scrolls.config[SemanticsActions.ScrollBy].action!!(0f, over - 1) }
        settle()
    }

    fun picture(name: String) = compose.onRoot().captureRoboImage("$name.png")

    /** Big enough for a finger, and a screen reader has something to say about it. */
    fun everyButtonIsFine(least: Int = 3) {
        val buttons = compose.onAllNodes(hasClickAction()).fetchSemanticsNodes()
        assertTrue(buttons.size >= least, "found ${buttons.size}")
        for (button in buttons) {
            val isString = button.config.any { "String" in it.value.toString() } // slid over, not aimed at
            val (wide, tall) = button.size.run { width / button.layoutInfo.density.density to height / button.layoutInfo.density.density }
            // Sixteen squares beside each other leave a little less, and a finger has no need to be exact there.
            val least = if (button.config.any { ", square " in it.value.toString() }) 44f else 47.5f
            // Put away, his tracks are a line that he slides along, over the whole width. And only a screen reader has a button for the swipe that does it.
            val isLine = wide > 300 && tall > 27 && button.config.any { "Show the tracks" in it.value.toString() }
            val isSwiped = button.config.any { "Hide the tracks" in it.value.toString() }
            assertTrue(isString || isLine || isSwiped || (wide > least && tall > least), "$wide by $tall dp: ${button.config}")
            assertTrue(button.config.any { it.key.name in listOf("Text", "ContentDescription", "EditableText") }, "says nothing: ${button.config}")
        }
    }

    /** Every word fits where it is, and was not shrunk to a crumb for that. Only a long name of his own may end in dots. */
    fun noWordIsCut(where: String, mayBeNone: Boolean = false, unlessName: String? = null) {
        val nodes = compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult), useUnmergedTree = true).fetchSemanticsNodes()
        assertTrue(mayBeNone || nodes.isNotEmpty())
        val cut = nodes.mapNotNull { node ->
            val result = mutableListOf<TextLayoutResult>()
            node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(result)
            result.firstOrNull()?.takeIf { it.leavesItsPlace() || it.layoutInput.run { with(density) { style.fontSize.toDp() } } < 10.dp || (0 until it.lineCount).any(it::isLineEllipsized) }
                ?.layoutInput?.takeIf { unlessName == null || unlessName !in it.text.text }?.run { "$text at ${style.fontSize}" }
        }
        assertEquals(emptyList(), cut, where)
    }

    /** By where the words end. A line that was laid out in more room than it took says it overflows, though all of it is there. */
    private fun TextLayoutResult.leavesItsPlace() = multiParagraph.height > size.height + 1 || (0 until lineCount).any { getLineRight(it) > size.width + 1 || getLineLeft(it) < -1 }
}

/** A wide slider goes along with the finger, from wherever it came down: by [part] of its width. */
fun androidx.compose.ui.test.SemanticsNodeInteraction.slideBy(part: Float) = performTouchInput {
    down(center)
    repeat(10) { moveBy(Offset((width * part + (if (part > 0) 1 else -1) * viewConfiguration.touchSlop * .7f) / 10, 0f), 20) }
    up()
}
