package com.emilioeh.tomo.data.audio

import com.emilioeh.tomo.contracts.MidiCheckReport
import com.emilioeh.tomo.fakes.FakeMidiCheck
import java.util.Random
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest

@OptIn(ExperimentalCoroutinesApi::class)
class PhoneCheckTest {
    /**
     * A phone in a quiet room, on the test's own clock. What it plays reaches its mic. Its delay guesses are off by
     * [guessIsOffMs], as a real phone's may be.
     */
    private class Room(private val scope: TestScope, private val guessIsOffMs: Double = 0.0, private val ppm: Double = 0.0) : AudioHost {
        override val status = MutableStateFlow(HostStatus())
        var volume = 1f
        var micAllowed = true
        var fm1There = true
        var loseEveryMs = 0
        val notes = mutableListOf<Long>()

        private val outMs = 20.0
        private val inMs = 10.0
        private val air = FloatArray(48_000 * 20)
        private val noise = Random(4)
        private var render: RenderCall? = null
        private var sink: CaptureSink? = null
        private var owner = CaptureOwner.IDLE

        private fun nanos() = scope.currentTime * 1_000_000

        init {
            scope.backgroundScope.launch {
                val out = FloatArray(960)
                while (true) {
                    delay(10)
                    val frame = (scope.currentTime * 48).toInt()
                    render?.let {
                        it.render(out, 480, nanos() + ((outMs + guessIsOffMs) * 1e6).toLong())
                        for (i in 0 until 480) air[(frame + (outMs * 48).toInt() + i) % air.size] = out[i * 2] * volume
                    }
                    if (loseEveryMs == 0 || scope.currentTime % loseEveryMs != 0L) hear(frame)
                }
            }
        }

        private fun hear(frame: Int) {
            val sink = sink ?: return
            val mic = owner == CaptureOwner.FOLD_MIC
            val rate = if (mic) 48_000 else 44_100
            val channels = if (mic) 1 else 2
            val frames = rate / 100
            val block = ShortArray(frames * channels)
            val start = nanos() - ((inMs + 10) * 1e6).toLong()
            for (i in 0 until frames) {
                val at = start + i * 1_000_000_000L / rate
                val sound = if (mic) air[Math.floorMod((at * 48 / 1_000_000).toInt(), air.size)].toDouble() else fm1(at)
                for (c in 0 until channels) block[i * channels + c] = ((sound + noise.nextGaussian() * 0.001) * 32_000).toInt().toShort()
            }
            sink.onAudio(block, frames, channels, rate, start + (nanos() * ppm / 1e6).toLong())
        }

        /** Notes sound 7 ms after they are asked for. */
        private fun fm1(at: Long): Double {
            val note = notes.lastOrNull { it + 7_000_000 <= at } ?: return 0.0
            val t = (at - note - 7_000_000) / 1e9
            return 0.4 * exp(-t / 0.08) * sin(2 * PI * 261.6 * t)
        }

        override fun start(render: RenderCall) {
            this.render = render
            status.value = status.value.copy(running = true, outputDelayMs = outMs + guessIsOffMs)
        }

        override fun stop() {
            render = null
            sink = null
            air.fill(0f)
            status.value = HostStatus()
        }

        override fun setCapture(owner: CaptureOwner, sink: CaptureSink) {
            val missing = when {
                owner == CaptureOwner.IDLE -> null
                !micAllowed -> "No microphone permission."
                owner == CaptureOwner.USB_FM1 && !fm1There -> "Plug in the FM-1."
                else -> null
            }
            this.owner = owner
            this.sink = sink.takeIf { owner != CaptureOwner.IDLE && missing == null }
            status.value = status.value.copy(
                capture = CaptureStatus(owner, listening = this.sink != null, deviceName = "Stand-in", delayMs = inMs, missing = missing),
            )
        }

        override fun permissionChanged() = Unit
        override fun useOutput(route: com.emilioeh.tomo.contracts.OutputRoute) = Unit

        fun aCallComesIn() {
            render = null
            status.value = status.value.copy(running = false, stoppedReason = "A call.")
        }
    }

    private fun TestScope.checkIn(room: AudioHost) = PhoneCheck(room, now = { currentTime * 1_000_000 })

