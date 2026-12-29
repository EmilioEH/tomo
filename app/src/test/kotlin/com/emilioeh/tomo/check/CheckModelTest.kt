package com.emilioeh.tomo.check

import com.emilioeh.tomo.contracts.MidiCheck
import com.emilioeh.tomo.contracts.MidiCheckReport
import com.emilioeh.tomo.data.audio.CaptureOwner
import com.emilioeh.tomo.fakes.FakeMidiCheck
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest

@OptIn(ExperimentalCoroutinesApi::class)
class CheckModelTest {
    private val phoneSide = FakeSoundCheck()
    private val fm1Side = FakeSoundCheck()
    private val service = mutableListOf<String>()
    private val fomni = MidiCheckReport("FoMni FM-1", "FM-1_800", "FM-1_8000501", 40, 0.62, emptyList())

    private fun TestScope.model(midi: MidiCheck = FakeMidiCheck()) = CheckModel(
        phoneSide = phoneSide,
        fm1Side = fm1Side,
        midi = midi,
        scope = this,
        facts = PhoneFacts(androidVersion = "17", memoryClassMb = 256, largeMemoryClassMb = 512, tomoVersion = "test"),
        keepAwake = { service += if (it) "on" else "off" },
        letGoOfFm1 = { delay(200); letGo++ },
    )
    private var letGo = 0

    @Test
    fun phone_check_plays_clicks_then_the_ten_minute_tone() = runTest {
        val model = model()
        model.checkPhoneSound()
        advanceTimeBy(1_000)
        assertEquals(CheckStep.CLICKS, model.state.value.step)
        advanceTimeBy(12_500)
        assertEquals(CheckStep.TONE, model.state.value.step)
        advanceUntilIdle()

        val state = model.state.value
        assertEquals(CheckStep.READY, state.step)
        assertNotNull(state.phone.speakerToMic)
        assertEquals(600, state.phone.longRun?.seconds)
        assertEquals(listOf(CaptureOwner.FOLD_MIC), phoneSide.listenedTo)
        assertEquals(listOf("on", "off"), service)
    }

    @Test
    fun fm1_check_explains_itself_when_nothing_is_plugged_in() = runTest {
        val model = model()
        model.checkFm1()
        advanceUntilIdle()

        val state = model.state.value
        assertEquals(CheckStep.READY, state.step)
        assertTrue(state.fm1NotFound)
        assertNull(state.fm1.noteToFm1Sound, "no notes for nobody")
    }

    @Test
    fun an_fm1_that_shows_up_a_moment_later_is_found() = runTest {
        val midi = FakeMidiCheck()
        val model = model(midi)
        model.checkFm1()
        advanceTimeBy(2_000)
        assertEquals(CheckStep.FINDING_FM1, model.state.value.step)
        midi.report = fomni
        advanceTimeBy(1_000)

        assertEquals(fomni, model.state.value.midi)
        assertEquals(CheckStep.NOTES, model.state.value.step)
        model.stop()
    }

    @Test
    fun fm1_check_names_it_plays_notes_and_listens() = runTest {
        val model = model(FakeMidiCheck(fomni, takesMs = 800))
        model.checkFm1()
        advanceUntilIdle()

        val state = model.state.value
        assertEquals(fomni, state.midi)
        assertNotNull(state.fm1.noteToFm1Sound)
        assertEquals(listOf(CaptureOwner.USB_FM1), fm1Side.listenedTo)
        assertNull(state.phone.longRun, "the two checks keep apart")
    }

    @Test
    fun the_fm1_is_free_again_after_every_fm1_check() = runTest {
        val midi = FakeMidiCheck(fomni)
        val model = model(midi)
        model.checkFm1()
        advanceUntilIdle()
        assertEquals(1, letGo, "after a whole check")

        model.checkFm1()
        advanceTimeBy(2_000)
        model.finish()
        assertEquals(2, letGo, "after one he stopped, before finish returns")

        midi.report = null
        model.checkFm1()
        advanceUntilIdle()
        assertEquals(3, letGo, "when none was found, so that one plugged in later is free too")

        model.checkPhoneSound()
        advanceUntilIdle()
        assertEquals(3, letGo, "the phone check never had it")
    }

