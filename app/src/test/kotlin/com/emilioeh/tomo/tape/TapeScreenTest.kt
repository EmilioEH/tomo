package com.emilioeh.tomo.tape

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.emilioeh.tomo.AppPage
import com.emilioeh.tomo.ClockMode
import com.emilioeh.tomo.Sheet
import com.emilioeh.tomo.TomoModel
import com.emilioeh.tomo.audio.SetDelays
import com.emilioeh.tomo.audio.tape.ClearTrack
import com.emilioeh.tomo.audio.tape.LoopSnapshot
import com.emilioeh.tomo.audio.tape.LoopState
import com.emilioeh.tomo.contracts.FirmwareId
import com.emilioeh.tomo.contracts.LoadedSession
import com.emilioeh.tomo.contracts.OutputRoute
import com.emilioeh.tomo.contracts.PcmSource
import com.emilioeh.tomo.contracts.SessionDoc
import com.emilioeh.tomo.contracts.SessionStore
import com.emilioeh.tomo.contracts.SessionSummary
import com.emilioeh.tomo.data.audio.HostStatus
import com.emilioeh.tomo.fakes.FakeFm1Link
import com.emilioeh.tomo.fakes.InMemorySessionStore
import com.emilioeh.tomo.fakes.InMemorySettingsStore
import com.emilioeh.tomo.fakes.TonePcmSource
import com.emilioeh.tomo.profiles.Profiles
import com.emilioeh.tomo.ui.COVER
import com.emilioeh.tomo.ui.COVER_SCREEN
import com.emilioeh.tomo.ui.OPEN
import com.emilioeh.tomo.ui.OPEN_SCREEN
import com.emilioeh.tomo.ui.OnScreen
import java.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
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
class TapeScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private fun loop(state: LoopState, bars: Int = if (state == LoopState.EMPTY || state == LoopState.NO_ROOM) 0 else 4) =
        LoopSnapshot(
            state = state,
            bars = bars,
            times = 1f,
            volume = 0.8f,
            muted = state == LoopState.MUTED,
            overdub = false,
            canUndo = bars > 0,
            hasPhone = true,
            hasFm1 = state == LoopState.PLAYING,
            peaks = if (bars > 0) FloatArray(16) { 0.5f } else null,
            fromBeat = 0.0,
            untilBeat = 0.0,
        )

    @Test
    fun pad_words_follow_state() {
        val tomo = OnScreen(compose, OPEN).show()
        tomo.model.selectPage(AppPage.TAPE)
        tomo.phone.setLoopForTest(0, loop(LoopState.EMPTY))
        tomo.phone.setLoopForTest(1, loop(LoopState.WAITING))
        tomo.phone.setLoopForTest(2, loop(LoopState.RECORDING))
        tomo.phone.setLoopForTest(3, loop(LoopState.PLAYING))
        tomo.model.syncFromSnapshot()
        compose.waitForIdle()
        compose.onNodeWithText("Tap to record").assertExists()
        compose.onNodeWithText("Get ready").assertExists()
        compose.onNodeWithText("Recording").assertExists()
        compose.onNodeWithText("Playing").assertExists()
        tomo.picture("tape-open")

        tomo.phone.setLoopForTest(0, loop(LoopState.MUTED))
        tomo.phone.setLoopForTest(1, loop(LoopState.SAVING))
        tomo.model.syncFromSnapshot()
        compose.waitForIdle()
        compose.onNodeWithText("Muted").assertExists()
        compose.onNodeWithText("Saving").assertExists()
    }

    private fun settle() {
        compose.mainClock.advanceTimeBy(100)
        compose.waitForIdle()
    }

    @Test
    fun tempo_change_with_loops_warns_first() {
        val tomo = OnScreen(compose, OPEN).show()
        compose.mainClock.autoAdvance = false
        tomo.model.selectPage(AppPage.TAPE)
        tomo.model.tapTrack(0)
        settle()

        tomo.model.requestBpmChange(120)
        settle()
        assertEquals(96, tomo.model.ui.value.bpm, "should wait for confirmation")
        compose.onNodeWithText("pitch your loops like tape", substring = true).assertIsDisplayed()

        compose.onNodeWithText("Change tempo").performClick()
        settle()
        assertEquals(120, tomo.model.ui.value.bpm)
        assertTrue(tomo.model.ui.value.tempoWarnedThisJam)

        // Second change in the same jam applies immediately without warning again.
        tomo.model.requestBpmChange(132)
        assertEquals(132, tomo.model.ui.value.bpm)
        assertNull(tomo.model.ui.value.tempoWarnPendingBpm)
    }

    @Test
    fun clear_and_delete_need_a_second_step() = runBlocking {
        val store = InMemorySessionStore()
        store.save(
            SessionDoc(id = "jam-1", name = "Sunday jam", savedAtEpochMs = 1L, bpm = 96.0, loopBars = 4, tracks = emptyList(), samples = emptyList(), fx = emptyMap()),
            emptyMap(),
        )
        val tomo = OnScreen(compose, OPEN, sessions = store).show()
        compose.mainClock.autoAdvance = false
        tomo.model.selectPage(AppPage.TAPE)
        tomo.model.tapTrack(0)
        settle()

        compose.onNodeWithText("Hold to erase").performClick()
        settle()
        assertTrue(tomo.phone.posted.none { it is ClearTrack }, "first tap only arms")
        compose.onNodeWithText("Tap again to erase").performClick()
        settle()
        assertTrue(tomo.phone.posted.any { it is ClearTrack })

        tomo.model.open(Sheet.SESSIONS)
        settle()
        compose.onNodeWithText("Delete").performClick()
        settle()
        assertEquals(1, store.sessions.first().size, "first tap only arms delete")
        compose.onNodeWithText("Tap again to delete").performClick()
        settle()
        assertTrue(store.sessions.first().isEmpty())

        // Both are hidden in Kid Lock.
        tomo.model.lock()
        settle()
        compose.onNodeWithText("Hold to erase").assertDoesNotExist()
        compose.onNodeWithText("Delete").assertDoesNotExist()
    }

    @Test
    fun clock_tip_shows_only_on_melodee() {
        val tomo = OnScreen(compose, OPEN, FirmwareId.FOMNI).show()
        tomo.model.selectPage(AppPage.TAPE)
        compose.waitForIdle()
        compose.onNodeWithText("CLK to USB", substring = true).assertDoesNotExist()

        tomo.link.plugIn(Profiles.of(FirmwareId.MELODEE))
        compose.waitForIdle()
        compose.onNodeWithText("CLK to USB", substring = true).assertIsDisplayed()
    }

    @Test
    fun last_jam() = runBlocking {
        val store = InMemorySessionStore()
        val first = OnScreen(compose, OPEN, sessions = store)
        val tone = TonePcmSource(440.0, channels = 2, frames = 48_000)
        first.phone.loadTrack(0, tone, bars = 4, bpm = 96.0, volume = 0.8f, muted = false, times = 1f, hasPhone = true, hasFm1 = false)
        first.model.tapTrack(1)
        first.model.syncFromSnapshot()
        assertTrue(store.load(TomoModel.LAST_JAM_ID).isSuccess, "auto-saved in background")

        // Next start offers "Your last jam is ready".
        val next = OnScreen(compose, OPEN, sessions = store).show()
        compose.waitForIdle()
        compose.onNodeWithText("Your last jam is ready").assertIsDisplayed()

        // Saving a named jam clears the offer.
        next.model.saveSession("Named jam")
        compose.waitForIdle()
        assertFalse(next.model.ui.value.lastJamAvailable)
        assertTrue(store.load(TomoModel.LAST_JAM_ID).isFailure)
        compose.onNodeWithText("Your last jam is ready").assertDoesNotExist()
    }

    @Test
    fun save_failure_says_the_old_jam_is_safe() {
        val failing = object : SessionStore {
            override val sessions: Flow<List<SessionSummary>> = emptyFlow()
            override suspend fun save(doc: SessionDoc, pcm: Map<String, PcmSource>): Result<Unit> =
                Result.failure(IOException("Could not save the jam. Your older saved jam is still safe."))
            override suspend fun load(id: String): Result<LoadedSession> = Result.failure(NoSuchElementException())
            override suspend fun delete(id: String): Result<Unit> = Result.success(Unit)
        }
        val tomo = OnScreen(compose, OPEN, sessions = failing).show()
        tomo.model.selectPage(AppPage.TAPE)
        tomo.model.saveSession("Broken save")
        compose.waitForIdle()
        compose.onNodeWithText("older saved jam is still safe", substring = true).assertIsDisplayed()
    }

    @Test
    fun mini_tape_strip_beside_play_when_unfolded() {
        val tomo = OnScreen(compose, OPEN).show()
        compose.onNodeWithText("Loops").assertIsDisplayed()
        compose.onNodeWithContentDescription("Open Tape page").performClick()
        compose.waitForIdle()
        assertEquals(AppPage.TAPE, tomo.model.ui.value.page)
    }

    @Test
    fun trim_is_kept_per_route() {
        val link = FakeFm1Link().apply { start() }
        val phone = com.emilioeh.tomo.FakePhoneSound()
        val settings = InMemorySettingsStore()
        val audio = MutableStateFlow(HostStatus(running = true, route = OutputRoute.SPEAKER))
        val model = TomoModel(link, phone, settings, audio, {}, CoroutineScope(Dispatchers.Unconfined), ioDispatcher = Dispatchers.Unconfined)

        assertEquals(22, model.ui.value.trimMsFor(OutputRoute.SPEAKER))
        assertEquals(SetDelays(22, 11.6), phone.posted.filterIsInstance<SetDelays>().last())

        audio.value = HostStatus(running = true, route = OutputRoute.BLUETOOTH)
        assertEquals(0, model.ui.value.trimMsFor(OutputRoute.BLUETOOTH))
        model.saveCalibratedTrim(45, OutputRoute.BLUETOOTH)
        assertEquals(SetDelays(45, 11.6), phone.posted.filterIsInstance<SetDelays>().last())

        audio.value = HostStatus(running = true, route = OutputRoute.SPEAKER)
        assertEquals(22, model.ui.value.trimMsFor(OutputRoute.SPEAKER))
        assertEquals(SetDelays(22, 11.6), phone.posted.filterIsInstance<SetDelays>().last())
        assertEquals(45, model.ui.value.trimMsFor(OutputRoute.BLUETOOTH))
    }

    @Test
    fun follow_mode_shows_sync_bar_one() {
        val tomo = OnScreen(compose, OPEN, FirmwareId.MELODEE).show()
        tomo.model.selectPage(AppPage.TAPE)
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Follow FM-1 clock").performClick()
        assertEquals(ClockMode.FOLLOW, tomo.model.ui.value.clockMode)
        compose.onNodeWithText("Sync Bar 1").assertIsDisplayed()
        assertNotNull(compose.onNodeWithContentDescription("Sync Bar 1 to FM-1").fetchSemanticsNode())
    }

    @Test
    @Config(qualifiers = COVER_SCREEN)
    fun every_button_is_fine_on_tape_cover_large_text() {
        val tomo = OnScreen(compose, COVER).show(fontScale = 1.5f)
        tomo.model.selectPage(AppPage.TAPE)
        compose.waitForIdle()
        tomo.everyButtonIsFine()
        tomo.picture("tape-cover")
    }
}