    @Test
    fun speaker_to_mic_finds_the_real_delay_even_when_android_guesses_wrong() = runTest {
        for (off in listOf(0.0, 25.0, -15.0)) {
            val room = Room(this, guessIsOffMs = off)
            val check = checkIn(room)
            check.speakerToMic()

            val result = assertNotNull(check.report.value.speakerToMic)
            assertNull(result.problem)
            assertEquals(20, result.heard)
            assertEquals(30.0, assertNotNull(result.measuredMs), 1.0)
            assertEquals(30.0 + off, assertNotNull(result.androidSaysMs), 0.01)
            assertFalse(room.status.value.running, "quiet again afterwards")
        }
    }

    @Test
    fun a_muted_phone_gives_no_number_and_says_what_to_do() = runTest {
        val check = checkIn(Room(this).apply { volume = 0f })
        check.speakerToMic()

        val result = assertNotNull(check.report.value.speakerToMic)
        assertNull(result.measuredMs)
        assertContains(assertNotNull(result.problem), "volume")
    }

    @Test
    fun without_the_microphone_it_says_so_at_once() = runTest {
        val check = checkIn(Room(this).apply { micAllowed = false })
        check.speakerToMic()

        assertEquals("No microphone permission.", check.report.value.speakerToMic?.problem)
        assertTrue(currentTime < 5_000)
    }

    @Test
    fun test_notes_are_found_in_the_fm1_sound() = runTest {
        val room = Room(this)
        val midi = FakeMidiCheck(PLUGGED_IN).apply { onTestNote = { room.notes += it } }
        val check = checkIn(room)
        check.notesToFm1(midi)

        val result = assertNotNull(check.report.value.noteToFm1Sound)
        assertNull(result.problem)
        assertEquals(20, midi.testNotes.size)
        assertEquals(20, result.heard)
        assertEquals(17.0, assertNotNull(result.measuredMs), 1.5) // 7 to sound, 10 to reach Tomo
        assertTrue(midi.testNotes.zipWithNext().all { (a, b) -> b - a == 500_000_000L })
    }

    @Test
    fun a_silent_fm1_gives_no_number() = runTest {
        val check = checkIn(Room(this))
        check.notesToFm1(FakeMidiCheck(PLUGGED_IN))
        assertNull(check.report.value.noteToFm1Sound?.measuredMs)
        assertContains(assertNotNull(check.report.value.noteToFm1Sound?.problem), "MASTER")

        val unplugged = checkIn(Room(this).apply { fm1There = false })
        unplugged.notesToFm1(FakeMidiCheck())
        assertEquals("Plug in the FM-1.", unplugged.report.value.noteToFm1Sound?.problem)
    }

    @Test
    fun long_run_measures_drift_and_gaps() = runTest {
        val room = Room(this, ppm = -1_000.0).apply { loseEveryMs = 100_000 }
        val check = checkIn(room)
        check.longRun(CaptureOwner.USB_FM1, seconds = 310)

        val run = assertNotNull(check.report.value.longRun)
        assertEquals(310, run.seconds)
        assertEquals(310, run.wantedSeconds)
        assertEquals(CaptureOwner.USB_FM1, run.listenedTo)
        assertEquals(3, run.inputDropouts)
        assertEquals(30.0, assertNotNull(run.inputDetail).lostMs, 5.0)
        assertEquals(1_000.0, assertNotNull(run.inputDriftPpm), 40.0)
        assertEquals(0.0, assertNotNull(run.outputDriftPpm), 5.0)
        assertEquals(0, run.outputDropouts)
        assertNull(run.problem)
    }

    @Test
    fun stopping_a_long_run_keeps_what_it_has() = runTest {
        val room = Room(this)
        val check = checkIn(room)
        val job = launch { check.longRun(CaptureOwner.FOLD_MIC, seconds = 600) }
        advanceTimeBy(45_500)
        job.cancel()
        job.join()

        val run = assertNotNull(check.report.value.longRun)
        assertTrue(run.seconds in 43..46, "ran ${run.seconds} s")
        assertNotNull(run.inputDriftPpm)
        assertFalse(room.status.value.running)
    }

    @Test
    fun a_call_ends_the_long_run_and_no_microphone_does_not() = runTest {
        val room = Room(this).apply { micAllowed = false }
        val check = checkIn(room)
        launch {
            delay(20_500)
            room.aCallComesIn()
        }
        check.longRun(CaptureOwner.FOLD_MIC, seconds = 600)

        val run = assertNotNull(check.report.value.longRun)
        assertEquals("A call.", run.problem)
        assertTrue(run.seconds in 18..21)
        assertNull(run.listenedTo)
        assertNull(run.inputDropouts)
    }

    private companion object {
        val PLUGGED_IN = MidiCheckReport("FoMni FM-1", "FM-1_800", null, 30, null, emptyList())
    }
}
