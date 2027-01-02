package com.emilioeh.tomo.kidlock

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.DpSize
import com.emilioeh.tomo.contracts.Chord
import com.emilioeh.tomo.contracts.ChordQuality
import com.emilioeh.tomo.contracts.FirmwareId
import com.emilioeh.tomo.contracts.PlayGesture
import com.emilioeh.tomo.contracts.PlayGesture.PlayChord
import com.emilioeh.tomo.ui.COVER
import com.emilioeh.tomo.ui.COVER_SCREEN
import com.emilioeh.tomo.ui.COVER_SIDEWAYS
import com.emilioeh.tomo.ui.OPEN
import com.emilioeh.tomo.ui.OPEN_SCREEN
import com.emilioeh.tomo.ui.OnScreen
import com.emilioeh.tomo.ui.SIDEWAYS
import com.emilioeh.tomo.ui.theme.iconPair
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val LOCK = "Leave Kid Lock. Hold for 2 seconds."

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = OPEN_SCREEN)
class KidLockScreenTest {
    @get:Rule
    val compose = createComposeRule()

    /** Without motion, so that seconds go by quickly and pictures always look the same. */
    private fun locked(size: DpSize = OPEN, firmware: FirmwareId? = null, still: Boolean = true) = OnScreen(compose, size, firmware).show(lessMotion = still).also {
        it.phone.performed.clear()
        compose.mainClock.autoAdvance = false // with motion, the shapes never stop drifting
        if (size == OPEN) compose.onNodeWithContentDescription("Kid Lock").performClick() else {
            compose.onNodeWithContentDescription("Set up the song", substring = true).performClick()
            settle()
            // The one thing of a song that is not about its music lies behind More.
            compose.onNodeWithContentDescription("Settings: ", substring = true).performClick()
            settle()
            compose.onNodeWithText("Kid Lock").performClick()
        }
        settle()
        assertTrue(it.model.ui.value.kidLock)
    }

    private fun settle(ms: Long = 100) {
        compose.waitForIdle() // the clock alone does not tell Compose about the last touch
        compose.mainClock.advanceTimeBy(ms)
        compose.waitForIdle()
    }

    private val OnScreen.isLocked get() = model.ui.value.kidLock
    private fun lockAt(): Offset = compose.onNodeWithContentDescription(LOCK).fetchSemanticsNode().boundsInRoot.center

    @Test
    fun one_tap_in_two_second_hold_out() {
        val tomo = locked()
        val at = lockAt()
        compose.onRoot().performTouchInput { down(at) }
        settle(1_900)
        assertTrue(tomo.isLocked, "1.9 seconds")
        compose.onRoot().performTouchInput { up() }
        settle()

        compose.onRoot().performTouchInput { down(at) }
        settle(2_150) // two frames go by before the time starts
        assertFalse(tomo.isLocked, "2 seconds")
        compose.onRoot().performTouchInput { up() }
    }

    @Test
    fun moving_off_the_button_starts_over() {
        val tomo = locked()
        val at = lockAt()
        compose.onRoot().performTouchInput { down(at) }
        settle(1_500)
        compose.onRoot().performTouchInput { moveTo(at + Offset(-300f, 0f)); moveTo(at) }
        settle(5_000)
        assertTrue(tomo.isLocked)
        compose.onRoot().performTouchInput { up() }
    }

    @Test
    fun mashing_never_unlocks() {
        val tomo = locked()
        val random = Random(11)
        val down = mutableSetOf<Int>()
        repeat(300) {
            compose.onRoot().performTouchInput {
                repeat(5) {
                    val finger = random.nextInt(10)
                    val at = Offset(random.nextFloat() * width, random.nextFloat() * height)
                    if (finger !in down) { down(finger, at); down += finger } else if (random.nextBoolean()) { up(finger); down -= finger } else moveTo(finger, at)
                }
            }
            settle(random.nextLong(10, 200))
            assertTrue(tomo.isLocked)
        }
        compose.onRoot().performTouchInput { down.forEach { up(it) } }
        settle()
        assertEquals(null, tomo.model.play.state.value.chord)
    }

    @Test
    fun locked_hides_navigation_clear_delete_effects_and_settings() {
        locked()
        settle(9_000) // the note for the grown-up is gone too
        val left = compose.onAllNodes(hasClickAction()).fetchSemanticsNodes().map { it.config.first { entry -> entry.key.name == "ContentDescription" }.value.toString() }
        assertEquals(9 + 9 + 1, left.size, "$left")
        assertTrue(left.all { "String" in it || "major" in it || "minor" in it || LOCK in it }, "$left")
    }

