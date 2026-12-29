package com.emilioeh.tomo

import android.Manifest
import android.app.Application
import android.content.Intent
import android.os.Looper
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import java.time.Duration
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h752dp-420dpi")
class MainActivityTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()
    private val app = ApplicationProvider.getApplicationContext<Application>()

    @Test
    fun androids_old_title_bar_does_not_cover_the_page() {
        assertNull(compose.activity.actionBar)
    }

    @Test
    fun asks_for_the_microphone_before_the_first_check() {
        compose.onNodeWithText("Check phone sound").performClick()
        val asked = assertNotNull(shadowOf(compose.activity).lastRequestedPermission)
        assertEquals(listOf(Manifest.permission.RECORD_AUDIO), asked.requestedPermissions.toList())
    }

    @Test
    fun an_unplugged_fm1_is_still_explained_after_folding_and_can_be_shared_only_with_results() {
        shadowOf(app).grantPermissions(Manifest.permission.RECORD_AUDIO)
        compose.onNodeWithText("Check FM-1").performScrollTo().performClick()
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(6)) // it looks for a few seconds
        compose.waitForIdle()
        compose.onNodeWithText("can't find an FM-1", substring = true).assertExists()

        compose.activityRule.scenario.recreate()
        compose.onNodeWithText("can't find an FM-1", substring = true).assertExists()
        compose.onNodeWithText("Share results").assertDoesNotExist()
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
}