    @Test
    fun stopping_halfway_reports_what_it_has() = runTest {
        val model = model()
        model.checkPhoneSound()
        advanceTimeBy(12_000 + 75_500)
        model.stop()
        advanceUntilIdle()

        val state = model.state.value
        assertEquals(CheckStep.READY, state.step)
        assertEquals(75, state.phone.longRun?.seconds)
        assertEquals(listOf("on", "off"), service)
        assertTrue("Tone: 1:15 of 10:00" in reportText(state), reportText(state))
    }

    @Test
    fun a_second_press_while_busy_does_nothing_and_a_new_run_starts_clean() = runTest {
        val model = model()
        model.checkPhoneSound()
        advanceTimeBy(20_000)
        model.checkFm1()
        model.checkPhoneSound()
        assertEquals(CheckStep.TONE, model.state.value.step)
        model.stop()
        advanceUntilIdle()

        model.checkPhoneSound()
        advanceTimeBy(500)
        assertNull(model.state.value.phone.longRun)
        model.stop()
    }

    @Test
    fun a_crash_in_the_fm1_check_is_a_sentence_not_a_crash() = runTest {
        val model = model(object : MidiCheck {
            override suspend fun run(): MidiCheckReport = error("boom")
            override fun playTestNote(atNanos: Long) = false
        })
        model.checkFm1()
        advanceUntilIdle()

        assertEquals(CheckStep.READY, model.state.value.step)
        assertNotNull(model.state.value.problem)
    }

    @Test
    fun each_window_size_is_kept_once() = runTest {
        val model = model()
        model.windowSeen(411, 960)
        model.windowSeen(720, 853)
        model.windowSeen(411, 960)
        assertEquals(listOf(WindowSize(411, 960), WindowSize(720, 853)), model.state.value.windows)
    }

    @Test
    fun report_has_numbers_and_firmware_only() = runTest {
        val model = model(FakeMidiCheck(fomni))
        model.windowSeen(411, 960)
        model.checkPhoneSound()
        advanceUntilIdle()
        model.checkFm1()
        advanceUntilIdle()

        assertEquals(
            """
            Tomo setup check
            Tomo test, Android 17
            Windows (dp): 411 x 960
            App memory (MB): 256, large 512

            Phone sound
            Speaker to mic: 41.3 ms, spread 0.8, heard 20 of 20
            Android's guess: 35.0 ms
            Tone: 10:00 of 10:00
            Sound came from: SPEAKER
            Dropouts out: 0
            Clock out: +3 ppm
            Listened to: FOLD_MIC
            Dropouts in: 1
            Clock in: +402 ppm
            Lost in: 10.2 ms, steady to 0.8 ms
            Wait in: 3.1 to 14.9 ms, grew 0.2 ms
            Old gap count in: 6

            FM-1
            Name: FoMni FM-1
            Identity: FM-1_800 / FM-1_8000501
            Port opened in: 40 ms
            Clock send jitter: 0.6 ms
            Note to sound: 17.5 ms, spread 2.1, heard 19 of 20 (missed 1)
            Android's guess for USB sound: 10.0 ms
            Tone: 10:00 of 10:00
            Sound came from: SPEAKER
            Dropouts out: 0
            Clock out: +3 ppm
            Listened to: USB_FM1
            Dropouts in: 1
            Clock in: +402 ppm
            Lost in: 10.2 ms, steady to 0.8 ms
            Wait in: 3.1 to 14.9 ms, grew 0.2 ms
            Old gap count in: 6
            """.trimIndent(),
            reportText(model.state.value),
        )
    }

    @Test
    fun an_empty_report_says_nothing_ran() = runTest {
        val text = reportText(model().state.value)
        assertTrue("Phone sound: not checked" in text, text)
        assertTrue("FM-1: not checked" in text, text)
    }
}
