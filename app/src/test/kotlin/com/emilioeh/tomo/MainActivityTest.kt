package com.emilioeh.tomo

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Looper
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ApplicationProvider
import com.emilioeh.tomo.contracts.FirmwareId
import com.emilioeh.tomo.contracts.LinkState
import com.emilioeh.tomo.contracts.MidiCheck
import com.emilioeh.tomo.contracts.PlayGesture
import com.emilioeh.tomo.contracts.ExportedWav
import com.emilioeh.tomo.data.audio.AppSound
import com.emilioeh.tomo.data.audio.CaptureOwner
import com.emilioeh.tomo.data.audio.FileSound
import com.emilioeh.tomo.data.audio.SoundFiles
import com.emilioeh.tomo.data.audio.TomoForegroundService
import com.emilioeh.tomo.ui.Page
import com.emilioeh.tomo.data.storage.TomoStorage
import com.emilioeh.tomo.fakes.FakeFm1Link
import com.emilioeh.tomo.fakes.FakeMidiCheck
import com.emilioeh.tomo.fakes.InMemorySessionStore
import com.emilioeh.tomo.fakes.InMemorySettingsStore
import com.emilioeh.tomo.profiles.Profiles
import com.emilioeh.tomo.ui.COVER_SCREEN
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** All of Tomo on a pretend phone: only the speaker and the FM-1 are stand-ins. */
class TestApp : TomoApp() {
    val fm1 = FakeFm1Link()
    val sound = java.util.concurrent.CopyOnWriteArrayList<String>()
    /** Like the real one, it holds on to the FM-1 from the first check until it is closed. */
    inner class Check : MidiCheck by FakeMidiCheck(), AutoCloseable {
        override suspend fun run() = FakeMidiCheck().run().also { sound += "check has the FM-1" }
        override fun close() { sound += "check lets go" }
    }

    /** Another app, as if Android had asked him. */
    class OtherApp : AppSound {
        var ended: (() -> Unit)? = null
        override fun question() = Intent("ask")
        override fun begin(resultCode: Int, data: Intent?, onEnded: () -> Unit, then: (Boolean) -> Unit) {
            ended = onEnded
            then(resultCode == Activity.RESULT_OK)
        }
        override fun end() { ended = null }
    }
    val otherApp = OtherApp()
    val audio = FakeAudioHost(log = { sound += it })

