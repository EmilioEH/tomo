package com.emilioeh.tomo

import com.emilioeh.tomo.audio.tape.LoopState
import com.emilioeh.tomo.contracts.FirmwareId
import com.emilioeh.tomo.contracts.GroovePart
import com.emilioeh.tomo.contracts.OutputRoute.BLUETOOTH
import com.emilioeh.tomo.contracts.OutputRoute.FM1_RETURN
import com.emilioeh.tomo.contracts.OutputRoute.OTHER
import com.emilioeh.tomo.contracts.OutputRoute.SPEAKER
import com.emilioeh.tomo.data.audio.HostStatus
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest

/** Earbuds and headphones: the sound goes there by itself, and it never goes to the FM-1 or out loud by itself. */
@OptIn(ExperimentalCoroutinesApi::class)
class HeadphonesTest {
    private fun test(firmware: FirmwareId? = null, audio: FakeAudioHost = FakeAudioHost(running = true), body: suspend TestScope.(Rig) -> Unit) = runTest(UnconfinedTestDispatcher()) {
        body(Rig(backgroundScope, UnconfinedTestDispatcher(testScheduler), firmware = firmware, audio = audio))
    }

    private val Rig.output get() = audio.status.value.wanted
    private val Rig.says get() = model.ui.value.message.orEmpty()

    @Test
    fun earbuds_that_are_there_at_the_start_get_the_sound() {
        for (ears in listOf(BLUETOOTH, OTHER)) {
            val audio = FakeAudioHost().apply { status.value = HostStatus(outputs = setOf(SPEAKER, ears, FM1_RETURN)) }
            test(audio = audio) { tomo ->
                assertEquals(ears, tomo.output, "before the first sound")
                audio.start { _, _, _ -> }
                assertEquals(ears, tomo.output)
            }
        }
    }

    @Test
    fun earbuds_that_come_while_it_plays_get_the_sound_and_the_music_goes_on() = test { tomo ->
        tomo.recordLoop(0)
        tomo.audio.plug(BLUETOOTH)
        tomo.run(.1)
        assertEquals(BLUETOOTH, tomo.output)
        assertEquals(BLUETOOTH, tomo.model.ui.value.output)
        assertTrue(tomo.tape.playing)
        assertTrue("late" in tomo.says)
        tomo.audio.plug(BLUETOOTH, OTHER)
        assertEquals(OTHER, tomo.output, "the newest")
    }

    @Test
    fun the_fm1_never_gets_it_by_itself() = test(FirmwareId.MELODEE) { tomo ->
        tomo.audio.plug(FM1_RETURN)
        tomo.run(.1)
        assertEquals(SPEAKER, tomo.output)
        tomo.model.useOutput(FM1_RETURN)
        assertEquals(FM1_RETURN, tomo.output)
        tomo.audio.plug(FM1_RETURN, BLUETOOTH)
        assertEquals(FM1_RETURN, tomo.output, "he sent it there")
    }

    @Test
    fun the_speaker_he_picked_stays_until_the_earbuds_come_again() = test { tomo ->
        tomo.audio.plug(BLUETOOTH)
        tomo.model.useOutput(SPEAKER)
        tomo.run(.1)
        tomo.audio.start { _, _, _ -> } // he was in another app for a moment
        tomo.audio.plug(BLUETOOTH, FM1_RETURN)
        assertEquals(SPEAKER, tomo.output)
        tomo.audio.plug()
        assertEquals(SPEAKER, tomo.output)
        tomo.audio.plug(BLUETOOTH)
        assertEquals(BLUETOOTH, tomo.output)
    }

    @Test
    fun without_the_earbuds_the_music_stops() = test { tomo ->
        tomo.recordLoop(0)
        tomo.audio.plug(BLUETOOTH)
        tomo.run(.1)
        tomo.audio.plug()
        tomo.run(.1)
        assertFalse(tomo.tape.playing)
        assertEquals(SPEAKER, tomo.output)
        assertTrue("stopped the music" in tomo.says)
        tomo.audio.plug(BLUETOOTH)
        tomo.run(.1)
        assertEquals(BLUETOOTH, tomo.output)
        assertFalse(tomo.tape.playing, "it waits for him")
    }

    @Test
    fun other_headphones_that_are_still_in_come_before_the_speaker() = test { tomo ->
        tomo.audio.plug(OTHER)
        tomo.audio.plug(OTHER, BLUETOOTH)
        assertEquals(BLUETOOTH, tomo.output)
        tomo.audio.plug(OTHER)
        assertEquals(OTHER, tomo.output)
        assertTrue("stopped the music" in tomo.says)
    }

    @Test
    fun earbuds_that_go_while_tomo_is_closed_stop_nothing() = test { tomo ->
        tomo.audio.plug(BLUETOOTH)
        tomo.model.tell(null)
        tomo.audio.stop()
        tomo.audio.plug()
        assertEquals(SPEAKER, tomo.output)
        assertNull(tomo.model.ui.value.message)
    }

    @Test
    fun a_take_ends_before_the_sound_moves() = test { tomo ->
        val groove = tomo.model.groove
        groove.choose(GroovePart.DRUMS)
        fun play() {
            groove.record(tomo.phone.nanos)
            tomo.run(2 * tomo.barSeconds)
            repeat(4) { i ->
                groove.padDown(1, 0, tomo.phone.nanos)
                tomo.run(.1)
                groove.padUp(1, tomo.phone.nanos)
                if (i == 1) tomo.audio.plug(BLUETOOTH)
                tomo.run(.3)
            }
        }
        tomo.model.setMetronome(true)
        play()
        assertTrue(groove.isRecording)
        assertEquals(SPEAKER, tomo.output)
        assertTrue("as soon as this recording ends" in tomo.says)
        groove.endTake()
        val notes = groove.state.value.of(GroovePart.DRUMS).book.now.takes.single().notes
        assertEquals(4, notes.size)
        tomo.run(.1)
        assertEquals(BLUETOOTH, tomo.output)
        assertTrue(tomo.tape.playing)
    }

    @Test
    fun a_recorded_loop_ends_before_the_sound_moves() = test { tomo ->
        tomo.recordLoop(0) { tomo.audio.plug(BLUETOOTH); tomo.run(.1); assertEquals(SPEAKER, tomo.output) }
        assertEquals(LoopState.PLAYING, tomo.tape.loops[0].state)
        assertEquals(BLUETOOTH, tomo.output)
    }

    @Test
    fun picking_the_speaker_again_calls_the_move_off_and_so_do_earbuds_that_go() = test { tomo ->
        fun during(what: () -> Unit) {
            tomo.recordLoop(0) { tomo.audio.plug(BLUETOOTH); what() }
            tomo.run(.2)
            assertEquals(SPEAKER, tomo.output)
            tomo.model.tape.erase()
            tomo.audio.plug()
            tomo.run(.2)
        }
        during { tomo.model.useOutput(SPEAKER) }
        during { tomo.audio.plug() }
    }
}