    @Test
    fun offers_pinning_and_says_home_still_works() {
        val tomo = locked()
        compose.onNodeWithText("Home still works", substring = true).assertExists()
        compose.onNodeWithText("Pin").performClick()
        assertEquals(1, tomo.pinned)
        settle()
        compose.onNodeWithText("Home still works", substring = true).assertDoesNotExist()
    }

    @Test
    fun the_middle_of_a_pair_plays_both() {
        val tomo = locked()
        compose.onNodeWithContentDescription("A minor seventh").performClick()
        settle()
        assertEquals(listOf<PlayGesture>(PlayChord(Chord(9, ChordQuality.MINOR_SEVENTH)), PlayChord(null)), tomo.heard.filterIsInstance<PlayChord>().takeLast(2))
    }

    @Test
    fun every_point_belongs_to_a_chord() {
        for (pair in KID_PAIRS) {
            val shapes = iconPair(pair.moment, .26f).into(150f, 200f, 300f, 400f)
            assertEquals(pair.left, pair.chordAt(shapes, 50f, 200f))
            assertEquals(pair.middle, pair.chordAt(shapes, 150f, 200f))
            assertEquals(pair.right, pair.chordAt(shapes, 250f, 200f))
            assertEquals(pair.left, pair.chordAt(shapes, 0f, 0f))
            assertEquals(pair.right, pair.chordAt(shapes, 300f, 400f))
        }
    }

    @Test
    fun strings_sound_on_melodee_too() {
        val tomo = locked(firmware = FirmwareId.MELODEE)
        compose.onNodeWithContentDescription("String 3").performClick()
        settle()
        assertEquals(listOf(100, 0), tomo.link.performed.filterIsInstance<PlayGesture.Pad>().map { it.velocity })
    }

    @Test
    fun picture_open() { val tomo = locked(); settle(9_000); tomo.picture("kidlock-open") }

    @Test
    fun the_shapes_are_alive() { val tomo = locked(still = false); settle(400); tomo.picture("kidlock-open-moving") }

    @Test
    @Config(qualifiers = COVER_SCREEN)
    fun picture_cover() { val tomo = locked(COVER); tomo.picture("kidlock-cover-first-seconds"); settle(9_000); tomo.picture("kidlock-cover") }

    @Test
    @Config(qualifiers = COVER_SIDEWAYS)
    fun picture_cover_sideways() { val tomo = locked(SIDEWAYS); settle(9_000); tomo.picture("kidlock-cover-sideways") }

    @Test
    fun key_moves_kid_lock_chords_to_the_jams_key() {
        val gMajor = kidPairsFor(com.emilioeh.tomo.play.Key(7, com.emilioeh.tomo.play.Scale.MAJOR))
        assertEquals(listOf(Chord(7, ChordQuality.MAJOR), Chord(4, ChordQuality.MINOR)), listOf(gMajor[0].left, gMajor[0].right))
        assertEquals(listOf(Chord(0, ChordQuality.MAJOR), Chord(9, ChordQuality.MINOR)), listOf(gMajor[1].left, gMajor[1].right))
        assertEquals(listOf(Chord(2, ChordQuality.MAJOR), Chord(11, ChordQuality.MINOR)), listOf(gMajor[2].left, gMajor[2].right))

        val dMinor = kidPairsFor(com.emilioeh.tomo.play.Key(2, com.emilioeh.tomo.play.Scale.MINOR))
        assertEquals(listOf(Chord(5, ChordQuality.MAJOR), Chord(2, ChordQuality.MINOR)), listOf(dMinor[0].left, dMinor[0].right))
        assertEquals(listOf(Chord(10, ChordQuality.MAJOR), Chord(7, ChordQuality.MINOR)), listOf(dMinor[1].left, dMinor[1].right))
        assertEquals(listOf(Chord(0, ChordQuality.MAJOR), Chord(9, ChordQuality.MINOR)), listOf(dMinor[2].left, dMinor[2].right))

        val tomo = OnScreen(compose, OPEN).show(lessMotion = true)
        tomo.model.play.setKey(com.emilioeh.tomo.play.Key(7, com.emilioeh.tomo.play.Scale.MAJOR))
        compose.onNodeWithContentDescription("Kid Lock").performClick()
        settle()
        compose.onNodeWithContentDescription("G major").assertExists()
        compose.onNodeWithContentDescription("E minor").assertExists()
        compose.onNodeWithContentDescription("F major").assertDoesNotExist()
    }
}