    override fun makeGraph() = TomoGraph(
        this, audio, TomoStorage(InMemorySettingsStore(), InMemorySessionStore(), NoExporter), fm1, Check(),
        files = SoundFiles { FileSound.Problem("This file has no sound in it.") }, appSound = otherApp,
    )
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = COVER_SCREEN, application = TestApp::class)
class MainActivityTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()
    private val app = ApplicationProvider.getApplicationContext<TestApp>()
    private val model get() = app.graph.model

    @Test
    fun androids_old_title_bar_does_not_cover_the_page() {
        assertNull(compose.activity.actionBar)
    }

    @Test
    fun tomo_opens_ready_to_play() {
        compose.onNodeWithContentDescription("Kick").assertIsDisplayed()
        assertEquals(listOf("sound on"), app.sound)
        app.fm1.plugIn(Profiles.of(FirmwareId.MELODEE))
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Kick").assertIsDisplayed()
    }

    @Test
    fun a_new_window_keeps_the_sound_and_the_chord() {
        compose.onNodeWithContentDescription("Rhythm").performClick()
        compose.waitForIdle()
        model.groove.setHold(true)
        compose.onNodeWithContentDescription("C major").performClick()
        compose.activityRule.scenario.recreate() // like folding
        compose.waitForIdle()
        assertEquals(setOf(1), model.groove.state.value.down, "it still holds")
        compose.onNodeWithContentDescription("C major").assertIsDisplayed()
        assertEquals(listOf("sound on"), app.sound)
    }

    @Test
    fun swiping_tomo_away_lets_go_of_the_fm1() {
        app.fm1.plugIn(Profiles.of(FirmwareId.MELODEE))
        model.play.padDown(1, 0)
        compose.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        TomoForegroundService.onSwipedAway()
        assertEquals(PlayGesture.LetGoOfEverything, app.fm1.performed.last())
        assertEquals(LinkState.Unplugged, app.fm1.state.value)
        assertEquals(listOf("sound on", "sound off"), app.sound)
    }

    @Test
    fun back_closes_a_sheet_and_does_nothing_in_kid_lock() {
        model.openDevice()
        compose.waitForIdle()
        back()
        assertNull(model.ui.value.sheet)

        kidLockOn()
        repeat(3) { back() }
        assertTrue(model.ui.value.kidLock)
        assertFalse(compose.activity.isFinishing)
    }

    @Test
    fun the_screen_stays_on_in_kid_lock() {
        kidLockOn()
        val root = compose.activity.window.decorView
        fun lit(view: android.view.View): Boolean = view.keepScreenOn || (view as? android.view.ViewGroup)?.let { g -> (0 until g.childCount).any { lit(g.getChildAt(it)) } } == true
        assertTrue(lit(root))
        model.unlock()
        settle()
        assertFalse(lit(root))
    }

    @Test
    fun check_my_setup_opens_from_the_fm1_details_and_goes_back_to_playing() {
        openCheck()
        assertEquals(listOf("sound on", "sound off"), app.sound)
        compose.onNodeWithText("Share results").assertDoesNotExist()
        compose.onNodeWithContentDescription("Back to playing").performClick()
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Kick").assertIsDisplayed()
        assertEquals(listOf("sound on", "sound off", "sound on"), app.sound)
    }

    @Test
    fun playing_gets_the_fm1_back_after_an_fm1_check() {
        shadowOf(app).grantPermissions(Manifest.permission.RECORD_AUDIO)
        app.fm1.plugIn(Profiles.of(FirmwareId.MELODEE))
        openCheck()
        assertEquals(LinkState.Unplugged, app.fm1.state.value, "the check has it to itself")
        compose.onNodeWithText("Check FM-1").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Back to playing").performScrollTo().performClick()

        compose.waitUntil(5_000) {
            shadowOf(Looper.getMainLooper()).idle() // letting go happens on another thread and then comes back here
            app.fm1.state.value is LinkState.Ready
        }
        assertEquals("check lets go", app.sound[app.sound.lastIndex - 1])
        assertEquals("sound on", app.sound.last())
        compose.onNodeWithContentDescription("Kick").assertIsDisplayed()
    }

    @Test
    fun asks_for_the_microphone_before_the_first_check() {
        openCheck()
        compose.onNodeWithText("Check phone sound").performScrollTo().performClick()
        val asked = assertNotNull(shadowOf(compose.activity).lastRequestedPermission)
        assertEquals(listOf(Manifest.permission.RECORD_AUDIO), asked.requestedPermissions.toList())
    }

    @Test
    fun share_opens_androids_own_sheet_with_plain_text() {
        compose.activity.share("Tomo setup check")

        val chooser = shadowOf(compose.activity).nextStartedActivity
        assertEquals(Intent.ACTION_CHOOSER, chooser.action)
        val send = assertNotNull(chooser.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java))
        assertEquals("text/plain", send.type)
        assertContains(send.getStringExtra(Intent.EXTRA_TEXT).orEmpty(), "Tomo setup check")
        assertFalse(send.hasExtra(Intent.EXTRA_STREAM), "no files")
    }

    @Test
    fun a_mix_goes_out_as_a_sound_other_apps_may_read() {
        compose.activity.send(ExportedWav("content://media/7", "Kitchen.wav"))
        val send = assertNotNull(shadowOf(compose.activity).nextStartedActivity.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java))
        assertEquals("audio/x-wav", send.type)
        assertEquals("content://media/7", send.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java).toString())
        assertTrue(send.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
    }

    @Test
    fun recording_asks_for_the_microphone_first() {
        openSound()
        compose.onNodeWithContentDescription("Record from the mic").performClick()
        assertNull(model.sound.state.value.catching)
        assertNotNull(shadowOf(compose.activity).lastRequestedPermission)
    }

    @Test
    fun another_app_is_heard_only_after_androids_question_and_let_go_afterwards() {
        shadowOf(app).grantPermissions(Manifest.permission.RECORD_AUDIO)
        openSound()
        compose.onNodeWithContentDescription("Record from another app").performClick()
        assertNull(model.sound.state.value.catching)
        val asked = shadowOf(compose.activity).nextStartedActivityForResult
        assertEquals("ask", asked.intent.action)

        // No.
        shadowOf(compose.activity).receiveResult(asked.intent, Activity.RESULT_CANCELED, null)
        assertNull(model.sound.state.value.catching)

        // Yes, and then Android ends it by itself. What was recorded stays.
        compose.onNodeWithContentDescription("Record from another app").performClick()
        compose.mainClock.autoAdvance = false
        shadowOf(compose.activity).receiveResult(shadowOf(compose.activity).nextStartedActivityForResult.intent, Activity.RESULT_OK, Intent())
        assertEquals(CaptureOwner.APP_PLAYBACK, app.audio.owner)
        app.audio.hear(1.0, channels = 2)
        assertNotNull(app.otherApp.ended).invoke()
        shadowOf(Looper.getMainLooper()).idle()
        assertNotNull(model.sound.state.value.sounds[0])
        assertNull(app.otherApp.ended, "Tomo no longer listens")
    }

    @Test
    fun a_file_without_sound_says_so_and_keeps_everything() {
        app.graph.openFile(Uri.parse("content://nothing"))
        compose.waitForIdle()
        assertEquals("This file has no sound in it.", model.sound.state.value.message)
    }

    private fun openSound() {
        model.openPage(Page.SOUND)
        compose.waitForIdle()
        compose.onNodeWithText("Your sounds").performClick()
        compose.waitForIdle()
    }

    /** Kid Lock's shapes never rest, so from here on the test moves the clock itself. */
    private fun kidLockOn() {
        compose.mainClock.autoAdvance = false
        model.lock()
        settle()
        assertTrue(model.ui.value.kidLock)
    }

    private fun settle() {
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(200)
        compose.waitForIdle()
    }

    private fun openCheck() {
        model.openDevice()
        compose.waitForIdle()
        compose.onNodeWithText("Check my setup").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Check phone sound").assertExists()
    }

    private fun back() {
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        settle()
    }
}
